package app.docarchive.android.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.OffsetDateTime

// Mirrors backend/app/schemas/*.py. Field names follow the API (snake_case) through
// @SerialName; unknown fields are ignored so a newer backend never breaks the app.

val ApiJson = Json {
    ignoreUnknownKeys = true
    // A PATCH has to be able to say "clear this field": null must go on the wire.
    explicitNulls = true
    encodeDefaults = true
}

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object OffsetDateTimeSerializer : KSerializer<OffsetDateTime> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("OffsetDateTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: OffsetDateTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): OffsetDateTime = OffsetDateTime.parse(decoder.decodeString())
}

@Serializable
data class Token(@SerialName("access_token") val accessToken: String)

@Serializable
data class User(
    val id: Int,
    val email: String,
    @SerialName("is_admin") val isAdmin: Boolean,
    @Serializable(OffsetDateTimeSerializer::class)
    @SerialName("created_at") val createdAt: OffsetDateTime,
)

@Serializable
data class NewUser(
    val email: String,
    val password: String,
    @SerialName("is_admin") val isAdmin: Boolean,
)

@Serializable
data class VisitType(val id: Int, val key: String, val label: String)

@Serializable
data class Tag(val id: Int, val name: String)

@Serializable
data class NewTag(val name: String)

/** The four values the backend writes to `documents.status`. */
enum class DocStatus {
    Uploaded, OcrRunning, OcrDone, OcrFailed, Unknown;

    /** OCR has not finished yet, so the status will still change on its own. */
    val isPending: Boolean get() = this == Uploaded || this == OcrRunning

    companion object {
        fun of(raw: String): DocStatus = when (raw) {
            "uploaded" -> Uploaded
            "ocr_running" -> OcrRunning
            "ocr_done" -> OcrDone
            "ocr_failed" -> OcrFailed
            else -> Unknown
        }
    }
}

@Serializable
data class Document(
    val id: Int,
    @SerialName("original_filename") val originalFilename: String,
    @SerialName("mime_type") val mimeType: String,
    @SerialName("file_size") val fileSize: Long,
    @Serializable(LocalDateSerializer::class)
    @SerialName("doc_date") val docDate: LocalDate? = null,
    @SerialName("visit_type") val visitType: VisitType? = null,
    val title: String? = null,
    val notes: String? = null,
    @SerialName("status") val rawStatus: String,
    val tags: List<Tag> = emptyList(),
    @Serializable(OffsetDateTimeSerializer::class)
    @SerialName("created_at") val createdAt: OffsetDateTime,
    @Serializable(OffsetDateTimeSerializer::class)
    @SerialName("updated_at") val updatedAt: OffsetDateTime,
) {
    val status: DocStatus get() = DocStatus.of(rawStatus)

    /** What to call the document wherever it is listed: its title, else its file name. */
    val displayName: String get() = title?.takeIf { it.isNotBlank() } ?: originalFilename

    val isPdf: Boolean get() = mimeType == "application/pdf"
}

/**
 * Every field is always sent: this is a full replacement of the editable fields, as the
 * web client does it, so a field the user cleared reaches the server as null.
 */
@Serializable
data class DocumentPatch(
    @Serializable(LocalDateSerializer::class)
    @SerialName("doc_date") val docDate: LocalDate?,
    @SerialName("visit_type_id") val visitTypeId: Int?,
    val title: String?,
    val notes: String?,
    @SerialName("tag_ids") val tagIds: List<Int>,
)

@Serializable
data class OcrSuggestion(
    @Serializable(LocalDateSerializer::class)
    @SerialName("doc_date") val docDate: LocalDate? = null,
    @SerialName("visit_type_id") val visitTypeId: Int? = null,
    @SerialName("visit_type_key") val visitTypeKey: String? = null,
    @SerialName("suggested_tags") val suggestedTags: List<String> = emptyList(),
    @SerialName("ocr_text_excerpt") val ocrTextExcerpt: String? = null,
    @SerialName("status") val rawStatus: String,
) {
    val status: DocStatus get() = DocStatus.of(rawStatus)
}

/** The Archivio filters. Mirrors the query parameters of `GET /documents`. */
data class DocumentFilters(
    val query: String = "",
    val visitTypeId: Int? = null,
    val dateFrom: LocalDate? = null,
    val dateTo: LocalDate? = null,
    val tagIds: Set<Int> = emptySet(),
) {
    /** Filters other than the search box and the visit-type tabs: the ones in the sheet. */
    val sheetFilterCount: Int
        get() = (if (dateFrom != null) 1 else 0) + (if (dateTo != null) 1 else 0) + tagIds.size

    val isEmpty: Boolean
        get() = query.isBlank() && visitTypeId == null && sheetFilterCount == 0
}
