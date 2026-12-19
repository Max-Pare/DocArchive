@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.docarchive.android.ui.document

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.docarchive.android.R
import app.docarchive.android.ui.LocalContainer
import app.docarchive.android.ui.LocalSnackbar
import app.docarchive.android.ui.components.LargeStamp
import app.docarchive.android.ui.components.LinedChoice
import app.docarchive.android.ui.components.LinedField
import app.docarchive.android.ui.components.Notice
import app.docarchive.android.ui.components.PrimaryButton
import app.docarchive.android.ui.components.SecondaryButton
import app.docarchive.android.ui.components.SelectableTag
import app.docarchive.android.ui.components.ArchiveDatePicker
import app.docarchive.android.ui.library.StatusLine
import app.docarchive.android.ui.theme.Archive
import app.docarchive.android.util.formatBytes
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DocumentScreen(id: Int, onDone: () -> Unit) {
    val container = LocalContainer.current
    val vm: DocumentViewModel = viewModel { DocumentViewModel(container.repository, id, container.scope) }
    val state by vm.state.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val visitTypes by vm.visitTypes.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val c = Archive.colors

    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var leaveAfterSave by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var viewer by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val done by rememberUpdatedState(onDone)
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                DocumentViewModel.Event.Saved -> {
                    // App scope: the message must outlive this screen if we are leaving it.
                    container.scope.launch { snackbar.showSnackbar(context.getString(R.string.doc_saved)) }
                    if (leaveAfterSave) done()
                }
                DocumentViewModel.Event.Deleted -> {
                    container.scope.launch { snackbar.showSnackbar(context.getString(R.string.doc_deleted)) }
                    done()
                }
                is DocumentViewModel.Event.Failed -> {
                    leaveAfterSave = false
                    snackbar.showSnackbar(event.message.resolve(context))
                }
                is DocumentViewModel.Event.Share -> context.handOff(event.file, event.mimeType, share = true) {
                    container.scope.launch { snackbar.showSnackbar(context.getString(R.string.doc_no_app)) }
                }
                is DocumentViewModel.Event.OpenWith -> context.handOff(event.file, event.mimeType, share = false) {
                    container.scope.launch { snackbar.showSnackbar(context.getString(R.string.doc_no_app)) }
                }
            }
        }
    }

    fun leave() {
        if (state.dirty) confirmLeave = true else onDone()
    }
    BackHandler(enabled = state.dirty) { confirmLeave = true }

    Scaffold(
        containerColor = c.paper,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.doc?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = ::leave) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state.doc != null) {
                        IconButton(onClick = vm::share) {
                            Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.doc_share))
                        }
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.doc_more))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.paper) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.doc_open_with)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                                    onClick = { menu = false; vm.openWith() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.doc_delete), color = c.ricetta) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = c.ricetta) },
                                    onClick = { menu = false; confirmDelete = true },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = c.paper,
                    titleContentColor = c.ink,
                    navigationIconContentColor = c.ink,
                    actionIconContentColor = c.ink,
                ),
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = state.dirty,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(c.paper)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    PrimaryButton(
                        text = stringResource(if (state.saving) R.string.doc_saving else R.string.doc_save),
                        onClick = vm::save,
                        busy = state.saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { padding ->
        val doc = state.doc
        when {
            doc == null && state.loadError != null -> Column(Modifier.padding(padding).padding(24.dp)) {
                Notice(state.loadError!!.resolve(), error = true)
                Spacer(Modifier.height(16.dp))
                SecondaryButton(stringResource(R.string.action_retry), vm::load)
            }
            doc == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.timbro)
            }
            else -> Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                PreviewPane(
                    preview = preview,
                    onOpen = { viewer = true },
                    onOpenWith = vm::openWith,
                    onRetry = vm::retryPreview,
                )
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.doc_file_info, doc.originalFilename, formatBytes(doc.fileSize)),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSoft,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StatusLine(doc.status)

                    Spacer(Modifier.height(28.dp))
                    LargeStamp(
                        date = state.form.date,
                        seed = doc.id,
                        landing = state.landing,
                        onClick = { pickDate = true },
                        modifier = Modifier.padding(start = 4.dp),
                    )

                    Spacer(Modifier.height(28.dp))
                    SecondaryButton(
                        text = stringResource(if (state.autofilling) R.string.doc_autofill_running else R.string.doc_autofill),
                        onClick = vm::autofill,
                        busy = state.autofilling,
                        leading = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(R.string.doc_autofill_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSoft,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    state.autofill?.let { found ->
                        Spacer(Modifier.height(12.dp))
                        Notice(autofillMessage(found), error = found.unreadable)
                    }

                    Spacer(Modifier.height(24.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        LinedField(
                            value = state.form.title,
                            onValueChange = vm::setTitle,
                            label = stringResource(R.string.doc_title),
                            placeholder = stringResource(R.string.doc_title_hint),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        )
                        VisitTypeField(
                            selectedId = state.form.visitTypeId,
                            options = visitTypes.map { it.id to it.label },
                            onSelect = vm::setVisitType,
                        )
                        TagsField(
                            all = (tags + doc.tags).distinctBy { it.id }.sortedBy { it.name.lowercase() },
                            selected = state.form.tagIds,
                            onToggle = vm::toggleTag,
                            onAdd = vm::addTag,
                        )
                        LinedField(
                            value = state.form.notes,
                            onValueChange = vm::setNotes,
                            label = stringResource(R.string.doc_notes),
                            singleLine = false,
                            minLines = 3,
                        )
                    }

                    state.ocrExcerpt?.let { excerpt ->
                        Spacer(Modifier.height(24.dp))
                        OcrExcerpt(excerpt)
                    }
                }
            }
        }
    }

    if (pickDate) {
        ArchiveDatePicker(
            initial = state.form.date,
            onConfirm = vm::setDate,
            onDismiss = { pickDate = false },
            onClear = { vm.setDate(null) },
        )
    }

    if (viewer) {
        DocumentViewer(preview = preview, onClose = { viewer = false })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = c.paper,
            title = { Text(stringResource(R.string.doc_delete_title), color = c.ink) },
            text = { Text(stringResource(R.string.doc_delete_body), color = c.ink) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete() }) {
                    Text(stringResource(R.string.doc_delete), color = c.ricetta)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel), color = c.ink) }
            },
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = c.paper,
            title = { Text(stringResource(R.string.doc_unsaved_title), color = c.ink) },
            text = { Text(stringResource(R.string.doc_unsaved_body), color = c.ink) },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; leaveAfterSave = true; vm.save() }) {
                    Text(stringResource(R.string.doc_unsaved_save), color = c.timbro)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false; onDone() }) {
                    Text(stringResource(R.string.doc_unsaved_discard), color = c.ricetta)
                }
            },
        )
    }
}

