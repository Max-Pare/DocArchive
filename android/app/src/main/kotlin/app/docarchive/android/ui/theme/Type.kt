@file:OptIn(ExperimentalTextApi::class)

package app.docarchive.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.docarchive.android.R

/*
 * Two families with separate jobs.
 *
 * Atkinson Hyperlegible Next is for reading: it was drawn for low-vision readers, and
 * the people opening this app include grandparents checking a referto. Every word of
 * running text, every field and every button is set in it.
 *
 * Archivo, pulled to its condensed widths, is for what gets *filed*: the stamped
 * dates, the year dividers, screen titles. Condensed numerals stack tightly in a
 * small stamp, the way a datario's rubber type does.
 */

private fun atkinson(weight: Int) = Font(
    R.font.atkinson_next,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Atkinson = FontFamily(atkinson(400), atkinson(500), atkinson(600), atkinson(700))

/** Archivo at a given weight and width (62 = narrowest, 100 = normal). */
private fun archivo(weight: Int, width: Float) = FontFamily(
    Font(
        R.font.archivo,
        FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    ),
)

private val ArchivoTitle = archivo(700, 74f)
private val ArchivoYear = archivo(800, 66f)
private val ArchivoStampDay = archivo(800, 62f)
private val ArchivoStampSmall = archivo(600, 80f)
private val ArchivoStampLine = archivo(700, 70f)

// Scale: 16sp body, steps of roughly a major third (1.25): 13, 16, 20, 25, 31, 39.
val ArchiveTypography = Typography(
    displaySmall = TextStyle(fontFamily = ArchivoYear, fontSize = 39.sp, lineHeight = 40.sp, letterSpacing = (-0.01).em),
    headlineMedium = TextStyle(fontFamily = ArchivoTitle, fontSize = 31.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = ArchivoTitle, fontSize = 25.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(600), fontSize = 17.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(400), fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(400), fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(500), fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Atkinson, fontWeight = FontWeight(500), fontSize = 12.sp, lineHeight = 16.sp),
)

/** The rubber type inside a date stamp. */
object StampType {
    val day = TextStyle(fontFamily = ArchivoStampDay, fontSize = 27.sp, lineHeight = 27.sp)
    val month = TextStyle(fontFamily = ArchivoStampSmall, fontSize = 13.sp, lineHeight = 14.sp)
    val line = TextStyle(fontFamily = ArchivoStampLine, fontSize = 25.sp, lineHeight = 28.sp)
    val caption = TextStyle(fontFamily = ArchivoStampSmall, fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.02.em)
}
