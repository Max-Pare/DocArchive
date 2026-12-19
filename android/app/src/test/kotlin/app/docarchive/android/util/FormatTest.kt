package app.docarchive.android.util

import app.docarchive.android.data.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.OffsetDateTime

class FormatTest {
    private val now = OffsetDateTime.parse("2026-12-19T10:00:00Z")

    private fun doc(id: Int, date: LocalDate?) = Document(
        id = id, originalFilename = "$id.pdf", mimeType = "application/pdf", fileSize = 1,
        docDate = date, rawStatus = "ocr_done", createdAt = now, updatedAt = now,
    )

    @Test
    fun `dates read the way a referto writes them`() {
        val d = LocalDate.of(2024, 3, 12)
        assertEquals("mar", ItalianDates.shortMonth(d))
        assertEquals("12 mar 2024", ItalianDates.short(d))
        assertEquals("12 marzo 2024", ItalianDates.long(d))
        assertEquals("1 gen 2025", ItalianDates.short(LocalDate.of(2025, 1, 1)))
    }

    @Test
    fun `sizes use the Italian decimal comma`() {
        assertEquals("1 kB", formatBytes(12))
        assertEquals("242 kB", formatBytes(248_133))
        assertEquals("2,4 MB", formatBytes(2_500_000))
    }

    @Test
    fun `sections follow the server order and keep undated last`() {
        val docs = listOf(
            doc(1, LocalDate.of(2024, 5, 1)),
            doc(2, LocalDate.of(2024, 1, 3)),
            doc(3, LocalDate.of(2022, 9, 9)),
            doc(4, null),
            doc(5, null),
        )
        val sections = groupByYear(docs)
        assertEquals(listOf(2024, 2022, null), sections.map { it.year })
        assertEquals(listOf(1, 2), sections[0].documents.map { it.id })
        assertEquals(listOf(4, 5), sections[2].documents.map { it.id })
    }

    @Test
    fun `stamp tilt is stable and small`() {
        (0..5000).forEach {
            val t = stampTilt(it)
            assertTrue("tilt $t for $it", t in -2f..2f)
            assertEquals(t, stampTilt(it))
        }
        // Not all the same angle, or the stamps would look machine-set.
        assertTrue((1..50).map(::stampTilt).distinct().size > 10)
    }
}
