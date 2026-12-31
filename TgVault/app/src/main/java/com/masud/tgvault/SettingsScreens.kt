package com.masud.tgvault

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(vm: MainVM) {
    when (vm.settingsPage) {
        0 -> SettingsHome(vm)
        1 -> SettingsPage(vm, R.string.set_appearance) { AppearancePage(vm) }
        2 -> SettingsPage(vm, R.string.set_explorer) { ExplorerPage(vm) }
        3 -> SettingsPage(vm, R.string.set_telegram) { TelegramPage(vm) }
        4 -> SettingsPage(vm, R.string.set_transfer) { TransferPage(vm) }
        5 -> SettingsPage(vm, R.string.set_local) { LocalPage(vm) }
        6 -> SettingsPage(vm, R.string.set_cache) { CachePage(vm) }
        else -> SettingsPage(vm, R.string.set_about) { AboutPage(vm) }
    }
}

@Composable
fun SettingsPage(vm: MainVM, titleRes: Int, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.settingsPage = 0 }) { Icon(Icons.Filled.ArrowBack, contentDescription = S(R.string.back)) }
            Text(S(titleRes), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsEntry(icon: ImageVector, titleRes: Int, subRes: Int, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(S(titleRes), style = MaterialTheme.typography.titleMedium)
                Text(S(subRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SettingsHome(vm: MainVM) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
        Text(S(R.string.tab_settings), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        SettingsEntry(Ic.Palette, R.string.set_appearance, R.string.set_appearance_sub) { vm.settingsPage = 1 }
        SettingsEntry(Ic.List, R.string.set_explorer, R.string.set_explorer_sub) { vm.settingsPage = 2 }
        SettingsEntry(Ic.Cloud, R.string.set_telegram, R.string.set_telegram_sub) { vm.settingsPage = 3 }
        SettingsEntry(Ic.Transfer, R.string.set_transfer, R.string.set_transfer_sub) { vm.settingsPage = 4 }
        SettingsEntry(Ic.Download, R.string.set_local, R.string.set_local_sub) { vm.settingsPage = 5 }
        SettingsEntry(Ic.Archive, R.string.set_cache, R.string.set_cache_sub) { vm.settingsPage = 6 }
        SettingsEntry(Icons.Filled.Info, R.string.set_about, R.string.set_about_sub) { vm.settingsPage = 7 }
    }
}

// ---------- ১. চেহারা ও ভাষা ----------
@Composable
fun ColorPickerDialog(initial: Int, onApply: (Int) -> Unit, onCancel: () -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var h by remember { mutableStateOf(hsv[0]) }
    var s by remember { mutableStateOf(hsv[1]) }
    var v by remember { mutableStateOf(hsv[2]) }
    val color = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(S(R.string.custom_color)) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(color)))
                Text(String.format("#%06X", color and 0xFFFFFF), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                FieldLabel(S(R.string.hue))
                Slider(value = h, onValueChange = { h = it }, valueRange = 0f..360f)
                FieldLabel(S(R.string.saturation))
                Slider(value = s, onValueChange = { s = it }, valueRange = 0.2f..1f)
                FieldLabel(S(R.string.brightness))
                Slider(value = v, onValueChange = { v = it }, valueRange = 0.3f..1f)
            }
        },
        confirmButton = { TextButton(onClick = { onApply(color) }) { Text(S(R.string.apply)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(S(R.string.cancel)) } }
    )
}

