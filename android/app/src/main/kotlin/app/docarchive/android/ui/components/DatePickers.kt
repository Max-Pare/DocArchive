package app.docarchive.android.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.docarchive.android.R
import app.docarchive.android.ui.theme.Archive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// Matches the backend's own plausibility window for dates it reads (ocr/suggest.py).
private const val FIRST_YEAR = 1950

/** Material's date picker, in archive colours, speaking [LocalDate]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveDatePicker(
    initial: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onClear: (() -> Unit)? = null,
) {
    val lastYear = LocalDate.now().year + 1
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        yearRange = FIRST_YEAR..lastYear,
        selectableDates = object : SelectableDates {
            override fun isSelectableYear(year: Int) = year in FIRST_YEAR..lastYear
        },
    )
    val c = Archive.colors
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let {
                        onConfirm(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.date_confirm), color = c.timbro) }
        },
        dismissButton = {
            Row {
                if (onClear != null && initial != null) {
                    TextButton(onClick = { onClear(); onDismiss() }) {
                        Text(stringResource(R.string.date_clear), color = c.ricetta)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = c.ink) }
            }
        },
    ) {
        DatePicker(state = state, showModeToggle = true)
    }
}
