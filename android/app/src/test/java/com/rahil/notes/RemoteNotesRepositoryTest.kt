package com.rahil.notes

import com.rahil.notes.data.NotesApi
import com.rahil.notes.data.NotesException
import com.rahil.notes.data.RemoteNotesRepository
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Tests the real Retrofit + JSON code against a fake HTTP server that replays
 * responses shaped exactly like the Lambda's.
 */
class RemoteNotesRepositoryTest {
    private val server = MockWebServer()
    private lateinit var repo: RemoteNotesRepository

    @Before fun setUp() {
        server.start()
        val client = OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).build()
        repo = RemoteNotesRepository(NotesApi.create(server.url("/").toString(), client))
    }

    @After fun tearDown() = server.shutdown()

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun `list parses and sorts newest change first`() = runTest {
        server.enqueue(json(200, """
            {"notes":[
              {"id":"a","text":"old","createdAt":100},
              {"id":"b","text":"edited","createdAt":50,"updatedAt":300},
              {"id":"c","text":"new","createdAt":200}
            ],"count":3}"""))
        val notes = repo.list()
        assertEquals(listOf("b", "c", "a"), notes.map { it.id })
        assertEquals("/notes", server.takeRequest().path)
    }

    @Test fun `create posts JSON body`() = runTest {
        server.enqueue(json(201, """{"id":"x1","text":"hi","createdAt":1}"""))
        val note = repo.create("hi")
        assertEquals("x1", note.id)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("""{"text":"hi"}""", req.body.readUtf8())
        assertTrue(req.getHeader("Content-Type")!!.startsWith("application/json"))
    }

    @Test fun `update uses PUT with id in path`() = runTest {
        server.enqueue(json(200, """{"id":"x1","text":"new","createdAt":1,"updatedAt":2}"""))
        val note = repo.update("x1", "new")
        assertTrue(note.isEdited)
        val req = server.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("/notes/x1", req.path)
    }

    @Test fun `delete accepts 204 No Content`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))
        repo.delete("x1")
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test fun `server error message is surfaced with status code`() = runTest {
        server.enqueue(json(404, """{"error": "Note not found"}"""))
        try {
            repo.update("missing", "x"); fail("expected exception")
        } catch (e: NotesException) {
            assertEquals("Note not found", e.message)
            assertEquals(404, e.httpCode)
        }
    }

    @Test fun `API Gateway throttling gets a friendly message`() = runTest {
        server.enqueue(json(429, """{"message":"Too Many Requests"}"""))
        try {
            repo.list(); fail("expected exception")
        } catch (e: NotesException) {
            assertEquals("Too many requests. Please wait a moment.", e.message)
        }
    }

    @Test fun `network failure becomes a connection message`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        try {
            repo.list(); fail("expected exception")
        } catch (e: NotesException) {
            assertTrue(e.message!!.startsWith("Can't reach the server"))
        }
    }
}
