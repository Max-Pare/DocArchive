package app.docarchive.android.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Turns whatever the user typed into the base URL of the API.
 *
 * The deployment serves the SPA at `/` and the API under `/api` (see the Caddyfile), so
 * people will type the address they open in a browser: `archivio.example.it`,
 * `https://archivio.example.it/`, or occasionally the API itself. All of those must
 * land on `https://archivio.example.it/api/`.
 */
object ServerAddress {

    fun apiBase(input: String): HttpUrl? {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

        // No scheme means HTTPS: that is what a real deployment serves, and guessing
        // plain HTTP would send a password in the clear.
        val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
        val url = withScheme.toHttpUrlOrNull() ?: return null
        if (url.host.isEmpty()) return null

        val segments = url.pathSegments.filter { it.isNotEmpty() }
        val base = url.newBuilder().query(null).fragment(null).encodedPath("/")
        segments.forEach { base.addPathSegment(it) }
        if (segments.lastOrNull() != "api") base.addPathSegment("api")
        // Trailing slash so that resolve("documents") appends instead of replacing.
        base.addPathSegment("")
        return base.build()
    }

    /** What to show the user: host, plus the port only when it is not the default. */
    fun displayName(apiBase: HttpUrl): String {
        val defaultPort = HttpUrl.defaultPort(apiBase.scheme)
        return if (apiBase.port == defaultPort) apiBase.host else "${apiBase.host}:${apiBase.port}"
    }

    /** The form we store and pre-fill: the site address, without the `/api` suffix. */
    fun siteAddress(apiBase: HttpUrl): String =
        apiBase.toString().removeSuffix("/").removeSuffix("/api")
}
