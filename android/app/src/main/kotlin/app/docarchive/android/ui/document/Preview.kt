package app.docarchive.android.ui.document

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.docarchive.android.R
import app.docarchive.android.data.PdfPages
import app.docarchive.android.ui.components.SecondaryButton
import app.docarchive.android.ui.theme.Archive

/** The viewer's surround: the same in light and dark, so the page is the brightest thing. */
private val ViewerDesk = Color(0xFF0B1120)

/**
 * The document as paper on a desk: the top of the first page, uncropped across its
 * width, in a shadowed sheet. Tapping it opens the full-screen viewer.
 */
@Composable
fun PreviewPane(
    preview: DocumentViewModel.Preview,
    onOpen: () -> Unit,
    onOpenWith: () -> Unit,
    onRetry: () -> Unit,
) {
    val c = Archive.colors
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(c.desk)
            .padding(horizontal = 28.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        val boxWidth = maxWidth
        val widthPx = with(LocalDensity.current) { boxWidth.roundToPx() }
        val sheetMax = 360.dp
        when (preview) {
            DocumentViewModel.Preview.Loading -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.timbro, strokeWidth = 3.dp)
            }
            is DocumentViewModel.Preview.Pdf -> {
                val pages = preview.pages
                val first by produceState<ImageBitmap?>(null, pages, widthPx) {
                    value = pages.render(0, widthPx)?.asImageBitmap()
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Sheet(first, aspect = pages.aspectRatios.firstOrNull() ?: 0.707f, maxHeight = min(sheetMax, boxWidth / 0.707f), onOpen = onOpen)
                    OpenRow(pluralStringResource(R.plurals.doc_pages, pages.pageCount, pages.pageCount), onOpen)
                }
            }
            is DocumentViewModel.Preview.Picture -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val bmp = preview.bitmap
                Sheet(bmp, aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1), maxHeight = sheetMax, onOpen = onOpen)
                OpenRow(null, onOpen)
            }
            DocumentViewModel.Preview.Unavailable -> Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                Text(stringResource(R.string.doc_preview_unavailable), style = MaterialTheme.typography.bodyLarge, color = c.ink)
                Spacer(Modifier.height(12.dp))
                SecondaryButton(stringResource(R.string.doc_open_with), onOpenWith)
            }
            is DocumentViewModel.Preview.Failed -> Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                Text(preview.message.resolve(), style = MaterialTheme.typography.bodyLarge, color = c.ricetta)
                Spacer(Modifier.height(12.dp))
                SecondaryButton(stringResource(R.string.action_retry), onRetry)
            }
        }
    }
}

@Composable
private fun Sheet(bitmap: ImageBitmap?, aspect: Float, maxHeight: androidx.compose.ui.unit.Dp, onOpen: () -> Unit) {
    val label = stringResource(R.string.doc_open_fullscreen)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val natural = maxWidth / aspect.coerceAtLeast(0.2f)
        Box(
            Modifier
                .fillMaxWidth()
                .height(min(natural, maxHeight))
                .shadow(4.dp, RoundedCornerShape(1.dp))
                .background(Color.White)
                .clickable(onClickLabel = label, onClick = onOpen),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap,
                    contentDescription = label,
                    contentScale = ContentScale.FillWidth,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun OpenRow(pages: String?, onOpen: () -> Unit) {
    val c = Archive.colors
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (pages != null) Text(pages, style = MaterialTheme.typography.labelMedium, color = c.ink)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onOpen) {
            Icon(Icons.Outlined.OpenInFull, contentDescription = null, tint = c.ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.doc_fullscreen), style = MaterialTheme.typography.labelLarge, color = c.ink)
        }
    }
}

/**
 * Full screen, for reading the referto or handing the phone to a doctor: dark surround,
 * pinch or double-tap to zoom, swipe between pages, screen kept awake.
 */
@Composable
fun DocumentViewer(preview: DocumentViewModel.Preview, onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Box(Modifier.fillMaxSize().background(ViewerDesk)) {
            val pageCount = (preview as? DocumentViewModel.Preview.Pdf)?.pages?.pageCount ?: 1
            val pager = rememberPagerState { pageCount }
            val caption = if (pageCount > 1) stringResource(R.string.viewer_page, pager.currentPage + 1, pageCount) else null
            when (preview) {
                is DocumentViewModel.Preview.Pdf ->
                    HorizontalPager(pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { index ->
                        PdfPageView(preview.pages, index)
                    }
                is DocumentViewModel.Preview.Picture -> Zoomable(preview.bitmap)
                else -> Unit
            }
            Row(
                Modifier.fillMaxWidth().background(ViewerDesk.copy(alpha = 0.7f)).statusBarsPadding().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.viewer_close), tint = Color.White)
                }
                caption?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = Color.White) }
            }
        }
    }
}

@Composable
private fun PdfPageView(pages: PdfPages, index: Int) {
    val window = LocalWindowInfo.current
    // 1.5x the screen width leaves room to zoom into small print before it blurs.
    val width = (window.containerSize.width * 1.5f).toInt().coerceAtMost(2400)
    val bitmap by produceState<ImageBitmap?>(null, pages, index, width) {
        value = pages.render(index, width)?.asImageBitmap()
    }
    val page = bitmap
    if (page == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
        }
    } else {
        Zoomable(page)
    }
}

/**
 * Pinch to zoom, drag to pan while zoomed, double-tap to toggle 2.5x. At 1x a one-finger
 * drag is left alone, so the pager underneath still swipes between pages.
 */
@Composable
private fun Zoomable(bitmap: ImageBitmap) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = size.width * (s - 1) / 2
        val maxY = size.height * (s - 1) / 2
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                size = this.size
                detectTapGestures(onDoubleTap = { tap ->
                    if (scale > 1f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.5f
                        val center = Offset(this.size.width / 2f, this.size.height / 2f)
                        offset = clamp((center - tap) * (scale - 1), scale)
                    }
                })
            }
            .pointerInput(Unit) {
                size = this.size
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            offset = if (scale == 1f) Offset.Zero else clamp(offset + event.calculatePan(), scale)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
