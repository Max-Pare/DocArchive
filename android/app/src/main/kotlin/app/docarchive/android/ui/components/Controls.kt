package app.docarchive.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.docarchive.android.ui.theme.Archive

/*
 * Visit types are the dividers in a filing drawer: tabs standing on one ruled line,
 * the open one joined to it. They are real filters, so the metaphor carries
 * information; it is not decoration.
 */
@Composable
fun FolderTabs(
    tabs: List<Pair<Int?, String>>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Archive.colors
    val listState = rememberLazyListState()
    val selectedIndex = tabs.indexOfFirst { it.first == selected }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex > 0) listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    Column(modifier) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            itemsIndexed(tabs, key = { _, t -> t.first ?: -1 }) { _, (id, label) ->
                val on = id == selected
                Box(
                    Modifier
                        .padding(top = if (on) 0.dp else 5.dp)
                        .background(if (on) c.ink else c.band, RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(id) })
                        .heightIn(min = if (on) 44.dp else 39.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.paper else c.ink, maxLines = 1)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.ink))
    }
}

/** A tag as it appears on a row: read-only, quiet. */
@Composable
fun TagLabel(name: String, modifier: Modifier = Modifier) {
    val c = Archive.colors
    Text(
        name,
        style = MaterialTheme.typography.labelSmall,
        color = c.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .border(1.dp, c.rule, RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** A tag that can be switched on and off: filters, and a document's own tags. */
@Composable
fun SelectableTag(name: String, selected: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val c = Archive.colors
    Row(
        modifier
            .minimumInteractiveComponentSize()
            .background(if (selected) c.ink else c.band, RoundedCornerShape(5.dp))
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = c.paper, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(name, style = MaterialTheme.typography.labelLarge, color = if (selected) c.paper else c.ink)
    }
}

/**
 * A form field drawn as a form field: a tinted box with a line to write on. The line
 * turns stamp-violet while you write, and ricetta-red if the value is wrong.
 */
@Composable
fun LinedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false,
    supporting: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Archive.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val lineColor = when {
        isError -> c.ricetta
        focused -> c.timbro
        else -> c.ink.copy(alpha = 0.55f)
    }
    val lineWidth = if (focused || isError) 2.dp else 1.dp

    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (isError) c.ricetta else c.inkSoft)
        Spacer(Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
            cursorBrush = SolidColor(c.timbro),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.band, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        .drawBehind {
                            val w = lineWidth.toPx()
                            drawLine(lineColor, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
                        }
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(
                            start = 12.dp,
                            end = if (trailing != null) 4.dp else 12.dp,
                            // A trailing icon button brings its own 48dp; padding on top
                            // of that would make this field taller than its neighbours.
                            top = if (trailing != null) 2.dp else 13.dp,
                            bottom = if (trailing != null) 2.dp else 13.dp,
                        ),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.inkSoft.copy(alpha = 0.75f))
                        }
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
        if (supporting != null) {
            Spacer(Modifier.height(4.dp))
            Text(supporting, style = MaterialTheme.typography.bodySmall, color = if (isError) c.ricetta else c.inkSoft)
        }
    }
}

/** Looks like [LinedField] but opens a picker: a date, a visit type. */
@Composable
fun LinedChoice(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Archive.colors
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.inkSoft)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .background(c.band, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
                .drawBehind {
                    val w = 1.dp.toPx()
                    drawLine(c.ink.copy(alpha = 0.55f), Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
                }
                .defaultMinSize(minHeight = 52.dp)
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value ?: placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = if (value != null) c.ink else c.inkSoft.copy(alpha = 0.75f),
                modifier = Modifier.weight(1f).padding(vertical = 13.dp),
            )
            trailing?.invoke()
        }
    }
}

/** The one main action of a screen, in stamp ink. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    leading: @Composable (RowScope.() -> Unit)? = null,
) {
    val c = Archive.colors
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.timbro,
            contentColor = c.onTimbro,
            disabledContainerColor = c.timbro.copy(alpha = if (busy) 0.75f else 0.35f),
            disabledContentColor = c.onTimbro.copy(alpha = if (busy) 1f else 0.8f),
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
        modifier = modifier.heightIn(min = 52.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = c.onTimbro, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        } else if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** A secondary action: outlined in ink. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    leading: @Composable (RowScope.() -> Unit)? = null,
) {
    val c = Archive.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.ink, disabledContentColor = c.ink.copy(alpha = 0.6f)),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, c.ink.copy(alpha = if (enabled) 0.85f else 0.3f)),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = c.ink, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        } else if (leading != null) {
            leading()
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** The divider between years in the archive: the year in heavy condensed type, on a rule. */
@Composable
fun YearHeader(title: String, count: String, condensed: Boolean, modifier: Modifier = Modifier) {
    val c = Archive.colors
    Column(modifier.fillMaxWidth().background(c.paper)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                title,
                style = if (condensed) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,
                color = c.ink,
                modifier = Modifier.alignByBaseline(),
            )
            Spacer(Modifier.weight(1f))
            Text(count, style = MaterialTheme.typography.labelMedium, color = c.inkSoft, modifier = Modifier.alignByBaseline())
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(2.dp).background(c.ink))
    }
}

/** A note in the flow of a form: what Auto-fill found, a warning. Never decoration. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, error: Boolean = false) {
    val c = Archive.colors
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) c.ricetta else c.ink,
        modifier = modifier
            .fillMaxWidth()
            .background(if (error) c.ricettaPaper else c.band, RoundedCornerShape(5.dp))
            .drawBehind {
                // A margin rule down the left edge, like a note pinned to the form.
                drawLine(if (error) c.ricetta else c.timbro, Offset(1.5.dp.toPx(), 0f), Offset(1.5.dp.toPx(), size.height), 3.dp.toPx())
            }
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
    )
}

/** The signed-in person, as the initial of their email in a ring. Opens the account sheet. */
@Composable
fun AccountBadge(email: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Archive.colors
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .border(1.5.dp, c.ink, CircleShape)
            .background(c.band, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            email.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
            color = c.ink,
        )
    }
}
