package com.masud.tgvault

import android.graphics.BitmapFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// ======================= হোম =======================
@Composable
fun CatTile(c: Cat, st: CatStat, modifier: Modifier, onClick: () -> Unit) {
    val tint = Color(c.color)
    Surface(
        shape = RoundedCornerShape(16.dp), color = tint.copy(alpha = 0.12f),
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint), contentAlignment = Alignment.Center) {
                Icon(catIcon(c), null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(S(c.labelRes), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    "${st.count} · ${fmtSize(st.bytes)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatBox(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun HomeScreen(vm: MainVM, host: UiHost) {
    LaunchedEffect(Unit) { vm.refreshStatus() }
    val active = vm.tasks.count {
        it.state == TransferManager.State.QUEUED || it.state == TransferManager.State.RUNNING
    }
    var menu by remember { mutableStateOf(false) }
    val cats = listOf(Cat.IMAGE, Cat.VIDEO, Cat.PDF, Cat.DOC, Cat.AUDIO, Cat.ARCHIVE, Cat.OTHER)
    val stats = remember(vm.entries) { cats.associateWith { vm.catStat(it) } }
    val total = remember(vm.entries) { vm.catStat(Cat.ALL) }
    val recent = vm.recentFiles(8)
    val top = vm.topFolders(4)

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) { Icon(Ic.Cloud, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(12.dp))
                Text("TG Vault", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) {
                    IconButton(onClick = { vm.overlay = Overlay.TRANSFERS }) {
                        Icon(Ic.Transfer, contentDescription = S(R.string.transfers))
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = S(R.string.more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(S(R.string.backup_now)) }, onClick = { menu = false; vm.backupNow() })
                        DropdownMenuItem(text = { Text(S(R.string.new_folder)) }, onClick = { menu = false; host.newFolder() })
                        DropdownMenuItem(text = { Text(S(R.string.trash)) }, onClick = { menu = false; vm.overlay = Overlay.TRASH })
                    }
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clickable { vm.startSearch() }
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(S(R.string.search_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Icon(Ic.Filter, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SectionHeader(S(R.string.file_types)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { c ->
                            CatTile(c, stats[c] ?: CatStat(0, 0L), Modifier.weight(1f)) { vm.browseCategory(c) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item { SectionHeader(S(R.string.storage_overview)) }
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        StatBox("${total.count}", S(R.string.stat_files), Modifier.weight(1f))
                        StatBox("${vm.folders.size}", S(R.string.stat_folders), Modifier.weight(1f))
                        StatBox(fmtSize(total.bytes), S(R.string.stat_size), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val dot = when (vm.online) {
                            true -> Color(0xFF1D9E75)
                            false -> MaterialTheme.colorScheme.error
                            null -> MaterialTheme.colorScheme.outline
                        }
                        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when (vm.online) {
                                true -> S(R.string.status_connected, vm.botName)
                                false -> S(R.string.status_offline)
                                null -> S(R.string.status_checking)
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (vm.lastBackup > 0) S(R.string.last_backup, fmtDateTime(vm.lastBackup)) else S(R.string.no_backup_yet),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(S(R.string.my_folders), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.browseFolder("") }) { Text(S(R.string.see_all)) }
            }
        }
        if (top.isEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(S(R.string.no_folders), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = { host.newFolder() }) { Text(S(R.string.new_folder)) }
                }
            }
        } else {
            items(top, key = { "hf" + it.id }) { f ->
                Box(Modifier.padding(bottom = 8.dp)) {
                    FolderItem(vm, f, grid = false, onClick = { vm.browseFolder(f.id) }, onMenu = { host.folderMenu(f) })
                }
            }
        }
        item { SectionHeader(S(R.string.recent_files)) }
        if (recent.isEmpty()) {
            item { Text(S(R.string.no_files_yet), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent, key = { "rc" + it.messageId }) { e ->
                        Column(Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).clickable { vm.openEntry(e, recent) }) {
                            Thumb(vm, e, Modifier.size(96.dp))
                            Text(
                                displayName(e, vm.settings.showExt.value), style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ======================= ব্রাউজ =======================
@Composable
fun SelectionBar(vm: MainVM, files: List<Entry>, host: UiHost) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Filled.Close, contentDescription = S(R.string.cancel)) }
        Text(S(R.string.n_selected, vm.selected.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = { vm.selectAll(files) }) { Text(S(R.string.select_all)) }
        IconButton(onClick = { vm.favSelected() }) { Icon(Icons.Filled.FavoriteBorder, contentDescription = S(R.string.favorite)) }
        IconButton(onClick = { host.downloadSelected() }) { Icon(Ic.Download, contentDescription = S(R.string.download)) }
        IconButton(onClick = { host.moveSelected() }) { Icon(Ic.Folder, contentDescription = S(R.string.move)) }
        IconButton(onClick = { host.trashSelected() }) { Icon(Icons.Filled.Delete, contentDescription = S(R.string.trash_action)) }
    }
}

private fun LazyGridScope.folderItems(vm: MainVM, folders: List<Folder>, grid: Boolean, host: UiHost) {
    if (folders.isEmpty()) return
    item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(S(R.string.folders_title)) }
    items(folders, key = { "f" + it.id }) { f ->
        FolderItem(vm, f, grid, onClick = { vm.openFolder(f.id) }, onMenu = { host.folderMenu(f) })
    }
}

private fun LazyGridScope.fileItems(vm: MainVM, files: List<Entry>, grid: Boolean, selecting: Boolean, host: UiHost) {
    if (files.isEmpty()) return
    item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(S(R.string.files_title, files.size)) }
    items(files, key = { "e" + it.messageId }) { e ->
        FileItem(
            vm, e, grid, selected = e.messageId in vm.selected, selecting = selecting,
            onClick = { if (selecting) vm.toggleSelect(e) else vm.openEntry(e, files) },
            onMenu = { host.entryMenu(e) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(vm: MainVM, host: UiHost) {
    val st = vm.settings
    val files = vm.browseFiles()
    val folders = vm.browseFolders()
    val selecting = vm.selected.isNotEmpty()
    val grid = st.layout.value == 1
    val cols = if (grid) st.gridCols.value else 1
    var sortMenu by remember { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val searching = vm.globalSearch
    val cur = vm.folders.find { it.id == vm.currentFolder }

    LaunchedEffect(vm.focusSearch) {
        if (vm.focusSearch) {
            delay(200)
            try { focus.requestFocus() } catch (e: Exception) { }
            vm.focusSearch = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            SelectionBar(vm, files, host)
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (cur != null || searching) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.Filled.ArrowBack, contentDescription = S(R.string.back)) }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    if (searching) S(R.string.results_title) else (cur?.name ?: S(R.string.tab_browse)),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showFilter = true }) {
                    BadgedBox(badge = { if (vm.filterActive) Badge() }) {
                        Icon(Ic.Filter, contentDescription = S(R.string.filter))
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Ic.Sort, contentDescription = S(R.string.sort)) }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        val keys = listOf(R.string.sort_name, R.string.sort_date, R.string.sort_size, R.string.sort_type)
                        keys.forEachIndexed { i, r ->
                            DropdownMenuItem(
                                text = { Text(S(r)) },
                                leadingIcon = { if (st.sortKey.value == i) Icon(Icons.Filled.Check, null) },
                                onClick = { st.sortKey.set(i); sortMenu = false }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(S(if (st.sortAsc.value) R.string.sort_asc else R.string.sort_desc)) },
                            onClick = { st.sortAsc.set(!st.sortAsc.value); sortMenu = false }
                        )
                    }
                }
                IconButton(onClick = { st.layout.set(if (grid) 0 else 1) }) {
                    Icon(if (grid) Ic.List else Ic.Grid, contentDescription = S(R.string.layout))
                }
            }
        }
        OutlinedTextField(
            value = vm.query, onValueChange = { vm.query = it },
            placeholder = { Text(S(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            singleLine = true, shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus)
        )
        if (!searching) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    S(R.string.home_root), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { vm.openFolder("") }.padding(vertical = 4.dp)
                )
                vm.crumbs().forEach { f ->
                    Icon(Icons.Filled.KeyboardArrowRight, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        f.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { vm.openFolder(f.id) }.padding(vertical = 4.dp)
                    )
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(Cat.values().toList()) { c ->
                FilterChip(
                    selected = vm.category == c,
                    onClick = { vm.category = c },
                    label = { Text(S(c.labelRes)) }
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (st.foldersFirst.value) {
                folderItems(vm, folders, grid, host)
                fileItems(vm, files, grid, selecting, host)
            } else {
                fileItems(vm, files, grid, selecting, host)
                folderItems(vm, folders, grid, host)
            }
            if (folders.isEmpty() && files.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Ic.Folder, null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (searching) S(R.string.nothing_found) else S(R.string.empty_folder),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showFilter) {
        AlertDialog(
            onDismissRequest = { showFilter = false },
            title = { Text(S(R.string.filter)) },
            text = {
                Column {
                    FieldLabel(S(R.string.filter_size))
                    ChipsRow(
                        listOf(S(R.string.any), "< 1 MB", "1-10 MB", "10-100 MB", "> 100 MB"),
                        vm.fSize, { vm.fSize = it }
                    )
                    FieldLabel(S(R.string.filter_date))
                    ChipsRow(
                        listOf(S(R.string.any), S(R.string.d_today), S(R.string.d_7), S(R.string.d_30), S(R.string.d_year)),
                        vm.fDate, { vm.fDate = it }
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showFilter = false }) { Text(S(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { vm.fSize = 0; vm.fDate = 0; showFilter = false }) { Text(S(R.string.reset)) } }
        )
    }
}

// ======================= ফেভারিট =======================
@Composable
fun FavoritesScreen(vm: MainVM, host: UiHost) {
    val files = vm.favFiles()
    val folders = vm.favFolders()
    val selecting = vm.selected.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            SelectionBar(vm, files, host)
        } else {
            Text(S(R.string.tab_fav), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
        }
        if (files.isEmpty() && folders.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Filled.FavoriteBorder, null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(8.dp))
                Text(S(R.string.fav_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (folders.isNotEmpty()) {
                    item { SectionHeader(S(R.string.folders_title)) }
                    items(folders, key = { "ff" + it.id }) { f ->
                        FolderItem(vm, f, grid = false, onClick = { vm.browseFolder(f.id) }, onMenu = { host.folderMenu(f) })
                    }
                }
                if (files.isNotEmpty()) {
                    item { SectionHeader(S(R.string.files_title, files.size)) }
                    items(files, key = { "fe" + it.messageId }) { e ->
                        FileItem(
                            vm, e, grid = false, selected = e.messageId in vm.selected, selecting = selecting,
                            onClick = { if (selecting) vm.toggleSelect(e) else vm.openEntry(e, files) },
                            onMenu = { host.entryMenu(e) }
                        )
                    }
                }
            }
        }
    }
}


// ======================= Photos =======================
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PhotosScreen(vm: MainVM) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var newestFirst by remember { mutableStateOf(true) }

    val media = remember(vm.live, query, filter, newestFirst) {
        vm.live.filter { e ->
            val c = catOf(e)
            val isMedia = c == Cat.IMAGE || c == Cat.VIDEO
            val filterOk = when (filter) {
                "Photos" -> c == Cat.IMAGE
                "Videos" -> c == Cat.VIDEO
                else -> isMedia
            }
            isMedia && filterOk &&
                (query.isBlank() || e.name.contains(query.trim(), ignoreCase = true))
        }.sortedWith(if (newestFirst) compareByDescending<Entry> { it.date } else compareBy<Entry> { it.date })
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            "Photos & Videos",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true,
            label = { Text("Search photos and videos") }
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("All", "Photos", "Videos").forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item) }
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { newestFirst = !newestFirst }) {
                Text(if (newestFirst) "Newest" else "Oldest")
            }
        }
        if (media.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No photos or videos found")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(media, key = { it.messageId }) { entry ->
                    val thumbFile = remember(entry.messageId) { Thumbs.file(ctx, entry.messageId) }
                    val bitmap = remember(entry.messageId, thumbFile.lastModified(), thumbFile.length()) {
                        if (thumbFile.exists()) {
                            try { BitmapFactory.decodeFile(thumbFile.absolutePath)?.asImageBitmap() }
                            catch (_: Exception) { null }
                        } else null
                    }
                    val selected = entry.messageId in vm.selected
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                            .combinedClickable(
                                onClick = {
                                    if (vm.selected.isNotEmpty()) vm.toggleSelect(entry)
                                    else vm.openEntry(entry, media)
                                },
                                onLongClick = { vm.toggleSelect(entry) }
                            )
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = entry.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(if (catOf(entry) == Cat.VIDEO) "VIDEO" else "PHOTO")
                                }
                            }
                        }
                        if (catOf(entry) == Cat.VIDEO) {
                            Surface(
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text("▶", color = Color.White, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                            }
                        }
                        if (selected) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
