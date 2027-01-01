package com.masud.tgvault

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class Overlay { NONE, TRANSFERS, TRASH }

data class ViewerState(val list: List<Entry>, val index: Int)
data class UpItem(val uri: Uri, val name: String, val size: Long)
data class PendingUpload(val items: List<UpItem>, val folderId: String, val conflicts: Set<String>, val confirm: Boolean)
data class OpenReq(val uri: Uri, val mime: String, val name: String, val share: Boolean)
data class CatStat(val count: Int, val bytes: Long)
data class CacheInfo(val tempBytes: Long, val thumbBytes: Long)

class MainVM(app: Application) : AndroidViewModel(app) {
    val settings = AppSettings(app)
    private val ctx: Context = app
    private val store = Store(app)
    private val api = TelegramApi(
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.MINUTES)
            .writeTimeout(5, TimeUnit.MINUTES)
            .build()
    )
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private val backupLock = Any()
    private var dirty = false
    private var backupJob: Job? = null
    private val chunk = 19_000_000L
    private val backupName = "tgvault_backup.json"

    // অ্যাকাউন্ট
    var connected by mutableStateOf(store.token != null)
    var botName by mutableStateOf(store.botName)
    var online by mutableStateOf<Boolean?>(null)

    // ডাটা
    var entries by mutableStateOf(store.loadCatalog())
    var folders by mutableStateOf(store.loadFolders())

    // নেভিগেশন ও ফিল্টার
    var tab by mutableStateOf(0)
    var overlay by mutableStateOf(Overlay.NONE)
    var settingsPage by mutableStateOf(0)
    var viewer by mutableStateOf<ViewerState?>(null)
    var currentFolder by mutableStateOf("")
    var category by mutableStateOf(Cat.ALL)
    var query by mutableStateOf("")
    var fSize by mutableStateOf(0)
    var fDate by mutableStateOf(0)
    var focusSearch by mutableStateOf(false)
    var selected by mutableStateOf<Set<Long>>(emptySet())

    // অন্যান্য অবস্থা
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var shared by mutableStateOf<List<Uri>>(emptyList())
    var pendingUp by mutableStateOf<PendingUpload?>(null)
    var uploadTarget by mutableStateOf("")
    var dlRequest by mutableStateOf<List<Entry>?>(null)
    var dlConfirmed by mutableStateOf(false)
    var dlLaunched by mutableStateOf(false)
    var toOpen by mutableStateOf<OpenReq?>(null)
    var pendingRestore by mutableStateOf<Backup?>(null)
    var lastBackup by mutableStateOf(store.lastBackup)
    var backupError by mutableStateOf("")
    var cacheInfo by mutableStateOf<CacheInfo?>(null)

    val tasks get() = TransferManager.tasks
    private val cr get() = ctx.contentResolver
    private val thumbCache = android.util.LruCache<Long, ImageBitmap>(150)
    private val thumbFailed: MutableSet<Long> = ConcurrentHashMap.newKeySet<Long>()

    init {
        Strs.init(app)
        TransferManager.init(app, settings)
        try {
            val now = System.currentTimeMillis()
            File(ctx.cacheDir, "open").listFiles()
                ?.filter { it.name.endsWith(".tmp") || now - it.lastModified() > 7 * 86_400_000L }
                ?.forEach { it.delete() }
            ctx.cacheDir.listFiles()?.filter { it.name.startsWith("up_") }?.forEach { it.delete() }
        } catch (e: Exception) { }
        if (settings.rememberView.value && folders.any { it.id == settings.lastFolder.value }) {
            currentFolder = settings.lastFolder.value
        }
        if (connected) autoEmptyTrash()
    }

    // ================= অ্যাকাউন্ট =================
    fun connect(token: String, chat: String) {
        val t = token.trim()
        val c = chat.trim()
        if (t.isEmpty() || c.isEmpty()) {
            message = Strs.get(R.string.msg_enter_both); return
        }
        viewModelScope.launch(Dispatchers.IO) {
            busy = true
            try {
                val name = api.getMe(t)
                api.sendMessage(t, c, Strs.get(R.string.tg_hello))
                store.saveAccount(t, c, name)
                botName = name
                var restored: Backup? = null
                if (entries.isEmpty() && folders.isEmpty()) {
                    restored = try { fetchBackup(t, c) } catch (e: Exception) { null }
                    if (restored != null) applyBackup(restored, upload = false)
                }
                connected = true
                online = true
                message = if (restored != null) Strs.get(R.string.msg_restored_n, restored.entries.size)
                else Strs.get(R.string.msg_connected, name)
            } catch (e: Exception) {
                message = Strs.get(R.string.msg_connect_fail, e.message ?: "")
            } finally {
                busy = false
            }
        }
    }

    fun refreshStatus() {
        val token = store.token ?: return
        viewModelScope.launch(Dispatchers.IO) {
            online = try { api.getMe(token); true } catch (e: Exception) { false }
        }
    }

    /** ডিসকানেক্টের আগে একবার ব্যাকআপ নেয়; ব্যর্থ হলে ডিসকানেক্ট করে না. */
    fun disconnect() {
        TransferManager.scope.launch {
            busy = true
            try {
                if (entries.isNotEmpty() || folders.isNotEmpty()) {
                    synchronized(backupLock) { dirty = true }
                    if (!backupSync()) {
                        message = Strs.get(R.string.msg_disc_backup_fail, backupError)
                        return@launch
                    }
                }
                store.clearAll()
                Thumbs.clearAll(ctx)
                thumbCache.evictAll()
                entries = emptyList()
                folders = emptyList()
                currentFolder = ""
                category = Cat.ALL
                query = ""
                selected = emptySet()
                botName = ""
                lastBackup = 0L
                tab = 0
                settingsPage = 0
                viewer = null
                overlay = Overlay.NONE
                connected = false
            } finally {
                busy = false
            }
        }
    }

    // ================= ক্যাটালগ হেল্পার =================
    private fun updateEntries(markBackup: Boolean = true, f: (List<Entry>) -> List<Entry>) {
        synchronized(lock) {
            entries = f(entries)
            store.saveCatalog(entries)
        }
        if (markBackup) markDirty()
    }

    private fun updateFolders(f: (List<Folder>) -> List<Folder>) {
        synchronized(lock) {
            folders = f(folders)
            store.saveFolders(folders)
        }
        markDirty()
    }

    val live: List<Entry> get() = entries.filter { it.trashed == 0L }
    val trashList: List<Entry> get() = entries.filter { it.trashed != 0L }.sortedByDescending { it.trashed }

    private fun descendants(id: String): Set<String> {
        val ids = mutableSetOf(id)
        var changed = true
        while (changed) {
            changed = false
            for (x in folders) if (x.parentId in ids && ids.add(x.id)) changed = true
        }
        return ids
    }

    private fun chain(id: String): List<Folder> {
        val out = ArrayDeque<Folder>()
        var next = id
        var guard = 0
        while (next.isNotEmpty() && guard++ < 100) {
            val cur = next
            val f = folders.find { it.id == cur } ?: break
            out.addFirst(f)
            next = f.parentId
        }
        return out
    }

    fun crumbs(): List<Folder> = chain(currentFolder)

    fun pathName(f: Folder): String =
        (listOf(Strs.get(R.string.home_root)) + chain(f.id).map { it.name }).joinToString(" › ")

    fun folderName(id: String): String =
        if (id.isEmpty()) Strs.get(R.string.home_root) else (folders.find { it.id == id }?.name ?: Strs.get(R.string.home_root))

    fun folderCount(id: String): Int = live.count { it.folderId == id } + folders.count { it.parentId == id }

    fun folderModified(f: Folder): Long {
        val ids = descendants(f.id)
        val m = live.filter { it.folderId in ids }.maxOfOrNull { it.date } ?: 0L
        return maxOf(m, f.date)
    }

    fun catStat(c: Cat): CatStat {
        val l = if (c == Cat.ALL) live else live.filter { catOf(it) == c }
        return CatStat(l.size, l.sumOf { it.size })
    }

    // ================= নেভিগেশন =================
    val canBack: Boolean
        get() = viewer != null || overlay != Overlay.NONE || selected.isNotEmpty() ||
            (tab == 4 && settingsPage != 0) ||
            (tab == 1 && (currentFolder.isNotEmpty() || category != Cat.ALL || query.isNotEmpty() || filterActive)) ||
            tab != 0

    fun back() {
        when {
            viewer != null -> viewer = null
            overlay != Overlay.NONE -> overlay = Overlay.NONE
            selected.isNotEmpty() -> selected = emptySet()
            tab == 4 && settingsPage != 0 -> settingsPage = 0
            tab == 1 && (category != Cat.ALL || query.isNotEmpty() || filterActive) -> {
                category = Cat.ALL; query = ""; fSize = 0; fDate = 0
            }
            tab == 1 && currentFolder.isNotEmpty() -> goUp()
            tab != 0 -> tab = 0
        }
    }

    fun selectTab(t: Int) {
        tab = t
        overlay = Overlay.NONE
        selected = emptySet()
        if (t != 4) settingsPage = 0
    }

    private fun rememberFolder(id: String) {
        if (settings.rememberView.value) settings.lastFolder.set(id)
    }

    fun openFolder(id: String) {
        currentFolder = id
        query = ""
        selected = emptySet()
        rememberFolder(id)
    }

    fun goUp() {
        currentFolder = folders.find { it.id == currentFolder }?.parentId ?: ""
        selected = emptySet()
        rememberFolder(currentFolder)
    }

    fun browseCategory(c: Cat) {
        tab = 1; category = c; currentFolder = ""; query = ""; selected = emptySet()
    }

    fun browseFolder(id: String) {
        tab = 1; category = Cat.ALL; query = ""; selected = emptySet()
        openFolder(id)
    }

    fun startSearch() {
        tab = 1; focusSearch = true
    }

    // ================= ব্রাউজ তালিকা =================
    val filterActive: Boolean get() = fSize != 0 || fDate != 0

    private fun sizeOk(e: Entry): Boolean {
        val mb = 1024L * 1024L
        return when (fSize) {
            1 -> e.size < mb
            2 -> e.size in mb until 10 * mb
            3 -> e.size in 10 * mb until 100 * mb
            4 -> e.size >= 100 * mb
            else -> true
        }
    }

    private fun dateOk(e: Entry): Boolean {
        val day = 86_400_000L
        val age = System.currentTimeMillis() - e.date
        return when (fDate) {
            1 -> age < day
            2 -> age < 7 * day
            3 -> age < 30 * day
            4 -> age < 365 * day
            else -> true
        }
    }

    fun sorted(l: List<Entry>): List<Entry> {
        val cmp: Comparator<Entry> = when (settings.sortKey.value) {
            0 -> compareBy<Entry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
            2 -> compareBy<Entry> { it.size }
            3 -> compareBy<Entry> { catOf(it).ordinal }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            else -> compareBy<Entry> { it.date }
        }
        val r = l.sortedWith(cmp)
        return if (settings.sortAsc.value) r else r.reversed()
    }

    val globalSearch: Boolean get() = query.trim().isNotEmpty() || category != Cat.ALL || filterActive

    fun browseFiles(): List<Entry> {
        val q = query.trim()
        val l = live.filter { e ->
            (globalSearch || e.folderId == currentFolder) &&
                (category == Cat.ALL || catOf(e) == category) &&
                (q.isEmpty() || e.name.contains(q, ignoreCase = true)) &&
                sizeOk(e) && dateOk(e)
        }
        return sorted(l)
    }

    fun browseFolders(): List<Folder> {
        if (category != Cat.ALL || filterActive) return emptyList()
        val q = query.trim()
        val l = folders.filter { f ->
            if (q.isNotEmpty()) f.name.contains(q, ignoreCase = true) else f.parentId == currentFolder
        }
        return if (settings.sortKey.value == 1) {
            if (settings.sortAsc.value) l.sortedBy { it.date } else l.sortedByDescending { it.date }
        } else {
            val s = l.sortedBy { it.name.lowercase() }
            if (settings.sortAsc.value || settings.sortKey.value != 0) s else s.reversed()
        }
    }

    fun recentFiles(n: Int): List<Entry> = live.sortedByDescending { maxOf(it.date, it.opened) }.take(n)
    fun favFiles(): List<Entry> = live.filter { it.fav }.sortedByDescending { maxOf(it.date, it.opened) }
    fun favFolders(): List<Folder> = folders.filter { it.fav }.sortedBy { it.name.lowercase() }
    fun topFolders(n: Int): List<Folder> =
        folders.filter { it.parentId.isEmpty() }.sortedByDescending { folderModified(it) }.take(n)

    // ================= ফোল্ডার =================
    private fun siblingExists(parent: String, name: String, exceptId: String = ""): Boolean =
        folders.any { it.parentId == parent && it.id != exceptId && it.name.equals(name, ignoreCase = true) }

    fun createFolder(name: String, parent: String = currentFolder) {
        val n = name.trim()
        if (n.isEmpty()) { message = Strs.get(R.string.msg_folder_name_needed); return }
        if (siblingExists(parent, n)) { message = Strs.get(R.string.msg_folder_exists); return }
        updateFolders { it + Folder(UUID.randomUUID().toString(), n, parent, System.currentTimeMillis()) }
    }

    fun renameFolder(f: Folder, name: String) {
        val n = name.trim()
        if (n.isEmpty()) { message = Strs.get(R.string.msg_name_needed); return }
        if (siblingExists(f.parentId, n, f.id)) { message = Strs.get(R.string.msg_folder_exists); return }
        updateFolders { l -> l.map { if (it.id == f.id) it.copy(name = n) else it } }
    }

    fun setFolderColor(f: Folder, color: Int) {
        updateFolders { l -> l.map { if (it.id == f.id) it.copy(color = color) else it } }
    }

    fun toggleFavFolder(f: Folder) {
        updateFolders { l -> l.map { if (it.id == f.id) it.copy(fav = !it.fav) else it } }
    }

    fun moveFolder(f: Folder, target: String) {
        if (target in descendants(f.id)) { message = Strs.get(R.string.msg_folder_move_bad); return }
        if (siblingExists(target, f.name, f.id)) { message = Strs.get(R.string.msg_folder_exists); return }
        updateFolders { l -> l.map { if (it.id == f.id) it.copy(parentId = target) else it } }
    }

    /** ফোল্ডার মুছলে ভেতরের ফাইল বিনে যায়. */
    fun deleteFolder(f: Folder) {
        val ids = descendants(f.id)
        val now = System.currentTimeMillis()
        synchronized(lock) {
            entries = entries.map {
                if (it.folderId in ids && it.trashed == 0L) it.copy(trashed = now, folderId = "") else it
            }
            folders = folders.filter { it.id !in ids }
            store.saveCatalog(entries)
            store.saveFolders(folders)
        }
        if (currentFolder in ids) currentFolder = f.parentId
        markDirty()
        message = Strs.get(R.string.msg_trashed)
    }

    // ================= ফাইল তালিকা, ফেভারিট, বিন =================
    fun renameFile(e: Entry, name: String) {
        val n = name.trim()
        if (n.isEmpty()) { message = Strs.get(R.string.msg_name_needed); return }
        updateEntries { l -> l.map { if (it.messageId == e.messageId) it.copy(name = n) else it } }
    }

    fun moveEntry(e: Entry, targetFolderId: String) {
        updateEntries { l -> l.map { if (it.messageId == e.messageId) it.copy(folderId = targetFolderId) else it } }
    }

    fun toggleFav(e: Entry) {
        updateEntries { l -> l.map { if (it.messageId == e.messageId) it.copy(fav = !it.fav) else it } }
    }

    private fun markOpened(e: Entry) {
        val now = System.currentTimeMillis()
        updateEntries(markBackup = false) { l -> l.map { if (it.messageId == e.messageId) it.copy(opened = now) else it } }
    }

    fun trash(list: List<Entry>) {
        val ids = list.map { it.messageId }.toSet()
        val now = System.currentTimeMillis()
        updateEntries { l -> l.map { if (it.messageId in ids) it.copy(trashed = now) else it } }
        selected = emptySet()
        message = Strs.get(R.string.msg_trashed)
    }

    fun restore(list: List<Entry>) {
        val ids = list.map { it.messageId }.toSet()
        updateEntries { l ->
            l.map {
                if (it.messageId in ids) {
                    val ok = it.folderId.isEmpty() || folders.any { f -> f.id == it.folderId }
                    it.copy(trashed = 0L, folderId = if (ok) it.folderId else "")
                } else it
            }
        }
        message = Strs.get(R.string.msg_restored)
    }

    fun deleteForever(list: List<Entry>) {
        if (list.isEmpty()) return
        val ids = list.map { it.messageId }.toSet()
        list.forEach { Thumbs.delete(ctx, it.messageId) }
        updateEntries { l -> l.filter { it.messageId !in ids } }
        val token = store.token
        val chat = store.chatId
        if (settings.trashTelegram.value && token != null && chat != null) {
            TransferManager.scope.launch {
                var ok = 0
                var fail = 0
                for (e in list) {
                    val msgs = if (e.parts.isEmpty()) listOf(e.messageId) else e.parts.map { it.messageId }
                    for (m in msgs) {
                        try { api.deleteMessage(token, chat, m); ok++ } catch (ex: Exception) { fail++ }
                    }
                }
                message = Strs.get(R.string.msg_tg_delete_result, ok, fail)
            }
        }
    }

    fun emptyTrash() = deleteForever(trashList)

    private fun autoEmptyTrash() {
        val days = settings.trashDays.value
        if (days <= 0) return
        val limit = System.currentTimeMillis() - days * 86_400_000L
        val old = entries.filter { it.trashed != 0L && it.trashed < limit }
        if (old.isNotEmpty()) deleteForever(old)
    }

    // ================= একাধিক বাছাই =================
    fun toggleSelect(e: Entry) {
        selected = if (e.messageId in selected) selected - e.messageId else selected + e.messageId
    }

    fun clearSelection() { selected = emptySet() }
    fun selectAll(list: List<Entry>) { selected = list.map { it.messageId }.toSet() }
    fun selectedEntries(): List<Entry> = live.filter { it.messageId in selected }

    fun moveSelected(target: String) {
        val ids = selected
        updateEntries { l -> l.map { if (it.messageId in ids) it.copy(folderId = target) else it } }
        selected = emptySet()
    }

    fun favSelected() {
        val ids = selected
        val allFav = live.filter { it.messageId in ids }.all { it.fav }
        updateEntries { l -> l.map { if (it.messageId in ids) it.copy(fav = !allFav) else it } }
        selected = emptySet()
    }

    // ================= আপলোড =================
    private fun meta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = -1L
        try {
            cr.query(uri, null, null, null, null)?.use { cur ->
                if (cur.moveToFirst()) {
                    val n = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = cur.getColumnIndex(OpenableColumns.SIZE)
                    if (n >= 0 && !cur.isNull(n)) name = cur.getString(n)
                    if (s >= 0 && !cur.isNull(s)) size = cur.getLong(s)
                }
            }
        } catch (e: Exception) { }
        return name to size
    }

    fun defaultUploadFolder(): String =
        settings.uploadFolder.value.takeIf { id -> folders.any { it.id == id } } ?: ""

    fun upload(uris: List<Uri>, folderId: String = currentFolder) {
        viewModelScope.launch(Dispatchers.IO) {
            val items = uris.map { uri ->
                try {
                    cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) { }
                val (n, s) = meta(uri)
                UpItem(uri, n, s)
            }
            val names = live.filter { it.folderId == folderId }.map { it.name.lowercase() }.toSet()
            val conflicts = items.map { it.name.lowercase() }.filter { it in names }.toSet()
            val ask = conflicts.isNotEmpty() && settings.sameName.value == 0
            if (ask || settings.confirmUp.value) {
                pendingUp = PendingUpload(items, folderId, conflicts, settings.confirmUp.value)
            } else {
                val mode = if (settings.sameName.value == 0) 1 else settings.sameName.value
                startUploads(items, folderId, mode)
            }
        }
    }

    /** mode: 1 দুটোই রাখো, 2 প্রতিস্থাপন (পুরনোটা বিনে), 3 বাদ দাও — শুধু একই নামের ফাইলে প্রযোজ্য. */
    fun confirmUpload(mode: Int) {
        val p = pendingUp ?: return
        pendingUp = null
        viewModelScope.launch(Dispatchers.IO) { startUploads(p.items, p.folderId, mode) }
    }

    fun cancelUpload() { pendingUp = null }

    private fun uniqueName(name: String, taken: Set<String>): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 2
        while (true) {
            val c = "$base ($i)$ext"
            if (c.lowercase() !in taken) return c
            i++
        }
    }

    private fun startUploads(items: List<UpItem>, folderId: String, mode: Int) {
        val taken = live.filter { it.folderId == folderId }.map { it.name.lowercase() }.toMutableSet()
        var queued = 0
        for (item in items) {
            val exists = item.name.lowercase() in taken
            var name = item.name
            var replaceId = 0L
            if (exists) {
                when (mode) {
                    3 -> continue
                    2 -> replaceId = live.firstOrNull { it.folderId == folderId && it.name.equals(item.name, true) }?.messageId ?: 0L
                    else -> name = uniqueName(item.name, taken)
                }
            }
            taken.add(name.lowercase())
            val finalName = name
            val rid = replaceId
            TransferManager.enqueue(TransferManager.Kind.UP, finalName) { t ->
                doUpload(item.uri, finalName, item.size, folderId, t, rid)
            }
            queued++
        }
        message = Strs.get(R.string.msg_upload_queued, queued)
    }

    private fun copyChunk(ins: InputStream, dest: File, limit: Long): Long {
        var copied = 0L
        dest.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (copied < limit) {
                val want = minOf(buf.size.toLong(), limit - copied).toInt()
                val r = ins.read(buf, 0, want)
                if (r < 0) break
                out.write(buf, 0, r)
                copied += r
            }
        }
        return copied
    }

    private fun doUpload(uri: Uri, name: String, size: Long, folderId: String, t: TransferManager.Task, replaceId: Long) {
        val token = store.token ?: throw Exception(Strs.get(R.string.err_not_connected))
        val chat = store.chatId ?: throw Exception(Strs.get(R.string.err_not_connected))
        val mime = cr.getType(uri) ?: "application/octet-stream"
        val thumb = Thumbs.make(ctx, uri, mime, name)
        val multi = size > chunk
        val parts = mutableListOf<Part>()
        var thumbId = ""
        var done = 0L
        val input = cr.openInputStream(uri) ?: throw Exception(Strs.get(R.string.err_open_file))
        val tmp = File(ctx.cacheDir, "up_${System.nanoTime()}.part")
        try {
            input.use { ins ->
                var index = 0
                while (true) {
                    val n = copyChunk(ins, tmp, chunk)
                    if (n == 0L) {
                        if (index == 0) throw Exception(Strs.get(R.string.err_empty_file))
                        break
                    }
                    val isMulti = multi || index > 0 || (size < 0 && n == chunk)
                    val partName = if (isMulti) "$name.part${(index + 1).toString().padStart(3, '0')}" else name
                    val partMime = if (isMulti) "application/octet-stream" else mime
                    val base = done
                    val sent = api.sendFile(token, chat, partName, partMime, tmp, if (index == 0) thumb else null) { b ->
                        if (size > 0) t.report((base + b).toFloat() / size)
                    }
                    parts.add(Part(sent.fileId, sent.messageId, n))
                    if (index == 0) thumbId = sent.thumbId
                    done += n
                    index++
                    if (n < chunk) break
                }
            }
        } finally {
            tmp.delete()
        }
        val first = parts.first()
        val now = System.currentTimeMillis()
        val entry = Entry(
            name = name, size = done, mime = mime, date = now,
            fileId = first.fileId, messageId = first.messageId, folderId = folderId,
            parts = if (parts.size > 1) parts.toList() else emptyList(),
            thumbId = thumbId
        )
        if (thumb != null) Thumbs.save(ctx, first.messageId, thumb)
        updateEntries { l ->
            val base = if (replaceId != 0L) l.map { if (it.messageId == replaceId) it.copy(trashed = now) else it } else l
            listOf(entry) + base
        }
    }

    // ================= ডাউনলোড =================
    private fun downloadParts(e: Entry, out: OutputStream, onProgress: (Float) -> Unit) {
        val token = store.token ?: throw Exception(Strs.get(R.string.err_not_connected))
        val list = if (e.parts.isEmpty()) listOf(Part(e.fileId, e.messageId, e.size)) else e.parts
        var done = 0L
        for (p in list) {
            val base = done
            api.download(token, p.fileId, out) { b ->
                if (e.size > 0) onProgress((base + b).toFloat() / e.size)
            }
            done += p.size
        }
    }

    fun requestDownload(list: List<Entry>) {
        if (list.isEmpty()) return
        dlRequest = list
        dlConfirmed = !settings.confirmDown.value
        dlLaunched = false
    }

    fun clearDownloadRequest() {
        dlRequest = null
        dlConfirmed = false
        dlLaunched = false
    }

    fun defaultDownloadTree(): Uri? {
        val s = settings.dlTree.value
        if (s.isEmpty()) return null
        val ok = cr.persistedUriPermissions.any { it.uri.toString() == s && it.isWritePermission }
        return if (ok) Uri.parse(s) else null
    }

    fun setDefaultDownloadTree(tree: Uri) {
        try {
            cr.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) { }
        settings.dlTree.set(tree.toString())
    }

    fun treeLabel(s: String): String = try {
        DocumentsContract.getTreeDocumentId(Uri.parse(s)).substringAfter(':').ifEmpty { "/" }
    } catch (e: Exception) { s }

    fun download(e: Entry, dest: Uri) {
        try {
            cr.takePersistableUriPermission(dest, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (ex: Exception) { }
        TransferManager.enqueue(TransferManager.Kind.DOWN, e.name) { t ->
            val out = cr.openOutputStream(dest, "wt") ?: throw Exception(Strs.get(R.string.err_dest))
            out.use { downloadParts(e, it) { p -> t.report(p) } }
        }
        message = Strs.get(R.string.msg_download_queued, 1)
    }

    fun downloadToTree(list: List<Entry>, tree: Uri) {
        try {
            cr.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) { }
        selected = emptySet()
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        for (e in list) {
            TransferManager.enqueue(TransferManager.Kind.DOWN, e.name) { t ->
                val mime = if (e.mime.isBlank()) "application/octet-stream" else e.mime
                val doc = DocumentsContract.createDocument(cr, parent, mime, e.name)
                    ?: throw Exception(Strs.get(R.string.err_dest))
                val out = cr.openOutputStream(doc, "wt") ?: throw Exception(Strs.get(R.string.err_dest))
                out.use { downloadParts(e, it) { p -> t.report(p) } }
            }
        }
        message = Strs.get(R.string.msg_download_queued, list.size)
    }

    // ================= ক্যাশ, খোলা, শেয়ার =================
    private fun cacheDir(): File = File(ctx.cacheDir, "open").apply { mkdirs() }

    private fun mimeFor(e: Entry): String {
        if (e.mime.isNotBlank() && e.mime != "application/octet-stream") return e.mime
        val ext = e.name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun fetchToCache(e: Entry, onProgress: (Float) -> Unit): File {
        val safe = e.name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
        val f = File(cacheDir(), "${e.messageId}_$safe")
        if (f.exists() && f.length() == e.size) {
            f.setLastModified(System.currentTimeMillis())
            return f
        }
        val tmp = File(cacheDir(), f.name + ".tmp")
        try {
            tmp.outputStream().use { out -> downloadParts(e, out, onProgress) }
            f.delete()
            if (!tmp.renameTo(f)) throw Exception(Strs.get(R.string.err_dest))
        } catch (ex: Exception) {
            tmp.delete()
            throw ex
        }
        trimCache(f)
        return f
    }

    private fun trimCache(keep: File) {
        try {
            val limit = settings.cacheMb.value.toLong() * 1024L * 1024L
            val files = cacheDir().listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            var total = files.sumOf { it.length() }
            for (f in files.sortedBy { it.lastModified() }) {
                if (total <= limit) break
                if (f == keep) continue
                total -= f.length()
                f.delete()
            }
        } catch (e: Exception) { }
    }

    fun fileUri(f: File): Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)

    fun openExternal(e: Entry, share: Boolean) {
        TransferManager.enqueue(TransferManager.Kind.OPEN, e.name) { t ->
            val f = fetchToCache(e) { p -> t.report(p) }
            toOpen = OpenReq(fileUri(f), mimeFor(e), e.name, share)
        }
        message = Strs.get(R.string.msg_open_queued)
    }

    fun shareEntry(e: Entry) = openExternal(e, true)

    /** ছবি, ভিডিও, অডিও, PDF ও টেক্সট অ্যাপের ভেতরে খোলে; বাকিগুলো অন্য অ্যাপে. */
    fun openEntry(e: Entry, context: List<Entry> = emptyList()) {
        markOpened(e)
        val c = catOf(e)
        when {
            c == Cat.IMAGE -> {
                val imgs = (if (context.isEmpty()) listOf(e) else context).filter { catOf(it) == Cat.IMAGE }
                val i = imgs.indexOfFirst { it.messageId == e.messageId }
                viewer = if (i >= 0) ViewerState(imgs, i) else ViewerState(listOf(e), 0)
            }
            c == Cat.VIDEO || c == Cat.AUDIO || c == Cat.PDF || isTextFile(e) -> viewer = ViewerState(listOf(e), 0)
            else -> openExternal(e, false)
        }
    }

    fun cacheDirSize(): Long = cacheDir().listFiles()?.sumOf { it.length() } ?: 0L

    fun refreshCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val thumbs = File(ctx.filesDir, "thumbs").listFiles()?.sumOf { it.length() } ?: 0L
            cacheInfo = CacheInfo(cacheDirSize(), thumbs)
        }
    }

    fun clearTemp() {
        viewModelScope.launch(Dispatchers.IO) {
            cacheDir().listFiles()?.forEach { it.delete() }
            ctx.cacheDir.listFiles()?.filter { it.isFile && (it.name.startsWith("up_") || it.name.startsWith("backup")) }?.forEach { it.delete() }
            message = Strs.get(R.string.msg_cache_cleared)
            refreshCache()
        }
    }

    fun clearThumbs() {
        viewModelScope.launch(Dispatchers.IO) {
            Thumbs.clearAll(ctx)
            thumbCache.evictAll()
            thumbFailed.clear()
            message = Strs.get(R.string.msg_cache_cleared)
            refreshCache()
        }
    }

    fun clearAllCache() {
        clearTemp()
        clearThumbs()
    }

    // ================= থাম্বনেইল =================
    fun loadThumb(e: Entry): ImageBitmap? {
        thumbCache.get(e.messageId)?.let { return it }
        val f = Thumbs.file(ctx, e.messageId)
        if (!f.exists() && e.thumbId.isNotBlank() && e.messageId !in thumbFailed) {
            val token = store.token
            if (token != null) {
                try {
                    f.writeBytes(api.downloadBytes(token, e.thumbId))
                } catch (ex: Exception) {
                    thumbFailed.add(e.messageId)
                }
            }
        }
        val bmp = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        val img = bmp?.asImageBitmap()
        if (img != null) thumbCache.put(e.messageId, img)
        return img
    }

    // ================= অন্য অ্যাপ থেকে শেয়ার =================
    fun handleShare(uris: List<Uri>) {
        if (uris.isNotEmpty()) shared = uris
    }

    fun uploadShared(folderId: String) {
        val u = shared
        shared = emptyList()
        if (!connected) { message = Strs.get(R.string.err_not_connected); return }
        upload(u, folderId)
    }

    fun cancelShared() { shared = emptyList() }

    // ================= ব্যাকআপ ও রিস্টোর =================
    private fun markDirty() {
        if (store.token == null) return
        synchronized(backupLock) { dirty = true }
        if (!settings.autoBackup.value) return
        backupJob?.cancel()
        backupJob = TransferManager.scope.launch {
            delay(20_000)
            backupSync()
        }
    }

    /** অ্যাপ ব্যাকগ্রাউন্ডে গেলে বাকি ব্যাকআপ এখনই নেয়. */
    fun flushBackup() {
        if (!settings.autoBackup.value) return
        backupJob?.cancel()
        TransferManager.scope.launch { backupSync() }
    }

    private fun backupSync(): Boolean {
        synchronized(backupLock) {
            if (!dirty) return true
            val token = store.token ?: return true
            val chat = store.chatId ?: return true
            if (entries.isEmpty() && folders.isEmpty()) {
                dirty = false
                return true
            }
            val tmp = File(ctx.cacheDir, "backup_tmp.json")
            return try {
                tmp.writeText(json.encodeToString(Backup(date = System.currentTimeMillis(), folders = folders, entries = entries)))
                val sent = api.sendFile(token, chat, backupName, "application/json", tmp, null) { }
                try { api.pin(token, chat, sent.messageId) } catch (e: Exception) { }
                val old = store.backupMsgId
                if (old != 0L) {
                    try { api.deleteMessage(token, chat, old) } catch (e: Exception) { }
                }
                store.backupMsgId = sent.messageId
                store.lastBackup = System.currentTimeMillis()
                lastBackup = store.lastBackup
                backupError = ""
                dirty = false
                true
            } catch (e: Exception) {
                backupError = e.message ?: ""
                false
            } finally {
                tmp.delete()
            }
        }
    }

    fun backupNow() {
        TransferManager.scope.launch {
            busy = true
            synchronized(backupLock) { dirty = true }
            val ok = backupSync()
            message = if (ok) Strs.get(R.string.msg_backup_ok) else Strs.get(R.string.msg_backup_fail, backupError)
            busy = false
        }
    }

    private fun fetchBackup(token: String, chat: String): Backup? {
        val p = api.pinnedDocument(token, chat) ?: return null
        if (p.name != backupName) return null
        val bos = ByteArrayOutputStream()
        api.download(token, p.fileId, bos)
        val b = json.decodeFromString<Backup>(bos.toString("UTF-8"))
        store.backupMsgId = p.messageId
        return b
    }

    fun checkRestore() {
        val token = store.token ?: return
        val chat = store.chatId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            busy = true
            try {
                val b = fetchBackup(token, chat)
                if (b == null) message = Strs.get(R.string.msg_restore_none)
                else pendingRestore = b
            } catch (e: Exception) {
                message = Strs.get(R.string.msg_restore_fail, e.message ?: "")
            } finally {
                busy = false
            }
        }
    }

    private fun applyBackup(b: Backup, upload: Boolean) {
        synchronized(lock) {
            entries = b.entries
            folders = b.folders
            store.saveCatalog(entries)
            store.saveFolders(folders)
            currentFolder = ""
            selected = emptySet()
        }
        thumbCache.evictAll()
        thumbFailed.clear()
        if (upload) markDirty()
    }

    fun applyRestore() {
        val b = pendingRestore ?: return
        pendingRestore = null
        applyBackup(b, upload = true)
        message = Strs.get(R.string.msg_restore_done, b.entries.size)
    }

    fun exportTo(dest: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val text = json.encodeToString(Backup(date = System.currentTimeMillis(), folders = folders, entries = entries))
                val out = cr.openOutputStream(dest, "wt") ?: throw Exception(Strs.get(R.string.err_dest))
                out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                message = Strs.get(R.string.msg_export_ok)
            } catch (e: Exception) {
                message = Strs.get(R.string.msg_export_fail, e.message ?: "")
            }
        }
    }

    fun importFrom(src: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val text = cr.openInputStream(src)?.use { String(it.readBytes(), Charsets.UTF_8) }
                    ?: throw Exception(Strs.get(R.string.err_open_file))
                pendingRestore = json.decodeFromString<Backup>(text)
            } catch (e: Exception) {
                message = Strs.get(R.string.msg_import_fail)
            }
        }
    }
}
