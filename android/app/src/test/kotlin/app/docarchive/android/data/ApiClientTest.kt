package app.docarchive.android.data

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class ApiClientTest {
    private val server = MockWebServer()
    private var creds: Credentials? = null
    private val expired = mutableListOf<Credentials>()
    private lateinit var api: ApiClient

    @Before
    fun setUp() {
        server.start()
        creds = Credentials(server.url("/api/"), "tok-123")
        api = ApiClient(OkHttpClient(), { creds }, { expired += it })
    }

    @After
    fun tearDown() = server.close()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    // The exact shape backend/app/schemas/document.py emits.
    private val docJson = """
        {"id":7,"original_filename":"emocromo marzo.pdf","mime_type":"application/pdf","file_size":248133,
         "doc_date":"2024-03-12","visit_type":{"id":1,"key":"blood_test","label":"Esame del sangue"},
         "title":null,"notes":null,"status":"ocr_running","tags":[{"id":3,"name":"papà"}],
         "created_at":"2026-12-19T14:31:02.123456Z","updated_at":"2026-12-19T14:31:05.5+00:00"}
    """.trimIndent()

    @Test
    fun `login posts the OAuth2 form with the email as username`() = runTest {
        server.enqueue(json("""{"access_token":"abc","token_type":"bearer"}"""))
        val result = api.login(server.url("/api/"), "  nonna@famiglia.it ", "segreta1")
        assertEquals("abc", result.token)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/auth/login", req.url.encodedPath)
        assertNull("login must not send a bearer token", req.headers["Authorization"])
        assertEquals("username=nonna%40famiglia.it&password=segreta1", req.body!!.utf8())
    }

    @Test
    fun `401 on login is a wrong password, not an expired session`() = runTest {
        server.enqueue(json("""{"detail":"Incorrect email or password"}""", 401))
        try {
            api.login(server.url("/api/"), "a@b.it", "x")
            fail("expected InvalidCredentials")
        } catch (_: ApiError.InvalidCredentials) {
        }
        assertTrue(expired.isEmpty())
    }

    @Test
    fun `429 on login is the rate limit`() = runTest {
        server.enqueue(json("""{"error":"Rate limit exceeded: 10 per 1 minute"}""", 429))
        try {
            api.login(server.url("/api/"), "a@b.it", "x")
            fail("expected RateLimited")
        } catch (_: ApiError.RateLimited) {
        }
    }

    @Test
    fun `authenticated 401 reports the expired session once`() = runTest {
        server.enqueue(json("""{"detail":"Could not validate credentials"}""", 401))
        try {
            api.tags()
            fail("expected SessionExpired")
        } catch (_: ApiError.SessionExpired) {
        }
        assertEquals(listOf(creds), expired)
        assertEquals("Bearer tok-123", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun `document parses dates, nested visit type, tags and status`() = runTest {
        server.enqueue(json(docJson))
        val doc = api.document(7)
        assertEquals(LocalDate.of(2024, 3, 12), doc.docDate)
        assertEquals("Esame del sangue", doc.visitType?.label)
        assertEquals("papà", doc.tags.single().name)
        assertEquals(DocStatus.OcrRunning, doc.status)
        assertTrue(doc.status.isPending)
        assertEquals("emocromo marzo.pdf", doc.displayName)
        assertEquals("/api/documents/7", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `unknown fields from a newer backend are ignored`() = runTest {
        server.enqueue(json(docJson.replace("\"id\":7,", "\"id\":7,\"page_count\":3,")))
        assertEquals(7, api.document(7).id)
    }

    @Test
    fun `list query repeats tag_ids and formats dates as ISO`() {
        val url = ApiClient.documentsUrl(
            server.url("/api/"),
            DocumentFilters(
                query = "  emocromo ",
                visitTypeId = 1,
                dateFrom = LocalDate.of(2023, 1, 1),
                dateTo = LocalDate.of(2024, 12, 31),
                tagIds = setOf(9, 4),
            ),
            limit = 50,
            offset = 100,
        )
        assertEquals("/api/documents", url.encodedPath)
        assertEquals("emocromo", url.queryParameter("q"))
        assertEquals("1", url.queryParameter("visit_type_id"))
        assertEquals("2023-01-01", url.queryParameter("date_from"))
        assertEquals("2024-12-31", url.queryParameter("date_to"))
        assertEquals(listOf("4", "9"), url.queryParameterValues("tag_ids"))
        assertEquals("100", url.queryParameter("offset"))
    }

    @Test
    fun `empty filters send no filter parameters`() {
        val url = ApiClient.documentsUrl(server.url("/api/"), DocumentFilters(query = "   "), 50, 0)
        assertEquals(setOf("limit", "offset"), url.queryParameterNames)
    }

    @Test
    fun `patch sends cleared fields as explicit nulls`() = runTest {
        server.enqueue(json(docJson))
        api.updateDocument(7, DocumentPatch(docDate = null, visitTypeId = null, title = "Emocromo", notes = null, tagIds = listOf(3)))
        val req = server.takeRequest()
        assertEquals("PATCH", req.method)
        val body = Json.parseToJsonElement(req.body!!.utf8()).jsonObject
        assertEquals(JsonNull, body["doc_date"])
        assertEquals(JsonNull, body["visit_type_id"])
        assertEquals(JsonNull, body["notes"])
        assertEquals("Emocromo", body["title"]!!.jsonPrimitive.content)
        assertEquals("3", body["tag_ids"]!!.jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun `413 keeps the status code for the UI to explain`() = runTest {
        server.enqueue(json("""{"detail":"File exceeds 26214400 bytes"}""", 413))
        val file = kotlin.io.path.createTempFile().toFile().apply { writeBytes(ByteArray(10)) }
        try {
            api.upload(file, "x.pdf", "application/pdf") {}
            fail("expected Http 413")
        } catch (e: ApiError.Http) {
            assertEquals(413, e.code)
            assertEquals("File exceeds 26214400 bytes", e.detail)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `upload sends multipart with the file name and reports progress to 100 percent`() = runTest {
        server.enqueue(json(docJson, 201))
        val file = kotlin.io.path.createTempFile().toFile().apply { writeBytes(ByteArray(200_000) { 7 }) }
        val progress = mutableListOf<Float>()
        try {
            api.upload(file, "referto.pdf", "application/pdf") { progress += it }
        } finally {
            file.delete()
        }
        val req = server.takeRequest()
        assertTrue(req.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        val body = req.body!!.utf8()
        assertTrue(body.contains("""name="file"; filename="referto.pdf""""))
        assertTrue(body.contains("Content-Type: application/pdf"))
        assertEquals(1f, progress.last())
    }

    @Test
    fun `health accepts the backend and rejects anything else`() = runTest {
        server.enqueue(json("""{"status":"ok"}"""))
        api.health(server.url("/api/"))

        server.enqueue(MockResponse.Builder().code(200).body("<html>nginx</html>").build())
        try {
            api.health(server.url("/api/"))
            fail("expected NotDocArchive")
        } catch (_: ApiError.NotDocArchive) {
        }

        server.enqueue(MockResponse.Builder().code(404).body("not found").build())
        try {
            api.health(server.url("/api/"))
            fail("expected NotDocArchive")
        } catch (_: ApiError.NotDocArchive) {
        }
    }

    @Test
    fun `no server at all is a network error`() = runTest {
        val dead = server.url("/api/")
        server.close()
        try {
            api.health(dead)
            fail("expected Network")
        } catch (_: ApiError.Network) {
        }
    }
}
