package app.docarchive.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerAddressTest {
    private fun api(input: String) = ServerAddress.apiBase(input)?.toString()

    @Test
    fun `a bare host becomes the HTTPS API base`() {
        assertEquals("https://archivio.esempio.it/api/", api("archivio.esempio.it"))
    }

    @Test
    fun `what people paste from the browser all lands on the same base`() {
        listOf(
            "https://archivio.esempio.it",
            "https://archivio.esempio.it/",
            " https://archivio.esempio.it/api ",
            "https://archivio.esempio.it/api/",
            "https://archivio.esempio.it/?ref=x#top",
        ).forEach { assertEquals(it, "https://archivio.esempio.it/api/", api(it)) }
    }

    @Test
    fun `explicit http and ports are kept`() {
        assertEquals("http://10.0.2.2:18080/api/", api("http://10.0.2.2:18080"))
    }

    @Test
    fun `a deployment under a sub-path keeps it`() {
        assertEquals("https://casa.it/docarchive/api/", api("casa.it/docarchive"))
    }

    @Test
    fun `nonsense is rejected`() {
        assertNull(api(""))
        assertNull(api("   "))
        assertNull(api("archivio esempio"))
        assertNull(api("ftp://archivio.esempio.it"))
    }

    @Test
    fun `display and stored forms drop the API suffix and default ports`() {
        val base = ServerAddress.apiBase("archivio.esempio.it")!!
        assertEquals("archivio.esempio.it", ServerAddress.displayName(base))
        assertEquals("https://archivio.esempio.it", ServerAddress.siteAddress(base))
        assertEquals("10.0.2.2:18080", ServerAddress.displayName(ServerAddress.apiBase("http://10.0.2.2:18080")!!))
    }

    @Test
    fun `resolving a path appends to the base`() {
        val base = ServerAddress.apiBase("archivio.esempio.it")!!
        assertEquals("https://archivio.esempio.it/api/documents/3/file", base.resolve("documents/3/file").toString())
    }
}
