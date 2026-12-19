package app.docarchive.android.ui

import app.docarchive.android.R
import app.docarchive.android.data.ApiError
import java.net.ConnectException
import java.net.UnknownServiceException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Test

class UiTextTest {
    private fun message(e: Throwable) = (e.toUiText() as UiText.Res).id

    @Test
    fun `a connection that never opens says the server is not answering`() {
        assertEquals(R.string.error_network, message(ApiError.Network(ConnectException("refused"))))
    }

    @Test
    fun `a plain HTTP server behind an https address is a TLS problem, not silence`() {
        assertEquals(R.string.error_tls, message(ApiError.Network(SSLException("Unable to parse TLS packet header"))))
        assertEquals(R.string.error_tls, message(ApiError.Network(SSLHandshakeException("untrusted certificate"))))
    }

    @Test
    fun `a release build refusing http says to use https`() {
        assertEquals(R.string.error_cleartext, message(ApiError.Network(UnknownServiceException("CLEARTEXT not permitted"))))
    }

    @Test
    fun `status codes map to their own explanations`() {
        assertEquals(R.string.error_user_exists, message(ApiError.Http(409, "exists")))
        assertEquals(R.string.error_too_large, message(ApiError.Http(413, null)))
        assertEquals(R.string.error_server, message(ApiError.Http(502, null)))
        assertEquals(R.string.error_unexpected, message(ApiError.Http(418, null)))
    }
}
