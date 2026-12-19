package app.docarchive.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.docarchive.android.R
import app.docarchive.android.ui.theme.Archive
import app.docarchive.android.ui.theme.StampType
import app.docarchive.android.ui.theme.reducedMotion
import app.docarchive.android.util.ItalianDates
import app.docarchive.android.util.stampTilt
import kotlinx.coroutines.launch
import java.time.LocalDate

/*
 * The date stamp is the one loud thing in the app. A datario (the rubber date stamp
 * on every Italian office counter) marks when paper arrived; here it marks when the
 * visit happened, which is the first thing anyone looks for.
 *
 * An undated document gets an empty dashed frame instead: the stamp that has not been
 * pressed yet, which is exactly the job left to do.
 */

private fun DrawScope.stampFrame(color: Color, width: Dp, inset: Dp = 0.dp, radius: Dp = 3.dp, dashed: Boolean = false) {
    val w = width.toPx()
    val i = inset.toPx() + w / 2
    drawRoundRect(
        color = color,
        topLeft = Offset(i, i),
        size = Size(size.width - 2 * i, size.height - 2 * i),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(
            width = w,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null,
        ),
    )
}

/** The stamp at the start of every row in the archive: day over month. The year is the section's. */
@Composable
fun SmallStamp(date: LocalDate?, seed: Int, modifier: Modifier = Modifier) {
    val c = Archive.colors
    val description = date?.let(ItalianDates::long) ?: stringResource(R.string.library_undated)
    Box(
        modifier
            .size(width = 52.dp, height = 56.dp)
            .graphicsLayer { rotationZ = if (date != null) stampTilt(seed) else 0f }
            .drawBehind {
                if (date != null) stampFrame(c.timbro.copy(alpha = 0.92f), 1.6.dp)
                else stampFrame(c.inkSoft.copy(alpha = 0.55f), 1.2.dp, dashed = true)
            }
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (date != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.dayOfMonth.toString(), style = StampType.day, color = c.timbro)
                Text(ItalianDates.shortMonth(date), style = StampType.month, color = c.timbro)
            }
        } else {
            Text("?", style = StampType.day, color = c.inkSoft.copy(alpha = 0.7f))
        }
    }
}

/**
 * The document's date on its own page: a double-ruled stamp that is also the date
 * field. Each time [landing] changes the stamp is pressed down again: the one
 * orchestrated motion in the app, and it only ever answers something the user did
 * (Auto-fill found a date, or a date was picked).
 */
@Composable
fun LargeStamp(
    date: LocalDate?,
    seed: Int,
    landing: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Archive.colors
    val reduced = reducedMotion()
    val scale = remember { Animatable(1f) }
    val twist = remember { Animatable(0f) }
    val ink = remember { Animatable(1f) }

    LaunchedEffect(landing) {
        if (landing == 0 || reduced) return@LaunchedEffect
        scale.snapTo(1.28f)
        twist.snapTo(-7f)
        ink.snapTo(0.15f)
        launch { scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow)) }
        launch { twist.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
        ink.animateTo(1f, tween(durationMillis = 220))
    }

    val caption = stringResource(R.string.doc_date_label)
    val actionLabel = stringResource(if (date == null) R.string.doc_date_add else R.string.doc_date_change)
    val description = date?.let { "$caption: ${ItalianDates.long(it)}" } ?: "$caption: ${stringResource(R.string.library_undated)}"

    Box(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = (if (date != null) stampTilt(seed) * 0.8f else 0f) + twist.value
                alpha = ink.value
            }
            .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick)
            .drawBehind {
                if (date != null) {
                    stampFrame(c.timbro, 2.2.dp, radius = 4.dp)
                    stampFrame(c.timbro.copy(alpha = 0.85f), 0.8.dp, inset = 4.5.dp, radius = 2.dp)
                } else {
                    stampFrame(c.inkSoft.copy(alpha = 0.6f), 1.4.dp, radius = 4.dp, dashed = true)
                }
            }
            .defaultMinSize(minWidth = 208.dp, minHeight = 76.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            // The clickable above already carries role and action; this replaces the
            // children's text with one sentence a screen reader can say.
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.CenterStart,
    ) {
        Column {
            Text(caption, style = StampType.caption, color = if (date != null) c.timbro else c.inkSoft)
            if (date != null) {
                Text(ItalianDates.long(date), style = StampType.line, color = c.timbro)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = c.ink, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(actionLabel, style = StampType.line, color = c.ink)
                }
            }
        }
    }
}

/** The sign-in screen's mark: the archive's own stamp, inked with today's date. */
@Composable
fun BrandStamp(today: LocalDate, modifier: Modifier = Modifier) {
    val c = Archive.colors
    Box(
        modifier
            .graphicsLayer { rotationZ = -3f }
            .drawBehind {
                stampFrame(c.timbro, 2.6.dp, radius = 5.dp)
                stampFrame(c.timbro.copy(alpha = 0.85f), 0.9.dp, inset = 5.dp, radius = 2.dp)
            }
            .padding(horizontal = 26.dp, vertical = 16.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.brand_stamp_caption), style = StampType.caption, color = c.timbro)
            Text(stringResource(R.string.app_name), style = StampType.line.copy(fontSize = StampType.line.fontSize * 1.5f, lineHeight = StampType.line.lineHeight * 1.4f), color = c.timbro)
            Text(ItalianDates.short(today), style = StampType.caption, color = c.timbro)
        }
    }
}