@Composable
fun AppearancePage(vm: MainVM) {
    val st = vm.settings
    val ctx = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    val dynamicOn = st.dynamic.value && Build.VERSION.SDK_INT >= 31
    SettingsCard(S(R.string.theme)) {
        ChipsRow(listOf(S(R.string.theme_system), S(R.string.theme_light), S(R.string.theme_dark)), st.theme.value, { st.theme.set(it) })
    }
    SettingsCard(S(R.string.accent_color)) {
        if (Build.VERSION.SDK_INT >= 31) {
            SwitchRow(S(R.string.dynamic_colors), st.dynamic.value, { st.dynamic.set(it) }, S(R.string.dynamic_desc))
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PRESET_COLORS.forEachIndexed { i, c ->
                ColorDot(Color(c), st.accent.value == i, !dynamicOn) { st.accent.set(i) }
            }
            ColorDot(Color(st.customColor.value), st.accent.value == 5, !dynamicOn) { showPicker = true }
        }
        Text(S(R.string.accent_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
    SettingsCard(S(R.string.language)) {
        ChipsRow(listOf("বাংলা", "English"), if (st.lang.value == "en") 1 else 0, {
            st.lang.set(if (it == 1) "en" else "bn")
            ctx.findActivity()?.recreate()
        })
    }
    SettingsCard(S(R.string.font_size)) {
        ChipsRow(listOf(S(R.string.size_small), S(R.string.size_default), S(R.string.size_large)), st.fontSize.value, { st.fontSize.set(it) })
    }
    if (showPicker) {
        ColorPickerDialog(
            st.customColor.value,
            onApply = { st.customColor.set(it); st.accent.set(5); showPicker = false },
            onCancel = { showPicker = false }
        )
    }
}

// ---------- ২. ফাইল এক্সপ্লোরার ----------
@Composable
fun ExplorerPage(vm: MainVM) {
    val st = vm.settings
    SettingsCard(S(R.string.sorting)) {
        FieldLabel(S(R.string.default_sort))
        ChipsRow(listOf(S(R.string.sort_name), S(R.string.sort_date), S(R.string.sort_size), S(R.string.sort_type)), st.sortKey.value, { st.sortKey.set(it) })
        FieldLabel(S(R.string.sort_direction))
        ChipsRow(listOf(S(R.string.sort_asc), S(R.string.sort_desc)), if (st.sortAsc.value) 0 else 1, { st.sortAsc.set(it == 0) })
    }
    SettingsCard(S(R.string.layout)) {
        FieldLabel(S(R.string.default_layout))
        ChipsRow(listOf(S(R.string.layout_list), S(R.string.layout_grid)), st.layout.value, { st.layout.set(it) })
        FieldLabel(S(R.string.grid_columns))
        ChipsRow(listOf("2", "3", "4"), st.gridCols.value - 2, { st.gridCols.set(it + 2) })
    }
    SettingsCard(S(R.string.show_details)) {
        SwitchRow(S(R.string.show_ext), st.showExt.value, { st.showExt.set(it) })
        SwitchRow(S(R.string.show_size), st.showSize.value, { st.showSize.set(it) })
        SwitchRow(S(R.string.show_date), st.showDate.value, { st.showDate.set(it) })
        SwitchRow(S(R.string.show_thumbs), st.showThumbs.value, { st.showThumbs.set(it) })
        SwitchRow(S(R.string.folders_first), st.foldersFirst.value, { st.foldersFirst.set(it) })
        SwitchRow(S(R.string.remember_view), st.rememberView.value, { st.rememberView.set(it) }, S(R.string.remember_view_desc))
    }
}

// ---------- ৩. Telegram স্টোরেজ ----------
@Composable
fun TelegramPage(vm: MainVM) {
    val st = vm.settings
    var pickFolder by remember { mutableStateOf(false) }
    var confirmOut by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) vm.exportTo(uri)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importFrom(uri)
    }
    LaunchedEffect(Unit) { vm.refreshStatus() }
    val total = vm.catStat(Cat.ALL)
    SettingsCard(S(R.string.connection)) {
        Text("@${vm.botName}", style = MaterialTheme.typography.titleMedium)
        Text(
            when (vm.online) {
                true -> S(R.string.status_connected_short)
                false -> S(R.string.status_offline)
                null -> S(R.string.status_checking)
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ClickRow(S(R.string.recheck), onClick = { vm.refreshStatus() })
    }
    SettingsCard(S(R.string.index_info)) {
        Text(S(R.string.index_line, total.count, vm.folders.size, fmtSize(total.bytes)), style = MaterialTheme.typography.bodyMedium)
        Text(
            if (vm.lastBackup > 0) S(R.string.last_backup, fmtDateTime(vm.lastBackup)) else S(R.string.no_backup_yet),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (vm.backupError.isNotBlank()) {
            Text(S(R.string.backup_error, vm.backupError), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Text(S(R.string.no_quota_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
    SettingsCard(S(R.string.backup_sync)) {
        SwitchRow(S(R.string.auto_backup), st.autoBackup.value, { st.autoBackup.set(it) }, S(R.string.auto_backup_desc))
        ClickRow(S(R.string.backup_now), onClick = { vm.backupNow() })
        ClickRow(S(R.string.sync_from_backup), onClick = { vm.checkRestore() }, value = S(R.string.sync_from_backup_desc))
        ClickRow(S(R.string.export_json), onClick = { exporter.launch("tgvault_backup.json") })
        ClickRow(S(R.string.import_json), onClick = { importer.launch(arrayOf("*/*")) })
    }
    SettingsCard(S(R.string.upload_defaults)) {
        ClickRow(S(R.string.default_upload_folder), onClick = { pickFolder = true }, value = vm.folderName(st.uploadFolder.value))
    }
    SettingsCard {
        ClickRow(S(R.string.disconnect), onClick = { confirmOut = true }, danger = true)
    }
    if (pickFolder) {
        FolderPickDialog(vm, S(R.string.default_upload_folder), onPick = { st.uploadFolder.set(it); pickFolder = false }, onCancel = { pickFolder = false })
    }
    if (confirmOut) {
        ConfirmDialog(S(R.string.disconnect_title), S(R.string.disconnect_body), S(R.string.disconnect),
            onOk = { confirmOut = false; vm.disconnect() }, onCancel = { confirmOut = false })
    }
}

// ---------- ৪. আপলোড ও ডাউনলোড ----------
@Composable
fun TransferPage(vm: MainVM) {
    val st = vm.settings
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) vm.setDefaultDownloadTree(uri)
    }
    val dl = vm.defaultDownloadTree()
    SettingsCard(S(R.string.downloads)) {
        ClickRow(
            S(R.string.default_download), onClick = { tree.launch(null) },
            value = if (st.dlTree.value.isEmpty()) S(R.string.ask_each_time) else vm.treeLabel(st.dlTree.value)
        )
        if (st.dlTree.value.isNotEmpty()) ClickRow(S(R.string.clear_default), onClick = { st.dlTree.set("") })
        SwitchRow(S(R.string.confirm_download), st.confirmDown.value, { st.confirmDown.set(it) })
        SwitchRow(S(R.string.wifi_download), st.wifiDown.value, { st.wifiDown.set(it) })
        if (st.dlTree.value.isNotEmpty() && dl == null) {
            Text(S(R.string.permission_lost), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
    SettingsCard(S(R.string.uploads)) {
        SwitchRow(S(R.string.confirm_upload), st.confirmUp.value, { st.confirmUp.set(it) })
        SwitchRow(S(R.string.wifi_upload), st.wifiUp.value, { st.wifiUp.set(it) })
        FieldLabel(S(R.string.same_name))
        ChipsRow(listOf(S(R.string.same_ask), S(R.string.same_keep_short), S(R.string.same_replace_short), S(R.string.same_skip_short)), st.sameName.value, { st.sameName.set(it) })
    }
    SettingsCard(S(R.string.reliability)) {
        FieldLabel(S(R.string.retry_count))
        ChipsRow(listOf(S(R.string.off), "1", "2", "3"), st.retry.value, { st.retry.set(it) })
        SwitchRow(S(R.string.notifications), st.notif.value, { st.notif.set(it) })
        SwitchRow(S(R.string.hide_names), st.hideNames.value, { st.hideNames.set(it) })
    }
}

// ---------- ৫. লোকাল স্টোরেজ ----------
@Composable
fun LocalPage(vm: MainVM) {
    val st = vm.settings
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) vm.setDefaultDownloadTree(uri)
    }
    val dl = vm.defaultDownloadTree()
    SettingsCard(S(R.string.linked_folder)) {
        if (st.dlTree.value.isEmpty()) {
            Text(S(R.string.no_linked_folder), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(vm.treeLabel(st.dlTree.value), style = MaterialTheme.typography.titleMedium)
            Text(
                if (dl != null) S(R.string.access_ok) else S(R.string.permission_lost),
                color = if (dl != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        ClickRow(S(R.string.choose_folder), onClick = { tree.launch(null) })
        if (st.dlTree.value.isNotEmpty()) ClickRow(S(R.string.revoke_access), onClick = { st.dlTree.set("") }, danger = true)
        Text(S(R.string.local_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------- ৬. ক্যাশ ও স্টোরেজ ----------
@Composable
fun CachePage(vm: MainVM) {
    val st = vm.settings
    var confirmThumbs by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshCache() }
    val info = vm.cacheInfo
    val limits = listOf(200, 500, 1000, 2000)
    val days = listOf(0, 7, 30, 90)
    SettingsCard(S(R.string.cache_title)) {
        Text(S(R.string.cache_temp, fmtSize(info?.tempBytes ?: 0L)), style = MaterialTheme.typography.bodyMedium)
        Text(S(R.string.cache_thumbs, fmtSize(info?.thumbBytes ?: 0L)), style = MaterialTheme.typography.bodyMedium)
        FieldLabel(S(R.string.cache_limit))
        ChipsRow(limits.map { if (it >= 1000) "${it / 1000} GB" else "$it MB" }, limits.indexOf(st.cacheMb.value).coerceAtLeast(0), { st.cacheMb.set(limits[it]) })
        ClickRow(S(R.string.clear_temp), onClick = { vm.clearTemp() })
        ClickRow(S(R.string.clear_thumbs), onClick = { confirmThumbs = true })
        ClickRow(S(R.string.clear_all_cache), onClick = { confirmAll = true })
        Text(S(R.string.cache_safe_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SettingsCard(S(R.string.trash)) {
        ClickRow(S(R.string.open_trash), onClick = { vm.overlay = Overlay.TRASH }, value = S(R.string.n_items, vm.trashList.size))
        FieldLabel(S(R.string.auto_empty))
        ChipsRow(days.map { if (it == 0) S(R.string.never) else S(R.string.n_days, it) }, days.indexOf(st.trashDays.value).coerceAtLeast(0), { st.trashDays.set(days[it]) })
        SwitchRow(S(R.string.trash_telegram), st.trashTelegram.value, { st.trashTelegram.set(it) }, S(R.string.trash_telegram_desc))
    }
    if (confirmThumbs) {
        ConfirmDialog(S(R.string.clear_thumbs), S(R.string.clear_thumbs_warn), S(R.string.clear),
            onOk = { confirmThumbs = false; vm.clearThumbs() }, onCancel = { confirmThumbs = false })
    }
    if (confirmAll) {
        ConfirmDialog(S(R.string.clear_all_cache), S(R.string.clear_thumbs_warn), S(R.string.clear),
            onOk = { confirmAll = false; vm.clearAllCache() }, onCancel = { confirmAll = false })
    }
}

// ---------- ৭. About ----------
@Composable
fun AboutPage(vm: MainVM) {
    val ctx = LocalContext.current
    var privacy by remember { mutableStateOf(false) }
    val ver = remember {
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
    }
    SettingsCard {
        Text("TG Vault", style = MaterialTheme.typography.headlineSmall)
        Text(S(R.string.app_version, ver), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(S(R.string.app_tagline), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
    }
    SettingsCard(S(R.string.developer)) {
        Text("Masud Rana", style = MaterialTheme.typography.titleMedium)
        Text("masudranamedul@gmail.com", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SettingsCard {
        ClickRow(S(R.string.feedback), onClick = {
            try {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:masudranamedul@gmail.com"))
                    .putExtra(Intent.EXTRA_SUBJECT, "TG Vault feedback")
                ctx.startActivity(i)
            } catch (e: Exception) {
                vm.message = Strs.get(R.string.msg_no_app)
            }
        }, value = S(R.string.feedback_desc))
        ClickRow(S(R.string.privacy_policy), onClick = { privacy = true })
    }
    if (privacy) {
        AlertDialog(
            onDismissRequest = { privacy = false },
            title = { Text(S(R.string.privacy_policy)) },
            text = { Text(S(R.string.privacy_text)) },
            confirmButton = { TextButton(onClick = { privacy = false }) { Text(S(R.string.ok)) } }
        )
    }
}

// ======================= বিন ও ট্রান্সফার =======================
@Composable
fun TrashScreen(vm: MainVM) {
    var forever by remember { mutableStateOf<Entry?>(null) }
    var emptyAll by remember { mutableStateOf(false) }
    val list = vm.trashList
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.overlay = Overlay.NONE }) { Icon(Icons.Filled.ArrowBack, contentDescription = S(R.string.back)) }
                Text(S(R.string.trash), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { emptyAll = true }, enabled = list.isNotEmpty()) { Text(S(R.string.empty_trash)) }
            }
            Text(
                S(if (vm.settings.trashTelegram.value) R.string.trash_info_tg else R.string.trash_info),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(S(R.string.trash_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { "t" + it.messageId }) { e ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Thumb(vm, e, Modifier.size(48.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        fmtSize(e.size) + " · " + S(R.string.deleted_on, fmtDate(e.trashed)),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { vm.restore(listOf(e)) }) { Icon(Icons.Filled.Refresh, contentDescription = S(R.string.restore)) }
                                IconButton(onClick = { forever = e }) { Icon(Icons.Filled.Delete, contentDescription = S(R.string.delete_forever)) }
                            }
                        }
                    }
                }
            }
        }
    }
    forever?.let { e ->
        ConfirmDialog(S(R.string.delete_forever), S(R.string.delete_forever_body, e.name), S(R.string.delete),
            onOk = { vm.deleteForever(listOf(e)); forever = null }, onCancel = { forever = null })
    }
    if (emptyAll) {
        ConfirmDialog(S(R.string.empty_trash), S(R.string.empty_trash_body, list.size), S(R.string.delete),
            onOk = { vm.emptyTrash(); emptyAll = false }, onCancel = { emptyAll = false })
    }
}

@Composable
fun TransfersScreen(vm: MainVM) {
    val list = vm.tasks.toList().asReversed()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.overlay = Overlay.NONE }) { Icon(Icons.Filled.ArrowBack, contentDescription = S(R.string.back)) }
                Text(S(R.string.transfers), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { TransferManager.clearFinished() }) { Text(S(R.string.clear_finished)) }
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(S(R.string.no_transfers), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { t ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    when (t.kind) {
                                        TransferManager.Kind.UP -> Ic.Upload
                                        TransferManager.Kind.DOWN -> Ic.Download
                                        TransferManager.Kind.OPEN -> Ic.Doc
                                    },
                                    null, tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    when (t.state) {
                                        TransferManager.State.RUNNING -> {
                                            LinearProgressIndicator(progress = { t.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                                            Text("${(t.progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                                        }
                                        TransferManager.State.QUEUED -> Text(S(R.string.tr_queued), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        TransferManager.State.DONE -> Text(S(R.string.tr_done), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                        TransferManager.State.FAILED -> Text(t.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2)
                                    }
                                }
                                if (t.state == TransferManager.State.FAILED) {
                                    TextButton(onClick = { TransferManager.retry(t) }) { Text(S(R.string.retry)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
