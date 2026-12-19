package app.docarchive.android.data

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Runs uploads at app scope, so rotating the phone or leaving the sheet does not
 * abandon a 20 MB PDF halfway up a mobile connection. Files go one at a time: the
 * backend reads each body fully into memory, and a family VPS has little of it.
 */
class UploadCoordinator(
    private val repo: Repository,
    private val preparer: UploadPreparer,
    private val scope: CoroutineScope,
) {
    sealed interface State {
        data object Idle : State

        /** [fileName] is null while a photo is still being straightened and compressed. */
        data class Working(val fileName: String?, val progress: Float, val index: Int, val total: Int) : State

        data class Finished(val uploaded: List<Document>, val failures: List<Throwable>) : State
    }

    private sealed interface Source {
        data class Picked(val uri: Uri) : Source
        data class Photo(val file: File) : Source
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _pending = MutableStateFlow<List<Uri>>(emptyList())

    /** Files shared into the app while nobody was signed in, waiting for a sign-in. */
    val pending: StateFlow<List<Uri>> = _pending.asStateFlow()

    private var job: Job? = null

    val isBusy: Boolean get() = _state.value is State.Working

    fun holdShared(uris: List<Uri>) {
        _pending.value = _pending.value + uris
    }

    fun takePending(): List<Uri> = _pending.value.also { _pending.value = emptyList() }

    fun uploadUris(uris: List<Uri>) = start(uris.map(Source::Picked))

    fun uploadPhoto(file: File) = start(listOf(Source.Photo(file)))

    /** The UI has shown the result; go back to idle. */
    fun acknowledge() {
        if (_state.value is State.Finished) _state.value = State.Idle
    }

    fun cancel() {
        job?.cancel()
        job = null
        _pending.value = emptyList()
        _state.value = State.Idle
    }

    private fun start(sources: List<Source>) {
        if (sources.isEmpty() || isBusy) return
        job = scope.launch {
            val uploaded = mutableListOf<Document>()
            val failures = mutableListOf<Throwable>()
            sources.forEachIndexed { i, source ->
                _state.value = State.Working(null, 0f, i + 1, sources.size)
                try {
                    val prepared = when (source) {
                        is Source.Picked -> preparer.fromUri(source.uri)
                        is Source.Photo -> preparer.fromCamera(source.file)
                    }
                    try {
                        _state.value = State.Working(prepared.displayName, 0f, i + 1, sources.size)
                        uploaded += repo.upload(prepared) { p ->
                            _state.value = State.Working(prepared.displayName, p, i + 1, sources.size)
                        }
                    } finally {
                        prepared.file.delete()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures += e
                }
            }
            _state.value = State.Finished(uploaded, failures)
        }
    }
}
