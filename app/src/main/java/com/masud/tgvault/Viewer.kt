package com.masud.tgvault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private fun decodeImage(f: File, max: Int): ImageBitmap? {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, b)
    var sample = 1
    while (b.outWidth / sample > max || b.outHeight / sample > max) sample *= 2
    val o = BitmapFactory.Options().apply { inSampleSize = sample }
    val raw = BitmapFactory.decodeFile(f.path, o) ?: return null
    val orient = try {
        ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (e: Exception) {
        1
    }
    val deg = when (orient) {
        6 -> 90f
        3 -> 180f
        8 -> 270f
        else -> 0f
    }
    val bmp: Bitmap = if (deg == 0f) raw else
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(deg) }, true)
    return bmp.asImageBitmap()
}

@Composable
private fun CenterMessage(text: String, progress: Float? = null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (progress != null) {
                if (progress > 0f) CircularProgressIndicator(progress = { progress }) else CircularProgressIndicator()
                Text("${(progress * 100).toInt()}%", modifier = Modifier.padding(top = 8.dp))
            }
            if (text.isNotEmpty()) Text(text, modifier = Modifier.padding(16.dp))
        }
    }
}

/** ফাইল ক্যাশে নামিয়ে (প্রগ্রেসসহ) content-এ দেয়. */
@Composable
private fun CachedFile(vm: MainVM, e: Entry, content: @Composable (File) -> Unit) {
    var progress by remember(e.messageId) { mutableStateOf(0f) }
    val result by produceState<Result<File>?>(null, e.messageId) {
        value = withContext(Dispatchers.IO) {
            runCatching { vm.fetchToCache(e) { p -> progress = p } }
        }
    }
    val r = result
    when {
        r == null -> CenterMessage(S(R.string.loading), progress)
        r.isSuccess -> content(r.getOrThrow())
        else -> CenterMessage(S(R.string.load_failed, r.exceptionOrNull()?.message ?: ""))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZoomableImage(bmp: ImageBitmap, onZoom: (Boolean) -> Unit) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val state = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 6f)
        if (scale > 1f) {
            val maxX = box.width * (scale - 1f) / 2f
            val maxY = box.height * (scale - 1f) / 2f
            offset = Offset(
                (offset.x + panChange.x).coerceIn(-maxX, maxX),
                (offset.y + panChange.y).coerceIn(-maxY, maxY)
            )
        } else {
            offset = Offset.Zero
        }
    }
    LaunchedEffect(scale > 1f) { onZoom(scale > 1f) }
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                })
            }
            .transformable(state = state, canPan = { scale > 1f })
    ) {
        Image(
            bitmap = bmp, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer(
                scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y
            )
        )
    }
}

@Composable
private fun ImagePage(vm: MainVM, e: Entry, onZoom: (Boolean) -> Unit) {
    CachedFile(vm, e) { f ->
        val bmp by produceState<ImageBitmap?>(null, f.path) {
            value = withContext(Dispatchers.IO) { try { decodeImage(f, 2048) } catch (ex: Throwable) { null } }
        }
        val b = bmp
        if (b == null) CenterMessage("", 0f) else ZoomableImage(b, onZoom)
    }
}

