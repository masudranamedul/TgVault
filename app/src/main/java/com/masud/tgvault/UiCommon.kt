package com.masud.tgvault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun S(id: Int, vararg a: Any): String {
    val c = LocalContext.current
    val s = c.getString(id)
    return if (a.isEmpty()) s else String.format(Locale.US, s, *a)
}

fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

fun fmtSize(b: Long): String = when {
    b < 0 -> "?"
    b < 1024 -> "$b B"
    b < 1024L * 1024 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
    b < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
    else -> String.format(Locale.US, "%.2f GB", b / 1073741824.0)
}

fun fmtDate(ms: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
fun fmtDateTime(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

fun displayName(e: Entry, showExt: Boolean): String {
    if (showExt) return e.name
    val n = e.name.substringBeforeLast('.', e.name)
    return n.ifEmpty { e.name }
}

fun catIcon(c: Cat): ImageVector = when (c) {
    Cat.IMAGE -> Ic.Image
    Cat.VIDEO -> Ic.Video
    Cat.PDF -> Ic.Doc
    Cat.DOC -> Ic.Doc
    Cat.AUDIO -> Ic.Audio
    Cat.ARCHIVE -> Ic.Archive
    Cat.ALL -> Ic.Folder
    Cat.OTHER -> Ic.Doc
}

val FOLDER_COLORS = listOf(
    0, 0xFFD85A30.toInt(), 0xFFBA7517.toInt(), 0xFF1D9E75.toInt(),
    0xFF378ADD.toInt(), 0xFF7F77DD.toInt(), 0xFFD4537E.toInt(), 0xFF5F6B7A.toInt()
)

/** স্ক্রিন বদলের জন্য UI থেকে শেলের কাছে অনুরোধ. */
class UiHost(
    val entryMenu: (Entry) -> Unit,
    val folderMenu: (Folder) -> Unit,
    val upload: (String) -> Unit,
    val newFolder: () -> Unit,
    val moveSelected: () -> Unit,
    val trashSelected: () -> Unit,
    val downloadSelected: () -> Unit,
    val details: (Entry) -> Unit
)

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp)
    )
}

