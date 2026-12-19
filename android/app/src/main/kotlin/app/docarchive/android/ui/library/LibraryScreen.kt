@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package app.docarchive.android.ui.library

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.docarchive.android.R
import app.docarchive.android.data.DocStatus
import app.docarchive.android.data.Document
import app.docarchive.android.data.UploadCoordinator
import app.docarchive.android.data.User
import app.docarchive.android.ui.LocalContainer
import app.docarchive.android.ui.LocalSnackbar
import app.docarchive.android.ui.components.AccountBadge
import app.docarchive.android.ui.components.FolderTabs
import app.docarchive.android.ui.components.PrimaryButton
import app.docarchive.android.ui.components.SecondaryButton
import app.docarchive.android.ui.components.SmallStamp
import app.docarchive.android.ui.components.TagLabel
import app.docarchive.android.ui.components.YearHeader
import app.docarchive.android.ui.theme.Archive
import app.docarchive.android.util.ItalianDates
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import java.io.File

@Composable
fun LibraryScreen(
    user: User,
    server: HttpUrl,
    onOpenDocument: (Int) -> Unit,
    onManageUsers: () -> Unit,
) {
    val container = LocalContainer.current
    val vm: LibraryViewModel = viewModel { LibraryViewModel(container.repository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val query by vm.queryText.collectAsStateWithLifecycle()
    val visitTypes by vm.visitTypes.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val uploadState by container.uploads.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = Archive.colors

    var sheet by rememberSaveable { mutableStateOf(Sheet.None) }
    var capturePath by rememberSaveable { mutableStateOf<String?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = capturePath?.let(::File)
        capturePath = null
        if (saved && file != null && file.length() > 0) container.uploads.uploadPhoto(file) else file?.delete()
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) container.uploads.uploadUris(uris)
    }

    fun startCamera() {
        val file = container.preparer.newCaptureFile()
        capturePath = file.path
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        try {
            takePicture.launch(uri)
        } catch (_: ActivityNotFoundException) {
            capturePath = null
            scope.launch { snackbar.showSnackbar(context.getString(R.string.upload_no_camera)) }
        }
    }

    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, state.documents.size) { if (nearEnd) vm.loadMore() }

    Scaffold(
        containerColor = c.paper,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (uploadState !is UploadCoordinator.State.Working) {
                ExtendedFloatingActionButton(
                    onClick = { sheet = Sheet.Upload },
                    containerColor = c.timbro,
                    contentColor = c.onTimbro,
                    shape = RoundedCornerShape(8.dp),
                    icon = { Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null) },
                    text = { Text(stringResource(R.string.library_upload), style = MaterialTheme.typography.labelLarge) },
                )
            }
        },
        bottomBar = {
            (uploadState as? UploadCoordinator.State.Working)?.let { UploadBar(it) }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = vm::refresh,
            modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 96.dp),
            ) {
                item(key = "head") {
                    LibraryHeader(
                        email = user.email,
                        query = query,
                        onQuery = vm::setQuery,
                        sheetFilterCount = state.filters.sheetFilterCount,
                        onFilters = { sheet = Sheet.Filters },
                        onAccount = { sheet = Sheet.Account },
                    )
                }
                item(key = "tabs") {
                    val all = stringResource(R.string.library_all_types)
                    FolderTabs(
                        tabs = listOf<Pair<Int?, String>>(null to all) + visitTypes.map { it.id to it.label },
                        selected = state.filters.visitTypeId,
                        onSelect = vm::setVisitType,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                if (state.filters.sheetFilterCount > 0) {
                    item(key = "active") {
                        ActiveFilters(
                            filters = state.filters,
                            tagNames = tags.associate { it.id to it.name },
                            onClearFrom = { vm.setDateFrom(null) },
                            onClearTo = { vm.setDateTo(null) },
                            onClearTag = vm::toggleTag,
                        )
                    }
                }
                item(key = "progress") {
                    // Results already on screen stay put while the next ones load: a thin
                    // line says the list is changing, without blanking it.
                    Box(Modifier.fillMaxWidth().height(3.dp)) {
                        if (state.loading && state.documents.isNotEmpty()) {
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.timbro, trackColor = c.band)
                        }
                    }
                }

                when {
                    state.error != null && state.documents.isEmpty() -> item(key = "error") {
                        Message(
                            title = state.error!!.resolve(),
                            action = stringResource(R.string.action_retry),
                            onAction = vm::retry,
                            error = true,
                        )
                    }
                    state.loading && state.documents.isEmpty() -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = c.timbro, strokeWidth = 3.dp)
                        }
                    }
                    state.documents.isEmpty() && state.filters.isEmpty -> item(key = "empty") {
                        Message(
                            title = stringResource(R.string.library_empty_title),
                            body = stringResource(R.string.library_empty_body),
                            action = stringResource(R.string.library_upload_first),
                            onAction = { sheet = Sheet.Upload },
                        )
                    }
                    state.documents.isEmpty() -> item(key = "none") {
                        Message(
                            title = stringResource(R.string.library_no_results),
                            action = stringResource(R.string.library_clear_filters),
                            onAction = vm::clearAll,
                        )
                    }
                }

                state.sections.forEach { section ->
                    stickyHeader(key = "year-${section.year}") {
                        YearHeader(
                            title = section.year?.toString() ?: stringResource(R.string.library_undated),
                            count = pluralStringResource(R.plurals.library_count, section.documents.size, section.documents.size),
                            condensed = section.year != null,
                        )
                    }
                    itemsIndexed(section.documents, key = { _, d -> d.id }) { i, doc ->
                        DocumentRow(doc = doc, banded = i % 2 == 1, onClick = { onOpenDocument(doc.id) })
                    }
                }

                if (state.loadingMore) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = c.timbro, strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        Sheet.None -> Unit
        Sheet.Upload -> UploadSheet(
            onDismiss = { sheet = Sheet.None },
            onCamera = { sheet = Sheet.None; startCamera() },
            onFiles = { sheet = Sheet.None; pickFiles.launch(arrayOf("application/pdf", "image/*")) },
        )
        Sheet.Filters -> FilterSheet(
            filters = state.filters,
            tags = tags,
            onDismiss = { sheet = Sheet.None },
            onDateFrom = vm::setDateFrom,
            onDateTo = vm::setDateTo,
            onToggleTag = vm::toggleTag,
            onReset = vm::clearSheetFilters,
        )
        Sheet.Account -> AccountSheet(
            user = user,
            server = server,
            onDismiss = { sheet = Sheet.None },
            onManageUsers = { sheet = Sheet.None; onManageUsers() },
            onSignOut = { sheet = Sheet.None; container.session.signOut() },
        )
    }
}

