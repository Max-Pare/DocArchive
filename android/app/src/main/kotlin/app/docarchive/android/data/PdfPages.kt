package app.docarchive.android.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Renders PDF pages with the platform's PdfRenderer: no PDF library, nothing extra
 * to ship. PdfRenderer allows one open page at a time, hence the lock.
 */
class PdfPages private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    /** Page width / height, per page, read once on open. */
    val aspectRatios: List<Float>,
) {
    private val lock = Mutex()
    private var closed = false

    val pageCount: Int get() = aspectRatios.size

    /** Page [index] rendered [widthPx] wide on white, or null once closed. */
    suspend fun render(index: Int, widthPx: Int): Bitmap? = lock.withLock {
        if (closed) return@withLock null
        withContext(Dispatchers.IO) {
            val page = renderer.openPage(index)
            try {
                val width = widthPx.coerceIn(1, MAX_RENDER_WIDTH)
                val height = (width / aspectRatios[index]).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                    // PDF pages are transparent by default; paper is white.
                    eraseColor(Color.WHITE)
                    page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            } finally {
                page.close()
            }
        }
    }

    suspend fun close() = lock.withLock {
        if (closed) return@withLock
        closed = true
        renderer.close()
        descriptor.close()
    }

    companion object {
        private const val MAX_RENDER_WIDTH = 2400

        suspend fun open(file: File): PdfPages = withContext(Dispatchers.IO) {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (e: Exception) {
                descriptor.close()
                throw e
            }
            val ratios = (0 until renderer.pageCount).map { i ->
                val page = renderer.openPage(i)
                try {
                    page.width.toFloat() / page.height.coerceAtLeast(1)
                } finally {
                    page.close()
                }
            }
            PdfPages(descriptor, renderer, ratios)
        }
    }
}
