package app.docarchive.android.data

import java.io.IOException

/** Every way a call to the DocArchive API can fail, in terms the UI can explain. */
sealed class ApiError(message: String, cause: Throwable? = null) : IOException(message, cause) {
    /** No answer at all: offline, DNS, refused connection, timeout, TLS failure. */
    class Network(cause: Throwable) : ApiError(cause.message ?: "network error", cause)

    /** The address answered, but not as a DocArchive server would. */
    class NotDocArchive(detail: String) : ApiError(detail)

    /** 401 on login: the email/password pair is wrong. */
    class InvalidCredentials : ApiError("invalid credentials")

    /** 401 on any other call: the token expired or was revoked. */
    class SessionExpired : ApiError("session expired")

    /** 429: the login rate limit (10/minute/IP). */
    class RateLimited : ApiError("rate limited")

    /** Any other non-2xx answer, with FastAPI's `detail` when it sent a string one. */
    class Http(val code: Int, val detail: String?) : ApiError("HTTP $code: ${detail ?: ""}")
}
