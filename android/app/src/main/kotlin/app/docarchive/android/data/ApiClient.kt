package app.docarchive.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.buffer
import okio.sink
import okio.source
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Where to send a request, and as whom. */
data class Credentials(val apiBase: HttpUrl, val token: String)

/**
 * The DocArchive REST API (backend/app/routers). Plain OkHttp and kotlinx.serialization:
 * the surface is fourteen endpoints, which does not justify a code generator.
 *
 * [credentials] is read on every call, so logging in or out takes effect immediately.
 * [onSessionExpired] runs when an authenticated call comes back 401, which is how the
 * whole app learns that the 12-hour token has lapsed.
 */
class ApiClient(
    private val http: OkHttpClient,
    private val credentials: () -> Credentials?,
    private val onSessionExpired: (Credentials) -> Unit,
) {
    // Auto-fill re-runs Tesseract synchronously over every page at 200 DPI. A long
    // scan takes minutes on a small VPS, and the default read timeout would abandon
    // a request the server is still faithfully working on.
    private val slowHttp: OkHttpClient by lazy {
        http.newBuilder().readTimeout(5, TimeUnit.MINUTES).build()
    }

    // ---- Unauthenticated ----

    /** Throws [ApiError.NotDocArchive] unless [apiBase] answers like the backend's /health. */
    suspend fun health(apiBase: HttpUrl) {
        val request = Request.Builder().url(apiBase.resolve("health")!!).get().build()
        val body = try {
            send(request, auth = null) { it.body.string() }
        } catch (e: ApiError.Http) {
            throw ApiError.NotDocArchive("health answered ${e.code}")
        }
        val status = try {
            ApiJson.parseToJsonElement(body).jsonObject["status"]?.jsonPrimitive?.content
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (status != "ok") throw ApiError.NotDocArchive("health answered without status ok")
    }

    /** OAuth2 password form: the backend reads the email from `username`. */
    suspend fun login(apiBase: HttpUrl, email: String, password: String): Credentials {
        val form = FormBody.Builder()
            .add("username", email.trim())
            .add("password", password)
            .build()
        val request = Request.Builder().url(apiBase.resolve("auth/login")!!).post(form).build()
        val token = send(request, auth = null) { decode<Token>(it) }
        return Credentials(apiBase, token.accessToken)
    }

    // ---- Auth ----

    suspend fun me(creds: Credentials? = null): User = get("auth/me", creds)
    suspend fun users(): List<User> = get("auth/users")
    suspend fun createUser(user: NewUser): User = post("auth/users", ApiJson.encodeToString(NewUser.serializer(), user))

    // ---- Catalog ----

    suspend fun visitTypes(): List<VisitType> = get("visit_types")
    suspend fun tags(): List<Tag> = get("tags")
    suspend fun createTag(name: String): Tag = post("tags", ApiJson.encodeToString(NewTag.serializer(), NewTag(name)))

    // ---- Documents ----

    suspend fun documents(filters: DocumentFilters, limit: Int, offset: Int): List<Document> {
        val creds = requireCredentials()
        val request = Request.Builder().url(documentsUrl(creds.apiBase, filters, limit, offset)).get().build()
        return send(request, creds) { decode(it) }
    }

    suspend fun document(id: Int): Document = get("documents/$id")

    suspend fun updateDocument(id: Int, patch: DocumentPatch): Document {
        val creds = requireCredentials()
        val body = ApiJson.encodeToString(DocumentPatch.serializer(), patch).toRequestBody(JSON)
        val request = Request.Builder().url(creds.apiBase.resolve("documents/$id")!!).patch(body).build()
        return send(request, creds) { decode(it) }
    }

    suspend fun deleteDocument(id: Int) {
        val creds = requireCredentials()
        val request = Request.Builder().url(creds.apiBase.resolve("documents/$id")!!).delete().build()
        send(request, creds) { }
    }

    suspend fun runOcr(id: Int): OcrSuggestion {
        val creds = requireCredentials()
        val request = Request.Builder()
            .url(creds.apiBase.resolve("documents/$id/ocr")!!)
            .post(ByteArray(0).toRequestBody(null))
            .build()
        return send(request, creds, slowHttp) { decode(it) }
    }

    /** Streams the decrypted original into [dest], atomically: a failed download leaves nothing. */
    suspend fun downloadFile(id: Int, dest: File) {
        val creds = requireCredentials()
        val request = Request.Builder().url(creds.apiBase.resolve("documents/$id/file")!!).get().build()
        send(request, creds) { response ->
            val partial = File(dest.parentFile, dest.name + ".part")
            try {
                partial.sink().buffer().use { sink -> sink.writeAll(response.body.source()) }
                if (!partial.renameTo(dest)) throw IOException("could not move download into place")
            } finally {
                partial.delete()
            }
        }
    }

    suspend fun upload(file: File, fileName: String, mimeType: String, onProgress: (Float) -> Unit): Document {
        val creds = requireCredentials()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, ProgressFileBody(file, mimeType.toMediaType(), onProgress))
            .build()
        val request = Request.Builder().url(creds.apiBase.resolve("documents")!!).post(body).build()
        return send(request, creds) { decode(it) }
    }

    // ---- Plumbing ----

    private fun requireCredentials(): Credentials =
        credentials() ?: throw ApiError.SessionExpired()

    private suspend inline fun <reified T> get(path: String, creds: Credentials? = null): T {
        val c = creds ?: requireCredentials()
        val request = Request.Builder().url(c.apiBase.resolve(path)!!).get().build()
        return send(request, c) { decode(it) }
    }

    private suspend inline fun <reified T> post(path: String, json: String): T {
        val c = requireCredentials()
        val request = Request.Builder().url(c.apiBase.resolve(path)!!).post(json.toRequestBody(JSON)).build()
        return send(request, c) { decode(it) }
    }

    private inline fun <reified T> decode(response: Response): T =
        ApiJson.decodeFromString(response.body.string())

    /**
     * Runs [request] and hands a successful response to [read] off the main thread.
     * [auth] null means an unauthenticated call, where a 401 is a wrong password rather
     * than an expired session.
     */
    private suspend fun <T> send(
        request: Request,
        auth: Credentials?,
        client: OkHttpClient = http,
        read: (Response) -> T,
    ): T {
        val signed = if (auth == null) request else
            request.newBuilder().header("Authorization", "Bearer ${auth.token}").build()

        val response = try {
            client.newCall(signed).await()
        } catch (e: IOException) {
            throw ApiError.Network(e)
        }
        return withContext(Dispatchers.IO) {
            response.use { r ->
                if (!r.isSuccessful) throw errorFor(r, auth)
                try {
                    read(r)
                } catch (e: SerializationException) {
                    throw ApiError.NotDocArchive("unexpected response body: ${e.message}")
                } catch (e: IllegalArgumentException) {
                    throw ApiError.NotDocArchive("unexpected response body: ${e.message}")
                } catch (e: ApiError) {
                    throw e
                } catch (e: IOException) {
                    throw ApiError.Network(e)
                }
            }
        }
    }

    private fun errorFor(response: Response, auth: Credentials?): ApiError = when (response.code) {
        401 -> if (auth == null) {
            ApiError.InvalidCredentials()
        } else {
            onSessionExpired(auth)
            ApiError.SessionExpired()
        }
        429 -> ApiError.RateLimited()
        else -> ApiError.Http(response.code, detailOf(response))
    }

    /** FastAPI puts a human-readable string in `detail`; validation errors put a list there. */
    private fun detailOf(response: Response): String? = try {
        (ApiJson.parseToJsonElement(response.body.string()).jsonObject["detail"] as? JsonPrimitive)?.content
    } catch (_: Exception) {
        null
    }

    companion object {
        private val JSON = "application/json".toMediaType()

        /** `GET /documents` with the Archivio filters as query parameters. */
        fun documentsUrl(apiBase: HttpUrl, filters: DocumentFilters, limit: Int, offset: Int): HttpUrl {
            val url = apiBase.resolve("documents")!!.newBuilder()
            filters.query.trim().takeIf { it.isNotEmpty() }?.let { url.addQueryParameter("q", it) }
            filters.visitTypeId?.let { url.addQueryParameter("visit_type_id", it.toString()) }
            filters.dateFrom?.let { url.addQueryParameter("date_from", it.iso()) }
            filters.dateTo?.let { url.addQueryParameter("date_to", it.iso()) }
            // Repeated, not comma-joined: FastAPI reads list[int] from repeated keys.
            filters.tagIds.sorted().forEach { url.addQueryParameter("tag_ids", it.toString()) }
            url.addQueryParameter("limit", limit.toString())
            url.addQueryParameter("offset", offset.toString())
            return url.build()
        }

        private fun LocalDate.iso(): String = toString()
    }
}

/** A file body that reports how much of itself has been written to the socket. */
private class ProgressFileBody(
    private val file: File,
    private val type: MediaType,
    private val onProgress: (Float) -> Unit,
) : RequestBody() {
    override fun contentType() = type
    override fun contentLength() = file.length()

    override fun writeTo(sink: BufferedSink) {
        val total = contentLength().coerceAtLeast(1)
        var sent = 0L
        file.source().use { source ->
            while (true) {
                val read = source.read(sink.buffer, 64 * 1024)
                if (read == -1L) break
                sink.flush()
                sent += read
                onProgress((sent.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response) { _, value, _ -> value.close() }
        }
    })
}