private enum class Sheet { None, Upload, Filters, Account }

@Composable
private fun LibraryHeader(
    email: String,
    query: String,
    onQuery: (String) -> Unit,
    sheetFilterCount: Int,
    onFilters: () -> Unit,
    onAccount: () -> Unit,
) {
    val c = Archive.colors
    val focus = LocalFocusManager.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.library_title), style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
            AccountBadge(email = email, label = stringResource(R.string.account_open), onClick = onAccount)
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .background(c.band, RoundedCornerShape(6.dp))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = c.inkSoft)
                Spacer(Modifier.width(10.dp))
                val hint = stringResource(R.string.library_search_hint)
                Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                    if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                        cursorBrush = SolidColor(c.timbro),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.library_search_clear), tint = c.inkSoft)
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            val active = sheetFilterCount > 0
            val label = if (active) {
                pluralStringResource(R.plurals.library_filters_active, sheetFilterCount, sheetFilterCount)
            } else {
                stringResource(R.string.library_filters)
            }
            Row(
                Modifier
                    .heightIn(min = 52.dp)
                    .background(if (active) c.ink else c.band, RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onFilters)
                    .semantics { contentDescription = label }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = if (active) c.paper else c.ink)
                if (active) {
                    Spacer(Modifier.width(6.dp))
                    Text(sheetFilterCount.toString(), style = MaterialTheme.typography.labelLarge, color = c.paper)
                }
            }
        }
    }
}

