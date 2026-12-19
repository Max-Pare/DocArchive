package app.docarchive.android.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.max

/** Turns what the user picked, shared or photographed into a [PreparedUpload]. */
class UploadPreparer(private val context: Context) {

    private val stagingDir get() = File(context.cacheDir, "uploads").apply { mkdirs() }

    /** A file from the picker or from another app's "Share". */
    suspend fun fromUri(uri: Uri): PreparedUpload = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name: String? = null
        var declaredSize: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(c::getString)
                declaredSize = c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let(c::getLong)
            }
        }
        val mime = UploadTypes.resolve(resolver.getType(uri), name)
            ?: throw UploadRejected(UploadRejected.Reason.Unsupported, name)
        if ((declaredSize ?: 0) > UploadTypes.MAX_BYTES) throw UploadRejected(UploadRejected.Reason.TooLarge, name)

        val staged = File(stagingDir, UUID.randomUUID().toString())
        val copied = try {
            resolver.openInputStream(uri)?.use { input ->
                staged.outputStream().use { output -> copyCapped(input, output) }
            } ?: throw UploadRejected(UploadRejected.Reason.Unreadable, name)
        } catch (e: IOException) {
            staged.delete()
            throw UploadRejected(UploadRejected.Reason.Unreadable, name)
        } catch (e: SecurityException) {
            staged.delete()
            throw UploadRejected(UploadRejected.Reason.Unreadable, name)
        }
        when {
            copied < 0 -> { staged.delete(); throw UploadRejected(UploadRejected.Reason.TooLarge, name) }
            copied == 0L -> { staged.delete(); throw UploadRejected(UploadRejected.Reason.Empty, name) }
        }
        PreparedUpload(staged, name ?: "documento.${UploadTypes.extensionFor(mime)}", mime)
    }

    /**
     * A photo from the camera, straightened and resized before it leaves the phone.
     *
     * Phones store the pixels sideways and record the rotation in EXIF; the backend
     * hands the pixels to Tesseract as they are, so an unrotated photo of a referto
     * OCRs to nothing. Downscaling to ~3000 px on the long side keeps A4 text at
     * roughly 250 DPI, plenty for OCR, and turns a 12 MB photo into about 1.5 MB.
     */
    suspend fun fromCamera(photo: File): PreparedUpload = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photo.path, bounds)
            if (bounds.outWidth <= 0) throw UploadRejected(UploadRejected.Reason.Empty, null)

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= TARGET_LONG_SIDE) sample *= 2
            val decoded = BitmapFactory.decodeFile(photo.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw UploadRejected(UploadRejected.Reason.Unreadable, null)

            val scale = TARGET_LONG_SIDE.toFloat() / max(decoded.width, decoded.height)
            val matrix = Matrix().apply {
                if (scale < 1f) postScale(scale, scale)
                postRotate(exifRotation(photo).toFloat())
            }
            val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (upright !== decoded) decoded.recycle()

            val staged = File(stagingDir, UUID.randomUUID().toString() + ".jpg")
            staged.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            upright.recycle()

            val name = "Foto " + LocalDateTime.now().format(PHOTO_NAME) + ".jpg"
            PreparedUpload(staged, name, "image/jpeg")
        } finally {
            photo.delete()
        }
    }

    /** Where the camera app should write its photo. Lives under a FileProvider path. */
    fun newCaptureFile(): File =
        File(File(context.cacheDir, "capture").apply { mkdirs() }, "scatto-${UUID.randomUUID()}.jpg")

    private fun exifRotation(photo: File): Int = when (
        ExifInterface(photo.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    /** Copies at most [UploadTypes.MAX_BYTES]; returns -1 if the source is longer than that. */
    private fun copyCapped(input: java.io.InputStream, output: java.io.OutputStream): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return total
            total += read
            if (total > UploadTypes.MAX_BYTES) return -1
            output.write(buffer, 0, read)
        }
    }

    private companion object {
        const val TARGET_LONG_SIDE = 3000
        const val JPEG_QUALITY = 88
        val PHOTO_NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm")
    }
}
