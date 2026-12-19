package app.docarchive.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The app's single view of the archive. Screens read the shared catalog (visit types,
 * tags) from here, and [revision] tells the Archivio list to reload after any change
 * made elsewhere: an edit, a delete, an upload.
 */
class Repository(
    private val api: ApiClient,
    private val cacheDir: File,
) {
    private val _visitTypes = MutableStateFlow<List<VisitType>>(emptyList())
    val visitTypes: StateFlow<List<VisitType>> = _visitTypes.asStateFlow()

    private val _tags = MutableStateFlow<List<Tag>>(emptyList())
    val tags: StateFlow<List<Tag>> = _tags.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val downloads = Mutex()

    private fun changed() = _revision.update { it + 1 }

    suspend fun refreshCatalog() {
        // The server sorts by label, which files "Altro" (other) first. It belongs last.
        _visitTypes.value = api.visitTypes().sortedBy { it.key == "other" }
        _tags.value = api.tags()
    }

    suspend fun documents(filters: DocumentFilters, offset: Int): List<Document> =
        api.documents(filters, PAGE_SIZE, offset)

    suspend fun document(id: Int): Document = api.document(id)

    suspend fun save(id: Int, patch: DocumentPatch): Document =
        api.updateDocument(id, patch).also { changed() }

    suspend fun delete(id: Int) {
        api.deleteDocument(id)
        withContext(Dispatchers.IO) { documentFiles().listFiles { f -> f.name.startsWith("$id.") }?.forEach(File::delete) }
        changed()
    }

    suspend fun autofill(id: Int): OcrSuggestion = api.runOcr(id)

    suspend fun upload(prepared: PreparedUpload, onProgress: (Float) -> Unit): Document =
        api.upload(prepared.file, prepared.displayName, prepared.mimeType, onProgress).also { changed() }

    /** Tag ids for [names], creating the ones that do not exist yet (case-insensitive match). */
    suspend fun tagsNamed(names: List<String>): List<Tag> {
        val result = names.map { name ->
            _tags.value.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: createTag(name)
        }
        return result.distinctBy { it.id }
    }

    suspend fun createTag(name: String): Tag {
        // The endpoint is idempotent: it returns the existing tag for a duplicate name.
        val tag = api.createTag(name.trim())
        _tags.update { current -> (current.filterNot { it.id == tag.id } + tag).sortedBy { it.name.lowercase() } }
        return tag
    }

    /**
     * The decrypted original, downloaded once into the cache. The bytes of a document
     * never change after upload (only its metadata does), so the id alone is the key.
     */
    suspend fun originalFile(doc: Document): File = downloads.withLock {
        val dest = File(documentFiles(), "${doc.id}.${UploadTypes.extensionFor(doc.mimeType)}")
        if (!dest.exists()) {
            withContext(Dispatchers.IO) { dest.parentFile?.mkdirs() }
            api.downloadFile(doc.id, dest)
        }
        dest
    }

    /**
     * A copy named like the upload, so a doctor receiving it over mail or a chat app
     * sees "emocromo_marzo.pdf" rather than "42.pdf".
     */
    suspend fun shareableFile(doc: Document): File {
        val original = originalFile(doc)
        return withContext(Dispatchers.IO) {
            val dir = File(cacheDir, "share/${doc.id}").apply { mkdirs() }
            val safeName = doc.originalFilename.replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_").ifBlank { original.name }
            File(dir, safeName).also { if (!it.exists()) original.copyTo(it) }
        }
    }

    suspend fun users(): List<User> = api.users()

    suspend fun createUser(user: NewUser): User = api.createUser(user)

    /** Drops every per-user byte this app holds. Runs on sign-out. */
    fun clear() {
        _visitTypes.value = emptyList()
        _tags.value = emptyList()
        changed()
        listOf("documents", "share", "uploads", "capture").forEach { File(cacheDir, it).deleteRecursively() }
    }

    private fun documentFiles() = File(cacheDir, "documents")

    companion object {
        const val PAGE_SIZE = 50
    }
}