@Composable
private fun autofillMessage(found: DocumentViewModel.Autofill): String {
    if (found.unreadable) return stringResource(R.string.doc_autofill_unreadable)
    val parts = buildList {
        if (found.foundDate) add(stringResource(R.string.doc_autofill_part_date))
        if (found.foundType) add(stringResource(R.string.doc_autofill_part_type))
        if (found.tagCount > 0) add(pluralStringResource(R.plurals.doc_autofill_part_tags, found.tagCount, found.tagCount))
    }
    if (parts.isEmpty()) return stringResource(R.string.doc_autofill_nothing)
    val joined = if (parts.size == 1) parts.single() else parts.dropLast(1).joinToString(", ") + " " + stringResource(R.string.and) + " " + parts.last()
    return stringResource(R.string.doc_autofill_found, joined)
}

@Composable
private fun VisitTypeField(selectedId: Int?, options: List<Pair<Int, String>>, onSelect: (Int?) -> Unit) {
    val c = Archive.colors
    var open by remember { mutableStateOf(false) }
    Box {
        LinedChoice(
            label = stringResource(R.string.doc_visit_type),
            value = options.firstOrNull { it.first == selectedId }?.second,
            placeholder = stringResource(R.string.doc_visit_type_none),
            onClick = { open = true },
            trailing = { Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = c.inkSoft) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.paper) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.doc_visit_type_none), color = c.inkSoft) },
                onClick = { open = false; onSelect(null) },
            )
            options.forEach { (id, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = if (id == selectedId) c.timbro else c.ink) },
                    onClick = { open = false; onSelect(id) },
                )
            }
        }
    }
}

@Composable
private fun TagsField(
    all: List<app.docarchive.android.data.Tag>,
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    onAdd: (String) -> Unit,
) {
    val c = Archive.colors
    var draft by rememberSaveable { mutableStateOf("") }
    fun add() {
        if (draft.isNotBlank()) onAdd(draft)
        draft = ""
    }
    Column {
        Text(stringResource(R.string.doc_tags), style = MaterialTheme.typography.labelMedium, color = c.inkSoft)
        if (all.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                all.forEach { tag -> SelectableTag(tag.name, tag.id in selected, { onToggle(tag.id) }) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            LinedField(
                value = draft,
                onValueChange = { draft = it },
                label = stringResource(R.string.doc_tag_new),
                placeholder = stringResource(R.string.doc_tag_hint),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            SecondaryButton(stringResource(R.string.doc_tag_add), ::add, enabled = draft.isNotBlank(), modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

@Composable
private fun OcrExcerpt(text: String) {
    val c = Archive.colors
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(c.band)) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.doc_ocr_text), style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = c.inkSoft)
        }
        if (open) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = c.ink,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            )
        }
    }
}

/** Hands the original to another app: share it with the doctor, or open it in a viewer. */
private fun Context.handOff(file: File, mimeType: String, share: Boolean, onNoApp: () -> Unit) {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val intent = if (share) {
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            getString(R.string.doc_share_chooser),
        )
    } else {
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onNoApp()
    }
}
