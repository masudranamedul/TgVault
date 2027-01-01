package com.masud.tgvault

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(wrapLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Strs.init(applicationContext)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            TgTheme(vm.settings) {
                Surface(Modifier.fillMaxSize()) { App(vm) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        vm.flushBackup()
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        val uris: List<Uri> = when (i.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            vm.handleShare(uris)
            i.action = null
        }
    }
}

@Composable
fun App(vm: MainVM) {
    if (vm.connected) MainShell(vm) else ConnectScreen(vm)
}

@Composable
fun ConnectScreen(vm: MainVM) {
    val ctx = LocalContext.current
    var token by remember { mutableStateOf("") }
    var chat by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Spacer(Modifier.height(24.dp))
        ChipsRow(listOf("বাংলা", "English"), if (vm.settings.lang.value == "en") 1 else 0, {
            vm.settings.lang.set(if (it == 1) "en" else "bn")
            ctx.findActivity()?.recreate()
        })
        Spacer(Modifier.height(32.dp))
        Text("TG Vault", style = MaterialTheme.typography.headlineLarge)
        Text(S(R.string.connect_intro), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
        OutlinedTextField(
            value = token, onValueChange = { token = it },
            label = { Text(S(R.string.bot_token)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = chat, onValueChange = { chat = it },
            label = { Text(S(R.string.chat_id)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
        Button(
            onClick = { vm.connect(token, chat) }, enabled = !vm.busy,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        ) {
            if (vm.busy) CircularProgressIndicator(Modifier.padding(2.dp), strokeWidth = 2.dp) else Text(S(R.string.connect))
        }
        if (vm.shared.isNotEmpty()) {
            Text(S(R.string.shared_waiting, vm.shared.size), modifier = Modifier.padding(top = 12.dp))
        }
        vm.message?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun SheetAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntrySheet(
    vm: MainVM, e: Entry, host: UiHost,
    onDismiss: () -> Unit, onRename: () -> Unit, onMove: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                e.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            SheetAction(S(R.string.open), Ic.Doc) { onDismiss(); vm.openEntry(e) }
            SheetAction(
                S(if (e.fav) R.string.unfavorite else R.string.favorite),
                if (e.fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
            ) { onDismiss(); vm.toggleFav(e) }
            SheetAction(S(R.string.share), Icons.Filled.Share) { onDismiss(); vm.shareEntry(e) }
            SheetAction(S(R.string.download), Ic.Download) { onDismiss(); vm.requestDownload(listOf(e)) }
            SheetAction(S(R.string.rename), Icons.Filled.Edit) { onDismiss(); onRename() }
            SheetAction(S(R.string.move), Ic.Folder) { onDismiss(); onMove() }
            SheetAction(S(R.string.details), Icons.Filled.Info) { onDismiss(); host.details(e) }
            SheetAction(S(R.string.trash_action), Icons.Filled.Delete) { onDismiss(); vm.trash(listOf(e)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderSheet(
    vm: MainVM, f: Folder, onDismiss: () -> Unit,
    onRename: () -> Unit, onColor: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                f.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            SheetAction(S(R.string.open), Ic.Folder) { onDismiss(); vm.browseFolder(f.id) }
            SheetAction(
                S(if (f.fav) R.string.unfavorite else R.string.favorite),
                if (f.fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder
            ) { onDismiss(); vm.toggleFavFolder(f) }
            SheetAction(S(R.string.rename), Icons.Filled.Edit) { onDismiss(); onRename() }
            SheetAction(S(R.string.folder_color), Ic.Palette) { onDismiss(); onColor() }
            SheetAction(S(R.string.move), Ic.Folder) { onDismiss(); onMove() }
            SheetAction(S(R.string.trash_action), Icons.Filled.Delete) { onDismiss(); onDelete() }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DetailsDialog(vm: MainVM, e: Entry, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(S(R.string.details)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DetailRow(S(R.string.d_name), e.name)
                DetailRow(S(R.string.d_type), e.mime.ifBlank { "-" })
                DetailRow(S(R.string.d_size), fmtSize(e.size) + " (" + e.size + " B)")
                if (e.parts.size > 1) DetailRow(S(R.string.d_parts), "${e.parts.size}")
                DetailRow(S(R.string.d_uploaded), fmtDateTime(e.date))
                if (e.opened > 0) DetailRow(S(R.string.d_opened), fmtDateTime(e.opened))
                DetailRow(S(R.string.d_folder), vm.folderName(e.folderId))
                DetailRow(S(R.string.d_message_id), "${e.messageId}")
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(S(R.string.ok)) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(vm: MainVM) {
    val ctx = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var menuEntry by remember { mutableStateOf<Entry?>(null) }
    var menuFolder by remember { mutableStateOf<Folder?>(null) }
    var newFolderDlg by remember { mutableStateOf(false) }
    var renameEntry by remember { mutableStateOf<Entry?>(null) }
    var moveEntryDlg by remember { mutableStateOf<Entry?>(null) }
    var detailsEntry by remember { mutableStateOf<Entry?>(null) }
    var renameFolderDlg by remember { mutableStateOf<Folder?>(null) }
    var moveFolderDlg by remember { mutableStateOf<Folder?>(null) }
    var colorFolderDlg by remember { mutableStateOf<Folder?>(null) }
    var deleteFolderDlg by remember { mutableStateOf<Folder?>(null) }
    var trashSelDlg by remember { mutableStateOf(false) }
    var moveSelDlg by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) vm.upload(uris, vm.uploadTarget)
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val r = vm.dlRequest
        if (uri != null && r != null && r.isNotEmpty()) vm.download(r[0], uri)
        vm.clearDownloadRequest()
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val r = vm.dlRequest
        if (uri != null && r != null) vm.downloadToTree(r, uri)
        vm.clearDownloadRequest()
    }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val host = UiHost(
        entryMenu = { menuEntry = it },
        folderMenu = { menuFolder = it },
        upload = { folder -> vm.uploadTarget = folder; picker.launch(arrayOf("*/*")) },
        newFolder = { newFolderDlg = true },
        moveSelected = { moveSelDlg = true },
        trashSelected = { trashSelDlg = true },
        downloadSelected = { vm.requestDownload(vm.selectedEntries()) },
        details = { detailsEntry = it }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }

    LaunchedEffect(vm.toOpen) {
        val r = vm.toOpen
        if (r != null) {
            vm.toOpen = null
            try {
                val intent = if (r.share) {
                    Intent(Intent.ACTION_SEND).setType(r.mime).putExtra(Intent.EXTRA_STREAM, r.uri)
                } else {
                    Intent(Intent.ACTION_VIEW).setDataAndType(r.uri, r.mime)
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.clipData = ClipData.newRawUri("", r.uri)
                ctx.startActivity(Intent.createChooser(intent, r.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (e: Exception) {
                vm.message = Strs.get(R.string.msg_no_app)
            }
        }
    }

    // ডাউনলোডের ধাপ: নিশ্চিতকরণ → ডিফল্ট ফোল্ডার বা ফোল্ডার বাছাই
    val req = vm.dlRequest
    LaunchedEffect(req, vm.dlConfirmed) {
        if (req != null && vm.dlConfirmed && !vm.dlLaunched) {
            val def = vm.defaultDownloadTree()
            if (def != null) {
                vm.downloadToTree(req, def)
                vm.clearDownloadRequest()
            } else {
                vm.dlLaunched = true
                if (req.size == 1) saver.launch(req[0].name) else treePicker.launch(null)
            }
        }
    }

    BackHandler(enabled = vm.canBack) { vm.back() }

    val showFab = vm.viewer == null && vm.overlay == Overlay.NONE && vm.selected.isEmpty() && (vm.tab == 0 || vm.tab == 1)

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    val items = listOf<Triple<Int?, androidx.compose.ui.graphics.vector.ImageVector, Int>>(
                        Triple(R.string.tab_home, Icons.Filled.Home, 0),
                        Triple(R.string.tab_browse, Ic.Folder, 1),
                        Triple(R.string.tab_fav, Icons.Filled.Favorite, 2),
                        Triple(R.string.tab_settings, Icons.Filled.Settings, 3),
                        Triple(null, Icons.Filled.Image, 4)
                    )
                    items.forEach { (label, icon, idx) ->
                        NavigationBarItem(
                            selected = vm.tab == idx, onClick = { vm.selectTab(idx) },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(if (label == null) "Photos" else S(label)) }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (showFab) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (vm.tab == 1) {
                            SmallFloatingActionButton(onClick = { newFolderDlg = true }) {
                                Icon(Ic.FolderAdd, contentDescription = S(R.string.new_folder))
                            }
                        }
                        FloatingActionButton(onClick = {
                            host.upload(if (vm.tab == 1) vm.currentFolder else vm.defaultUploadFolder())
                        }) { Icon(Ic.Upload, contentDescription = S(R.string.upload)) }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (vm.tab) {
                    0 -> HomeScreen(vm, host)
                    1 -> BrowseScreen(vm, host)
                    2 -> PhotosScreen(vm)
                    3 -> FavoritesScreen(vm, host)
                    else -> SettingsScreen(vm)
                }
                when (vm.overlay) {
                    Overlay.TRANSFERS -> TransfersScreen(vm)
                    Overlay.TRASH -> TrashScreen(vm)
                    Overlay.NONE -> {}
                }
            }
        }
        val vs = vm.viewer
        if (vs != null) {
            ViewerScreen(vm, vs, host)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }

    // ---------- শিট ও ডায়ালগ ----------
    menuEntry?.let { e ->
        EntrySheet(vm, e, host, onDismiss = { menuEntry = null },
            onRename = { renameEntry = e }, onMove = { moveEntryDlg = e })
    }
    menuFolder?.let { f ->
        FolderSheet(vm, f, onDismiss = { menuFolder = null },
            onRename = { renameFolderDlg = f }, onColor = { colorFolderDlg = f },
            onMove = { moveFolderDlg = f }, onDelete = { deleteFolderDlg = f })
    }
    if (newFolderDlg) {
        InputDialog(S(R.string.new_folder), "", S(R.string.create),
            onOk = { vm.createFolder(it, if (vm.tab == 1) vm.currentFolder else ""); newFolderDlg = false },
            onCancel = { newFolderDlg = false })
    }
    renameEntry?.let { e ->
        InputDialog(S(R.string.rename), e.name, S(R.string.save),
            onOk = { vm.renameFile(e, it); renameEntry = null }, onCancel = { renameEntry = null })
    }
    renameFolderDlg?.let { f ->
        InputDialog(S(R.string.rename), f.name, S(R.string.save),
            onOk = { vm.renameFolder(f, it); renameFolderDlg = null }, onCancel = { renameFolderDlg = null })
    }
    moveEntryDlg?.let { e ->
        FolderPickDialog(vm, S(R.string.move_to), onPick = { vm.moveEntry(e, it); moveEntryDlg = null }, onCancel = { moveEntryDlg = null })
    }
    moveFolderDlg?.let { f ->
        FolderPickDialog(vm, S(R.string.move_to), onPick = { vm.moveFolder(f, it); moveFolderDlg = null }, onCancel = { moveFolderDlg = null })
    }
    if (moveSelDlg) {
        FolderPickDialog(vm, S(R.string.move_n_to, vm.selected.size),
            onPick = { vm.moveSelected(it); moveSelDlg = false }, onCancel = { moveSelDlg = false })
    }
    detailsEntry?.let { e -> DetailsDialog(vm, e, onClose = { detailsEntry = null }) }
    colorFolderDlg?.let { f ->
        AlertDialog(
            onDismissRequest = { colorFolderDlg = null },
            title = { Text(S(R.string.folder_color)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FOLDER_COLORS.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { c ->
                                ColorDot(
                                    if (c == 0) MaterialTheme.colorScheme.primary else Color(c),
                                    f.color == c, true
                                ) { vm.setFolderColor(f, c); colorFolderDlg = null }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { colorFolderDlg = null }) { Text(S(R.string.cancel)) } }
        )
    }
    deleteFolderDlg?.let { f ->
        ConfirmDialog(S(R.string.delete_folder_title), S(R.string.delete_folder_body, f.name), S(R.string.trash_action),
            onOk = { vm.deleteFolder(f); deleteFolderDlg = null }, onCancel = { deleteFolderDlg = null })
    }
    if (trashSelDlg) {
        ConfirmDialog(S(R.string.trash_sel_title), S(R.string.trash_sel_body, vm.selected.size), S(R.string.trash_action),
            onOk = { vm.trash(vm.selectedEntries()); trashSelDlg = false }, onCancel = { trashSelDlg = false })
    }
    vm.pendingUp?.let { p -> UploadDialog(vm, p) }
    if (vm.shared.isNotEmpty()) {
        FolderPickDialog(vm, S(R.string.share_where, vm.shared.size),
            onPick = { vm.uploadShared(it) }, onCancel = { vm.cancelShared() })
    }
    vm.pendingRestore?.let { b ->
        ConfirmDialog(S(R.string.restore_title),
            S(R.string.restore_body, b.entries.size, b.folders.size, fmtDateTime(b.date)),
            S(R.string.restore),
            onOk = { vm.applyRestore() }, onCancel = { vm.pendingRestore = null })
    }
    if (req != null && !vm.dlConfirmed) {
        ConfirmDialog(S(R.string.dl_confirm_title), S(R.string.dl_confirm_body, req.size), S(R.string.download),
            onOk = { vm.dlConfirmed = true }, onCancel = { vm.clearDownloadRequest() })
    }
}
