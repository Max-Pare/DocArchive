package app.docarchive.android.ui.document

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.docarchive.android.data.Document
import app.docarchive.android.data.DocumentPatch
import app.docarchive.android.data.PdfPages
import app.docarchive.android.data.Repository
import app.docarchive.android.data.Tag
import app.docarchive.android.data.UploadTypes
import app.docarchive.android.ui.UiText
import app.docarchive.android.ui.toUiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.max

class DocumentViewModel(
    private val repo: Repository,
    private val id: Int,
    /** Outlives this ViewModel: closing the PDF renderer must finish after onCleared. */
    private val appScope: CoroutineScope,
) : ViewModel() {

    /** The editable fields, exactly as PATCH /documents/{id} receives them. */
    data class Form(
        val title: String = "",
        val date: LocalDate? = null,
        val visitTypeId: Int? = null,
        val tagIds: Set<Int> = emptySet(),
        val notes: String = "",
    ) {
        fun toPatch() = DocumentPatch(
            docDate = date,
            visitTypeId = visitTypeId,
            title = title.trim().ifEmpty { null },
            notes = notes.trim().ifEmpty { null },
            tagIds = tagIds.sorted(),
        )

        companion object {
            fun of(doc: Document) = Form(
                title = doc.title.orEmpty(),
                date = doc.docDate,
                visitTypeId = doc.visitType?.id,
                tagIds = doc.tags.map { it.id }.toSet(),
                notes = doc.notes.orEmpty(),
            )
        }
    }

    /** What Auto-fill found, for the screen to put into words. */
    data class Autofill(val foundDate: Boolean, val foundType: Boolean, val tagCount: Int, val unreadable: Boolean)

    sealed interface Preview {
        data object Loading : Preview
        data class Pdf(val pages: PdfPages) : Preview
        data class Picture(val bitmap: ImageBitmap) : Preview
        /** A TIFF: Android cannot draw it, another app can open it. */
        data object Unavailable : Preview
        data class Failed(val message: UiText) : Preview
    }

    data class State(
        val doc: Document? = null,
        val loadError: UiText? = null,
        val form: Form = Form(),
        val saved: Form = Form(),
        val saving: Boolean = false,
        val autofilling: Boolean = false,
        val autofill: Autofill? = null,
        val ocrExcerpt: String? = null,
        /** Bumped whenever a date lands on the form, to press the stamp. */
        val landing: Int = 0,
        val deleting: Boolean = false,
    ) {
        val dirty: Boolean get() = doc != null && form != saved
    }

    sealed interface Event {
        data object Saved : Event
        data object Deleted : Event
        data class Failed(val message: UiText) : Event
        data class Share(val file: File, val mimeType: String) : Event
        data class OpenWith(val file: File, val mimeType: String) : Event
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _preview = MutableStateFlow<Preview>(Preview.Loading)
    val preview: StateFlow<Preview> = _preview.asStateFlow()

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    val tags: StateFlow<List<Tag>> = repo.tags
    val visitTypes = repo.visitTypes

    private var pollJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loadError = null) }
            try {
                val doc = repo.document(id)
                _state.update { it.copy(doc = doc, form = Form.of(doc), saved = Form.of(doc)) }
                watchOcr()
                loadPreview(doc)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadError = e.toUiText()) }
            }
        }
    }

    fun setTitle(value: String) = _state.update { it.copy(form = it.form.copy(title = value)) }

    fun setNotes(value: String) = _state.update { it.copy(form = it.form.copy(notes = value)) }

    fun setVisitType(id: Int?) = _state.update { it.copy(form = it.form.copy(visitTypeId = id)) }

    fun setDate(date: LocalDate?) = _state.update {
        it.copy(form = it.form.copy(date = date), landing = if (date != null) it.landing + 1 else it.landing)
    }

    fun toggleTag(tagId: Int) = _state.update {
        val ids = it.form.tagIds
        it.copy(form = it.form.copy(tagIds = if (tagId in ids) ids - tagId else ids + tagId))
    }

    fun addTag(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            try {
                val tag = repo.tagsNamed(listOf(name.trim())).single()
                _state.update { it.copy(form = it.form.copy(tagIds = it.form.tagIds + tag.id)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(Event.Failed(e.toUiText()))
            }
        }
    }

    fun save() {
        val s = _state.value
        if (s.saving || s.doc == null) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val doc = repo.save(id, s.form.toPatch())
                _state.update { it.copy(doc = doc, saving = false, form = Form.of(doc), saved = Form.of(doc)) }
                _events.send(Event.Saved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false) }
                _events.send(Event.Failed(e.toUiText()))
            }
        }
    }

    /**
     * Re-runs OCR and copies what it suggests into the form. Nothing is saved: the
     * person checks the suggestions and saves, same as the web client.
     */
    fun autofill() {
        if (_state.value.autofilling) return
        _state.update { it.copy(autofilling = true, autofill = null) }
        viewModelScope.launch {
            try {
                val s = repo.autofill(id)
                val suggestedTags = repo.tagsNamed(s.suggestedTags)
                val refreshed = runCatching { repo.document(id) }.getOrNull()
                _state.update { st ->
                    val f = st.form
                    val newTagIds = suggestedTags.map { it.id }.filterNot { it in f.tagIds }
                    st.copy(
                        doc = refreshed ?: st.doc,
                        form = f.copy(
                            date = s.docDate ?: f.date,
                            visitTypeId = s.visitTypeId ?: f.visitTypeId,
                            tagIds = f.tagIds + newTagIds,
                        ),
                        autofilling = false,
                        autofill = Autofill(
                            foundDate = s.docDate != null,
                            foundType = s.visitTypeId != null,
                            tagCount = newTagIds.size,
                            unreadable = s.status == app.docarchive.android.data.DocStatus.OcrFailed,
                        ),
                        ocrExcerpt = s.ocrTextExcerpt,
                        landing = if (s.docDate != null) st.landing + 1 else st.landing,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(autofilling = false) }
                _events.send(Event.Failed(e.toUiText()))
            }
        }
    }

    fun delete() {
        if (_state.value.deleting) return
        _state.update { it.copy(deleting = true) }
        viewModelScope.launch {
            try {
                repo.delete(id)
                _events.send(Event.Deleted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(deleting = false) }
                _events.send(Event.Failed(e.toUiText()))
            }
        }
    }

    fun share() = handOff { file, mime -> Event.Share(file, mime) }

    fun openWith() = handOff { file, mime -> Event.OpenWith(file, mime) }

    private fun handOff(event: (File, String) -> Event) {
        val doc = _state.value.doc ?: return
        viewModelScope.launch {
            try {
                _events.send(event(repo.shareableFile(doc), doc.mimeType))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(Event.Failed(e.toUiText()))
            }
        }
    }

    fun retryPreview() {
        _state.value.doc?.let(::loadPreview)
    }

    private fun loadPreview(doc: Document) {
        viewModelScope.launch {
            _preview.value = Preview.Loading
            _preview.value = try {
                val file = repo.originalFile(doc)
                when {
                    doc.isPdf -> Preview.Pdf(PdfPages.open(file))
                    UploadTypes.canPreviewImage(doc.mimeType) ->
                        decode(file)?.let { Preview.Picture(it) } ?: Preview.Unavailable
                    else -> Preview.Unavailable
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Preview.Failed(e.toUiText())
            }
        }
    }

    /** Large enough to read a referto zoomed in, small enough not to exhaust the heap. */
    private suspend fun decode(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_SIDE) sample *= 2
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }

    /** While OCR is still running, refresh the status so the line under the preview clears itself. */
    private fun watchOcr() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (_state.value.doc?.status?.isPending == true) {
                delay(POLL_MS)
                val fresh = runCatching { repo.document(id) }.getOrNull() ?: continue
                // Only the status: the form belongs to the person editing it.
                _state.update { it.copy(doc = it.doc?.copy(rawStatus = fresh.rawStatus)) }
            }
        }
    }

    override fun onCleared() {
        (_preview.value as? Preview.Pdf)?.pages?.let { pages -> appScope.launch { pages.close() } }
    }

    private companion object {
        const val POLL_MS = 3000L
        const val MAX_IMAGE_SIDE = 2400
    }
}
