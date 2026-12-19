package app.docarchive.android.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/*
 * Dynamic colour is off on purpose. The archive should look like the archive on every
 * phone in the family, not like whichever wallpaper each of them picked.
 */

private fun scheme(c: ArchiveColors, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    fun raise(step: Float) = lerp(c.paper, c.band, step)
    return base.copy(
        primary = c.timbro,
        onPrimary = c.onTimbro,
        primaryContainer = c.band,
        onPrimaryContainer = c.ink,
        secondary = c.ink,
        onSecondary = c.paper,
        secondaryContainer = c.band,
        onSecondaryContainer = c.ink,
        tertiary = c.timbro,
        onTertiary = c.onTimbro,
        background = c.paper,
        onBackground = c.ink,
        surface = c.paper,
        onSurface = c.ink,
        surfaceVariant = c.band,
        onSurfaceVariant = c.inkSoft,
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = c.paper,
        surfaceContainerLow = raise(0.25f),
        surfaceContainer = raise(0.4f),
        surfaceContainerHigh = raise(0.55f),
        surfaceContainerHighest = c.band,
        inverseSurface = c.ink,
        inverseOnSurface = c.paper,
        inversePrimary = c.band,
        outline = lerp(c.rule, c.inkSoft, 0.45f),
        outlineVariant = c.rule,
        error = c.ricetta,
        onError = c.paper,
        errorContainer = c.ricettaPaper,
        onErrorContainer = c.ricetta,
    )
}

// Paper has nearly square corners. Rounding is kept for things the hand touches.
private val ArchiveShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(5.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    // Material derives the sheets' top-only corners from this, and dialogs use all four.
    extraLarge = RoundedCornerShape(16.dp),
)

@Composable
fun DocArchiveTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkArchive else LightArchive
    CompositionLocalProvider(LocalArchiveColors provides colors) {
        MaterialTheme(
            colorScheme = scheme(colors, dark),
            typography = ArchiveTypography,
            shapes = ArchiveShapes,
            content = content,
        )
    }
}

object Archive {
    val colors: ArchiveColors
        @Composable @ReadOnlyComposable get() = LocalArchiveColors.current
}

/** True when the user turned animations off in system settings. */
@Composable
fun reducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
