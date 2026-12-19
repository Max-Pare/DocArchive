@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.docarchive.android.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.docarchive.android.R
import app.docarchive.android.data.DocumentFilters
import app.docarchive.android.data.ServerAddress
import app.docarchive.android.data.Tag
import app.docarchive.android.data.User
import app.docarchive.android.ui.components.ArchiveDatePicker
import app.docarchive.android.ui.components.LinedChoice
import app.docarchive.android.ui.components.PrimaryButton
import app.docarchive.android.ui.components.SecondaryButton
import app.docarchive.android.ui.components.SelectableTag
import app.docarchive.android.ui.theme.Archive
import app.docarchive.android.util.ItalianDates
import okhttp3.HttpUrl
import java.time.LocalDate

@Composable
private fun ArchiveSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = Archive.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.paper,
        contentColor = c.ink,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) { content() }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        color = Archive.colors.ink,
        modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
    )
}

/** Two ways in: photograph paper, or pick a file that already exists. */
@Composable
fun UploadSheet(onDismiss: () -> Unit, onCamera: () -> Unit, onFiles: () -> Unit) {
    ArchiveSheet(onDismiss) {
        SheetTitle(stringResource(R.string.upload_title))
        SheetOption(Icons.Outlined.PhotoCamera, stringResource(R.string.upload_camera), stringResource(R.string.upload_camera_hint), onCamera)
        SheetOption(Icons.Outlined.Description, stringResource(R.string.upload_file), stringResource(R.string.upload_file_hint), onFiles)
        Text(
            stringResource(R.string.upload_after),
            style = MaterialTheme.typography.bodySmall,
            color = Archive.colors.inkSoft,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun SheetOption(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    val c = Archive.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(c.band, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = c.ink)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = c.inkSoft)
        }
    }
}

/** Period and tags. Changes apply as they are made; the list behind updates live. */
@Composable
fun FilterSheet(
    filters: DocumentFilters,
    tags: List<Tag>,
    onDismiss: () -> Unit,
    onDateFrom: (LocalDate?) -> Unit,
    onDateTo: (LocalDate?) -> Unit,
    onToggleTag: (Int) -> Unit,
    onReset: () -> Unit,
) {
    val c = Archive.colors
    var picking by remember { mutableStateOf<PeriodEnd?>(null) }

    ArchiveSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SheetTitle(stringResource(R.string.filters_title))
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.filters_period), style = MaterialTheme.typography.titleSmall, color = c.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PeriodField(stringResource(R.string.filters_from), filters.dateFrom, { picking = PeriodEnd.From }, { onDateFrom(null) }, Modifier.weight(1f))
                    PeriodField(stringResource(R.string.filters_to), filters.dateTo, { picking = PeriodEnd.To }, { onDateTo(null) }, Modifier.weight(1f))
                }

                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.filters_tags), style = MaterialTheme.typography.titleSmall, color = c.ink)
                if (tags.isEmpty()) {
                    Text(stringResource(R.string.filters_no_tags), style = MaterialTheme.typography.bodyMedium, color = c.inkSoft)
                } else {
                    Text(stringResource(R.string.filters_tags_hint), style = MaterialTheme.typography.bodySmall, color = c.inkSoft)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        tags.forEach { tag -> SelectableTag(tag.name, tag.id in filters.tagIds, { onToggleTag(tag.id) }) }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(stringResource(R.string.filters_reset), onReset, enabled = filters.sheetFilterCount > 0)
                    PrimaryButton(stringResource(R.string.filters_apply), onDismiss, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    picking?.let { end ->
        ArchiveDatePicker(
            initial = if (end == PeriodEnd.From) filters.dateFrom else filters.dateTo,
            onConfirm = { if (end == PeriodEnd.From) onDateFrom(it) else onDateTo(it) },
            onDismiss = { picking = null },
        )
    }
}

private enum class PeriodEnd { From, To }

@Composable
private fun PeriodField(label: String, date: LocalDate?, onPick: () -> Unit, onClear: () -> Unit, modifier: Modifier) {
    val c = Archive.colors
    LinedChoice(
        label = label,
        value = date?.let(ItalianDates::short),
        placeholder = stringResource(R.string.filters_any_date),
        onClick = onPick,
        modifier = modifier,
        trailing = {
            if (date != null) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.library_remove_filter, label), tint = c.inkSoft)
                }
            } else {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = c.inkSoft, modifier = Modifier.padding(end = 4.dp))
            }
        },
    )
}

/** Who is signed in, to which server; the way to the user list; the way out. */
@Composable
fun AccountSheet(
    user: User,
    server: HttpUrl,
    onDismiss: () -> Unit,
    onManageUsers: () -> Unit,
    onSignOut: () -> Unit,
) {
    val c = Archive.colors
    ArchiveSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp)) {
            Text(stringResource(R.string.account_signed_in_as), style = MaterialTheme.typography.labelMedium, color = c.inkSoft)
            Text(user.email, style = MaterialTheme.typography.titleLarge, color = c.ink)
            if (user.isAdmin) Text(stringResource(R.string.users_role_admin), style = MaterialTheme.typography.bodyMedium, color = c.inkSoft)
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.account_server), style = MaterialTheme.typography.labelMedium, color = c.inkSoft)
            Text(ServerAddress.displayName(server), style = MaterialTheme.typography.bodyLarge, color = c.ink)
        }
        Spacer(Modifier.height(8.dp))
        if (user.isAdmin) {
            SheetAction(Icons.Outlined.Group, stringResource(R.string.account_users), onManageUsers)
        }
        SheetAction(Icons.AutoMirrored.Outlined.Logout, stringResource(R.string.account_sign_out), onSignOut)
        Text(
            stringResource(R.string.account_sign_out_hint),
            style = MaterialTheme.typography.bodySmall,
            color = c.inkSoft,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SheetAction(icon: ImageVector, text: String, onClick: () -> Unit) {
    val c = Archive.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.ink)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = c.ink)
    }
}
