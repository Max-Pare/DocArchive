package app.docarchive.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadTypesTest {
    @Test
    fun `accepted declared types pass through`() {
        assertEquals("application/pdf", UploadTypes.resolve("application/pdf", "x.pdf"))
        assertEquals("image/webp", UploadTypes.resolve("image/webp", null))
    }

    @Test
    fun `aliases other apps use are normalised`() {
        assertEquals("image/jpeg", UploadTypes.resolve("image/jpg", "scan"))
        assertEquals("image/tiff", UploadTypes.resolve("IMAGE/TIF", null))
        assertEquals("application/pdf", UploadTypes.resolve("application/pdf; charset=binary", null))
    }

    @Test
    fun `octet-stream falls back to the extension`() {
        assertEquals("application/pdf", UploadTypes.resolve("application/octet-stream", "Referto.PDF"))
        assertEquals("image/jpeg", UploadTypes.resolve(null, "foto.jpeg"))
    }

    @Test
    fun `what the backend would refuse is refused here`() {
        assertNull(UploadTypes.resolve("image/heic", "IMG_0001.HEIC"))
        assertNull(UploadTypes.resolve("application/msword", "lettera.doc"))
        assertNull(UploadTypes.resolve(null, null))
        assertNull(UploadTypes.resolve(null, "senza-estensione"))
    }

    @Test
    fun `only formats Android can draw get an inline preview`() {
        assertTrue(UploadTypes.canPreviewImage("image/png"))
        assertFalse(UploadTypes.canPreviewImage("image/tiff"))
        assertEquals("tiff", UploadTypes.extensionFor("image/tiff"))
    }
}