/** The filters set in the sheet, each removable in one tap without reopening it. */
@Composable
private fun ActiveFilters(
    filters: app.docarchive.android.data.DocumentFilters,
    tagNames: Map<Int, String>,
    onClearFrom: () -> Unit,
    onClearTo: () -> Unit,
    onClearTag: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filters.dateFrom?.let { RemovableFilter(stringResource(R.string.library_from, ItalianDates.short(it)), onClearFrom) }
        filters.dateTo?.let { RemovableFilter(stringResource(R.string.library_to, ItalianDates.short(it)), onClearTo) }
        filters.tagIds.sorted().forEach { id -> RemovableFilter(tagNames[id] ?: "#$id") { onClearTag(id) } }
    }
}

@Composable
private fun RemovableFilter(text: String, onRemove: () -> Unit) {
    val c = Archive.colors
    val description = stringResource(R.string.library_remove_filter, text)
    Row(
        Modifier
            .background(c.band, RoundedCornerShape(5.dp))
            .clickable(role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = description }
            .heightIn(min = 36.dp)
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = c.ink)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Outlined.Close, contentDescription = null, tint = c.inkSoft, modifier = Modifier.size(16.dp))
    }
}

/** One document, one line of the ledger: stamp, name, what kind of visit, tags. */
@Composable
private fun DocumentRow(doc: Document, banded: Boolean, onClick: () -> Unit) {
    val c = Archive.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (banded) c.band else c.paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SmallStamp(doc.docDate, seed = doc.id, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(doc.displayName, style = MaterialTheme.typography.titleMedium, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            doc.visitType?.let { Text(it.label, style = MaterialTheme.typography.bodyMedium, color = c.inkSoft) }
            StatusLine(doc.status)
            if (doc.tags.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    doc.tags.forEach { TagLabel(it.name) }
                }
            }
        }
    }
}

/** Only the states worth a look: OCR still running, or OCR that failed. Done is silent. */
@Composable
fun StatusLine(status: DocStatus, modifier: Modifier = Modifier) {
    val c = Archive.colors
    val (text, failed) = when (status) {
        DocStatus.Uploaded -> stringResource(R.string.status_uploaded) to false
        DocStatus.OcrRunning -> stringResource(R.string.status_running) to false
        DocStatus.OcrFailed -> stringResource(R.string.status_failed) to true
        else -> return
    }
    Row(modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (failed) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = c.ricetta, modifier = Modifier.size(15.dp))
        } else {
            CircularProgressIndicator(Modifier.size(12.dp), color = c.timbro, strokeWidth = 1.5.dp)
        }
        Spacer(Modifier.width(7.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (failed) c.ricetta else c.timbro)
    }
}

/** Where the Carica button was, while files go up: name, count, how far along. */
@Composable
private fun UploadBar(state: UploadCoordinator.State.Working) {
    val c = Archive.colors
    Column(Modifier.fillMaxWidth().background(c.ink).navigationBarsPadding()) {
        LinearProgressIndicator(
            progress = { state.progress },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = c.band,
            trackColor = c.ink,
            drawStopIndicator = {},
        )
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = c.paper, strokeWidth = 2.dp)
            Spacer(Modifier.width(14.dp))
            val name = state.fileName ?: stringResource(R.string.upload_preparing)
            Text(
                if (state.total > 1) stringResource(R.string.upload_progress_many, state.index, state.total, name)
                else stringResource(R.string.upload_progress, name),
                style = MaterialTheme.typography.bodyMedium,
                color = c.paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text("${(state.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = c.paper)
        }
    }
}

/** Empty, no results, or failed: say what is going on and offer the next step. */
@Composable
private fun Message(title: String, action: String, onAction: () -> Unit, body: String? = null, error: Boolean = false) {
    val c = Archive.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp)) {
        Text(
            title,
            style = if (error) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            color = if (error) c.ricetta else c.ink,
        )
        if (body != null) {
            Spacer(Modifier.height(10.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = c.inkSoft)
        }
        Spacer(Modifier.height(20.dp))
        if (error) SecondaryButton(action, onAction) else PrimaryButton(action, onAction)
    }
}