@Composable
private fun MediaPage(vm: MainVM, e: Entry) {
    CachedFile(vm, e) { f ->
        val ctx = LocalContext.current
        val player = remember(f.path) {
            ExoPlayer.Builder(ctx).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
                prepare()
                playWhenReady = true
            }
        }
        DisposableEffect(player) { onDispose { player.release() } }
        AndroidView(
            factory = { c -> PlayerView(c).apply { this.player = player } },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PdfPage(vm: MainVM, e: Entry) {
    CachedFile(vm, e) { f ->
        var zoom by remember { mutableStateOf(1f) }
        val renderer = remember(f.path) {
            try { PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)) } catch (ex: Exception) { null }
        }
        DisposableEffect(renderer) { onDispose { try { renderer?.close() } catch (ex: Exception) { } } }
        val mutex = remember(f.path) { Mutex() }
        if (renderer == null) {
            CenterMessage(S(R.string.load_failed, ""))
        } else {
            Box(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val pageWidthDp = maxWidth * zoom
                    val pagePx = with(density) { pageWidthDp.toPx().toInt() }.coerceIn(200, 3000)
                    Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                        LazyColumn(
                            Modifier.width(pageWidthDp).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(count = renderer.pageCount) { i ->
                                val page by produceState<ImageBitmap?>(null, i, pagePx) {
                                    value = withContext(Dispatchers.IO) {
                                        mutex.withLock {
                                            try {
                                                val p = renderer.openPage(i)
                                                try {
                                                    val h = (pagePx.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                                                    val bmp = Bitmap.createBitmap(pagePx, h, Bitmap.Config.ARGB_8888)
                                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                    bmp.asImageBitmap()
                                                } finally {
                                                    p.close()
                                                }
                                            } catch (ex: Throwable) {
                                                null
                                            }
                                        }
                                    }
                                }
                                val pb = page
                                if (pb != null) {
                                    Image(bitmap = pb, contentDescription = null, modifier = Modifier.fillMaxWidth())
                                } else {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                    TextButton(onClick = { zoom = (zoom - 0.5f).coerceAtLeast(1f) }) { Text("−") }
                    TextButton(onClick = { zoom = (zoom + 0.5f).coerceAtMost(3f) }) { Text("+") }
                }
            }
        }
    }
}

@Composable
private fun TextPage(vm: MainVM, e: Entry) {
    CachedFile(vm, e) { f ->
        val text by produceState<String?>(null, f.path) {
            value = withContext(Dispatchers.IO) { try { f.readText() } catch (ex: Exception) { "" } }
        }
        SelectionContainer {
            Text(
                text ?: "",
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViewerScreen(vm: MainVM, st: ViewerState, host: UiHost) {
    val list = st.list
    val pager = rememberPagerState(initialPage = st.index.coerceIn(0, list.lastIndex)) { list.size }
    val e = list[pager.currentPage.coerceIn(0, list.lastIndex)]
    val cat = catOf(e)
    val dark = cat == Cat.IMAGE || cat == Cat.VIDEO || cat == Cat.AUDIO
    val bg = if (dark) Color.Black else MaterialTheme.colorScheme.background
    val fg = if (dark) Color.White else MaterialTheme.colorScheme.onBackground
    var zoomed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides fg) {
        Box(Modifier.fillMaxSize().background(bg)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.viewer = null }) { Icon(Icons.Filled.ArrowBack, contentDescription = S(R.string.back)) }
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (list.size > 1) Text("${pager.currentPage + 1} / ${list.size}", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { vm.shareEntry(e) }) { Icon(Icons.Filled.Share, contentDescription = S(R.string.share)) }
                    IconButton(onClick = { host.details(e) }) { Icon(Icons.Filled.Info, contentDescription = S(R.string.details)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = S(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(S(R.string.open_with)) }, onClick = { menu = false; vm.openExternal(e, false) })
                            DropdownMenuItem(text = { Text(S(R.string.download)) }, onClick = { menu = false; vm.requestDownload(listOf(e)) })
                            DropdownMenuItem(
                                text = { Text(S(if (e.fav) R.string.unfavorite else R.string.favorite)) },
                                onClick = { menu = false; vm.toggleFav(e) }
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        cat == Cat.IMAGE -> HorizontalPager(
                            state = pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize()
                        ) { page ->
                            ImagePage(vm, list[page]) { z -> if (page == pager.currentPage) zoomed = z }
                        }
                        cat == Cat.VIDEO || cat == Cat.AUDIO -> MediaPage(vm, e)
                        cat == Cat.PDF -> PdfPage(vm, e)
                        else -> TextPage(vm, e)
                    }
                }
            }
        }
    }
}