@Composable
fun Thumb(vm: MainVM, e: Entry, modifier: Modifier) {
    val cat = catOf(e)
    val wants = vm.settings.showThumbs.value && (cat == Cat.IMAGE || cat == Cat.VIDEO || cat == Cat.PDF)
    val bmp by produceState<ImageBitmap?>(null, e.messageId, e.thumbId, wants) {
        value = if (wants) withContext(Dispatchers.IO) { vm.loadThumb(e) } else null
    }
    val tint = Color(cat.color)
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(bitmap = b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (cat == Cat.VIDEO) {
                Icon(
                    Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White,
                    modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                )
            }
        } else {
            Icon(catIcon(cat), contentDescription = null, tint = tint, modifier = Modifier.fillMaxSize(0.5f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItem(
    vm: MainVM, e: Entry, grid: Boolean, selected: Boolean, selecting: Boolean,
    onClick: () -> Unit, onMenu: () -> Unit
) {
    val st = vm.settings
    val name = displayName(e, st.showExt.value)
    val partsLabel = if (e.parts.size > 1) S(R.string.n_parts, e.parts.size) else ""
    val infoParts = mutableListOf<String>()
    if (st.showSize.value) infoParts.add(fmtSize(e.size))
    if (st.showDate.value) infoParts.add(fmtDate(e.date))
    if (partsLabel.isNotEmpty()) infoParts.add(partsLabel)
    val info = infoParts.joinToString(" · ")
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    Surface(
        shape = RoundedCornerShape(16.dp), color = bg,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(
            onClick = onClick, onLongClick = { vm.toggleSelect(e) }
        )
    ) {
        if (!grid) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(vm, e, Modifier.size(52.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (info.isNotEmpty()) {
                        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (e.fav) {
                    Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                }
                if (selecting) {
                    Checkbox(checked = selected, onCheckedChange = { vm.toggleSelect(e) })
                } else {
                    IconButton(onClick = onMenu) { Icon(Icons.Filled.MoreVert, contentDescription = S(R.string.more)) }
                }
            }
        } else {
            Column(Modifier.padding(8.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                    Thumb(vm, e, Modifier.fillMaxSize())
                    if (selecting) {
                        Checkbox(checked = selected, onCheckedChange = { vm.toggleSelect(e) }, modifier = Modifier.align(Alignment.TopStart))
                    } else {
                        IconButton(
                            onClick = onMenu,
                            modifier = Modifier.align(Alignment.TopEnd).size(32.dp)
                                .clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
                        ) { Icon(Icons.Filled.MoreVert, contentDescription = S(R.string.more), modifier = Modifier.size(18.dp)) }
                    }
                    if (e.fav) {
                        Icon(
                            Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (info.isNotEmpty()) {
                    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun FolderItem(vm: MainVM, f: Folder, grid: Boolean, onClick: () -> Unit, onMenu: () -> Unit) {
    val tint = if (f.color != 0) Color(f.color) else MaterialTheme.colorScheme.primary
    val n = vm.folderCount(f.id)
    val info = S(R.string.n_items, n) + " · " + fmtDate(vm.folderModified(f))
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
    ) {
        if (!grid) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) { Icon(Ic.Folder, null, tint = tint, modifier = Modifier.size(28.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (f.fav) Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                IconButton(onClick = onMenu) { Icon(Icons.Filled.MoreVert, contentDescription = S(R.string.more)) }
            }
        } else {
            Column(Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Folder, null, tint = tint, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.weight(1f))
                    if (f.fav) Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    IconButton(onClick = onMenu, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = S(R.string.more), modifier = Modifier.size(18.dp))
                    }
                }
                Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(S(R.string.n_items, n), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ================= ডায়ালগ =================
@Composable
fun InputDialog(title: String, initial: String, confirm: String, onOk: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onOk(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(S(R.string.cancel)) } }
    )
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onOk: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onOk) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(S(R.string.cancel)) } }
    )
}

@Composable
fun FolderPickDialog(vm: MainVM, title: String, onPick: (String) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                item {
                    TextButton(onClick = { onPick("") }, modifier = Modifier.fillMaxWidth()) {
                        Text(S(R.string.home_root), modifier = Modifier.fillMaxWidth())
                    }
                }
                items(vm.folders, key = { it.id }) { f ->
                    TextButton(onClick = { onPick(f.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(vm.pathName(f), modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text(S(R.string.cancel)) } }
    )
}

@Composable
fun UploadDialog(vm: MainVM, p: PendingUpload) {
    AlertDialog(
        onDismissRequest = { vm.cancelUpload() },
        title = { Text(S(R.string.up_dialog_title)) },
        text = {
            Column {
                if (p.conflicts.isNotEmpty()) {
                    Text(S(R.string.up_conflict_body, p.conflicts.size, p.items.size))
                    TextButton(onClick = { vm.confirmUpload(1) }, modifier = Modifier.fillMaxWidth()) { Text(S(R.string.same_keep), modifier = Modifier.fillMaxWidth()) }
                    TextButton(onClick = { vm.confirmUpload(2) }, modifier = Modifier.fillMaxWidth()) { Text(S(R.string.same_replace), modifier = Modifier.fillMaxWidth()) }
                    TextButton(onClick = { vm.confirmUpload(3) }, modifier = Modifier.fillMaxWidth()) { Text(S(R.string.same_skip), modifier = Modifier.fillMaxWidth()) }
                } else {
                    Text(S(R.string.up_confirm_body, p.items.size, vm.folderName(p.folderId)))
                }
            }
        },
        confirmButton = {
            if (p.conflicts.isEmpty()) TextButton(onClick = { vm.confirmUpload(1) }) { Text(S(R.string.upload)) }
        },
        dismissButton = { TextButton(onClick = { vm.cancelUpload() }) { Text(S(R.string.cancel)) } }
    )
}

// ================= সেটিংস উপাদান =================
@Composable
fun SettingsCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(8.dp))
            }
            content()
        }
    }
}

@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChipsRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, enabled: Boolean = true) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(label) }, enabled = enabled)
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun ClickRow(title: String, onClick: () -> Unit, value: String? = null, danger: Boolean = false, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp).alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ColorDot(color: Color, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(color)
            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}
