package app.docarchive.android.data

/** What the backend accepts (backend/app/config.py: allowed_mime_types, max_upload_bytes). */
object UploadTypes {
    const val MAX_BYTES: Long = 25L * 1024 * 1024

    val allowed = setOf("application/pdf", "image/jpeg", "image/png", "image/tiff", "image/webp")

    // Names other apps actually hand over for the same formats.
    private val aliases = mapOf(
        "image/jpg" to "image/jpeg",
        "image/pjpeg" to "image/jpeg",
        "image/tif" to "image/tiff",
        "image/x-tiff" to "image/tiff",
        "application/x-pdf" to "application/pdf",
    )

    private val byExtension = mapOf(
        "pdf" to "application/pdf",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "tif" to "image/tiff",
        "tiff" to "image/tiff",
        "webp" to "image/webp",
    )

    /**
     * The MIME type to upload under, or null when the backend would refuse the file.
     * The declared type wins when it is one we accept; otherwise the extension decides,
     * because file managers routinely declare application/octet-stream for a PDF.
     */
    fun resolve(declared: String?, fileName: String?): String? {
        val normalized = declared?.substringBefore(';')?.trim()?.lowercase()?.let { aliases[it] ?: it }
        if (normalized in allowed) return normalized
        val extension = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
        return byExtension[extension]
    }

    fun extensionFor(mimeType: String): String = when (mimeType) {
        "application/pdf" -> "pdf"
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/tiff" -> "tiff"
        "image/webp" -> "webp"
        else -> "bin"
    }

    /** Android decodes these natively; TIFF it does not, so a TIFF gets "open with" instead of a preview. */
    fun canPreviewImage(mimeType: String): Boolean =
        mimeType == "image/jpeg" || mimeType == "image/png" || mimeType == "image/webp"
}

/** A file staged in the cache, checked against [UploadTypes], ready to send. */
data class PreparedUpload(val file: java.io.File, val displayName: String, val mimeType: String)

class UploadRejected(val reason: Reason, val fileName: String?) : Exception(reason.name) {
    enum class Reason { Unsupported, TooLarge, Empty, Unreadable }
}
