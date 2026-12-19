package app.docarchive.android.util

import app.docarchive.android.data.Document
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Dates the way they are written on an Italian referto. */
object ItalianDates {
    private val locale: Locale = Locale.ITALIAN

    /** "mar": what goes under the day number in a small stamp. */
    fun shortMonth(date: LocalDate): String =
        date.month.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').lowercase(locale)

    /** "12 mar 2024" */
    fun short(date: LocalDate): String = "${date.dayOfMonth} ${shortMonth(date)} ${date.year}"

    /** "12 marzo 2024" */
    fun long(date: LocalDate): String =
        "${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, locale)} ${date.year}"
}

/** "248 kB", "2,4 MB": decimal comma, as an Italian reader expects. */
fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0
    if (kb < 1000) return "${kb.coerceAtLeast(1.0).toInt()} kB"
    val mb = kb / 1024.0
    return String.format(Locale.ITALIAN, "%.1f MB", mb)
}

/** A run of documents under one year divider. [year] null is the "no date" section. */
data class YearSection(val year: Int?, val documents: List<Document>)

/**
 * Groups the list into year sections without reordering it. The server already sorts
 * by date, newest first, with undated documents last; grouping runs of equal years
 * keeps that order across appended pages.
 */
fun groupByYear(documents: List<Document>): List<YearSection> {
    val sections = mutableListOf<YearSection>()
    for (doc in documents) {
        val year = doc.docDate?.year
        val last = sections.lastOrNull()
        if (last != null && last.year == year) {
            sections[sections.lastIndex] = last.copy(documents = last.documents + doc)
        } else {
            sections += YearSection(year, listOf(doc))
        }
    }
    return sections
}

/**
 * A small, stable tilt for a document's stamp, in degrees. Real stamps never land
 * square; deriving the angle from the id keeps each one where it fell, scroll after scroll.
 */
fun stampTilt(seed: Int): Float {
    val h = (seed * 2654435761L).toInt() ushr 16
    return ((h % 41) - 20) / 10f // -2.0 .. +2.0
}
