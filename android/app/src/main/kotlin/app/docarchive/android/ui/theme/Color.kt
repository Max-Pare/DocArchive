package app.docarchive.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The palette comes from the paperwork itself: the pale green-bar continuous form that
 * Italian labs printed results on, the blue biro every form is filled in with, the
 * violet ink of a date stamp, and the red of the ricetta rossa.
 */
@Immutable
data class ArchiveColors(
    /** Form paper: the page. */
    val paper: Color,
    /** The green bar of continuous-form paper: alternate rows, fields, inactive tabs. */
    val band: Color,
    /** Ruled lines and hairlines. */
    val rule: Color,
    /** Biro blue: all text. */
    val ink: Color,
    /** Secondary text. */
    val inkSoft: Color,
    /** Date-stamp violet: dates and the one primary action per screen. */
    val timbro: Color,
    val onTimbro: Color,
    /** Ricetta red: deleting, and errors. Nothing else. */
    val ricetta: Color,
    /** The pink of the ricetta form, behind error text. */
    val ricettaPaper: Color,
    /** The rendered page of a document sits on this, so white paper reads as paper. */
    val desk: Color,
)

val LightArchive = ArchiveColors(
    paper = Color(0xFFF5F8F2),
    band = Color(0xFFE3EDE0),
    rule = Color(0xFFC3D1BF),
    ink = Color(0xFF1B2A4E),
    inkSoft = Color(0xFF56607A),
    timbro = Color(0xFF6A2C7F),
    onTimbro = Color(0xFFFFFFFF),
    ricetta = Color(0xFFA93226),
    ricettaPaper = Color(0xFFF7DEDA),
    desk = Color(0xFFD5E0D2),
)

/** Dark is carbon paper: the navy sheet under the form, with the writing showing through light. */
val DarkArchive = ArchiveColors(
    paper = Color(0xFF121A2B),
    band = Color(0xFF1A2439),
    rule = Color(0xFF2E3B57),
    ink = Color(0xFFE4EBE1),
    inkSoft = Color(0xFFA3AEC2),
    timbro = Color(0xFFDBA6E8),
    onTimbro = Color(0xFF2C0F36),
    ricetta = Color(0xFFF08B80),
    ricettaPaper = Color(0xFF3D1E25),
    desk = Color(0xFF0B1120),
)

val LocalArchiveColors = staticCompositionLocalOf { LightArchive }
