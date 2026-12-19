package app.docarchive.android.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.docarchive.android.data.Document
import app.docarchive.android.data.DocumentFilters
import app.docarchive.android.data.Repository
import app.docarchive.android.data.Tag
import app.docarchive.android.data.VisitType
import app.docarchive.android.ui.UiText
import app.docarchive.android.ui.toUiText
import app.docarchive.android.util.YearSection
import app.docarchive.android.util.groupByYear
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

class LibraryViewModel(private val repo: Repository) : ViewModel() {

    data class State(
        val filters: DocumentFilters = DocumentFilters(),
        val documents: List<Document> = emptyList(),
        val sections: List<YearSection> = emptyList(),
        /** Fetching the first page for the current filters. */
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val loadingMore: Boolean = false,
        val endReached: Boolean = false,
        val error: UiText? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** What is in the search box right now; the search itself waits for typing to pause. */
    private val _queryText = MutableStateFlow("")
    val queryText: StateFlow<String> = _queryText.asStateFlow()

    private val _filters = MutableStateFlow(DocumentFilters())

    val visitTypes: StateFlow<List<VisitType>> = repo.visitTypes
    val tags: StateFlow<List<Tag>> = repo.tags

    private var moreJob: Job? = null
    private var pollJob: Job? = null

    init {
        @OptIn(FlowPreview::class)
        val query = _queryText.debounce { if (it.isBlank()) 0L else 350L }
        viewModelScope.launch {
            var previous: DocumentFilters? = null
            combine(query, _filters, repo.revision) { q, f, _ -> f.copy(query = q.trim()) }
                .collectLatest { filters ->
                    // Same filters means something changed underneath (an edit, an upload):
                    // reload in place, without blanking the list.
                    val quiet = filters == previous
                    previous = filters
                    loadFirstPage(filters, quiet)
                }
        }
    }

    fun setQuery(text: String) {
        _queryText.value = text
    }

    fun setVisitType(id: Int?) = _filters.update { it.copy(visitTypeId = id) }

    fun setDateFrom(date: LocalDate?) = _filters.update { it.copy(dateFrom = date) }

    fun setDateTo(date: LocalDate?) = _filters.update { it.copy(dateTo = date) }

    fun toggleTag(id: Int) = _filters.update {
        it.copy(tagIds = if (id in it.tagIds) it.tagIds - id else it.tagIds + id)
    }

    fun clearSheetFilters() = _filters.update { it.copy(dateFrom = null, dateTo = null, tagIds = emptySet()) }

    fun clearAll() {
        _queryText.value = ""
        _filters.value = DocumentFilters()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            runCatching { repo.refreshCatalog() }
            loadFirstPage(_state.value.filters, quiet = true)
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun retry() {
        viewModelScope.launch { loadFirstPage(_state.value.filters, quiet = false) }
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || s.endReached || s.error != null) return
        moreJob = viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            try {
                val page = repo.documents(s.filters, offset = s.documents.size)
                val all = (s.documents + page).distinctBy { it.id }
                _state.update {
                    it.copy(
                        documents = all,
                        sections = groupByYear(all),
                        loadingMore = false,
                        endReached = page.size < Repository.PAGE_SIZE,
                    )
                }
                watchPending()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Leave the list as it is; scrolling to the end again retries.
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }

    private suspend fun loadFirstPage(filters: DocumentFilters, quiet: Boolean) {
        moreJob?.cancel()
        _state.update {
            it.copy(
                filters = filters,
                loading = true,
                error = null,
                // A new search must not show the old search's results as if they matched.
                documents = if (quiet) it.documents else emptyList(),
                sections = if (quiet) it.sections else emptyList(),
            )
        }
        if (repo.visitTypes.value.isEmpty()) runCatching { repo.refreshCatalog() }
        try {
            val page = repo.documents(filters, offset = 0)
            _state.update {
                it.copy(
                    documents = page,
                    sections = groupByYear(page),
                    loading = false,
                    endReached = page.size < Repository.PAGE_SIZE,
                )
            }
            watchPending()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = e.toUiText()) }
        }
    }

    /**
     * OCR runs in the background after an upload. While any listed document is still
     * waiting for it, check those documents every few seconds so their status line
     * clears by itself.
     */
    private fun watchPending() {
        pollJob?.cancel()
        if (_state.value.documents.none { it.status.isPending }) return
        pollJob = viewModelScope.launch {
            while (true) {
                delay(POLL_MS)
                val pending = _state.value.documents.filter { it.status.isPending }
                if (pending.isEmpty()) break
                val fresh = pending.mapNotNull { runCatching { repo.document(it.id) }.getOrNull() }.associateBy { it.id }
                _state.update { s ->
                    val docs = s.documents.map { fresh[it.id] ?: it }
                    s.copy(documents = docs, sections = groupByYear(docs))
                }
            }
        }
    }

    private companion object {
        const val POLL_MS = 4000L
    }
}
