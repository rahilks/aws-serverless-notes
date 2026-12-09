package com.rahil.notes.data

import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

/** A failure with a message that is safe to show to the user. */
class NotesException(message: String, val httpCode: Int? = null) : Exception(message)

interface NotesRepository {
    suspend fun list(): List<Note>
    suspend fun create(text: String): Note
    suspend fun update(id: String, text: String): Note
    suspend fun delete(id: String)
}

class RemoteNotesRepository(private val api: NotesApi) : NotesRepository {

    override suspend fun list(): List<Note> =
        call { api.list().notes.sortedByDescending { it.lastChangedAt } }

    override suspend fun create(text: String): Note = call { api.create(NoteDraft(text)) }

    override suspend fun update(id: String, text: String): Note = call { api.update(id, NoteDraft(text)) }

    override suspend fun delete(id: String) = call {
        val response = api.delete(id)
        if (!response.isSuccessful) throw HttpException(response)
    }

    /** Turns network/HTTP failures into one exception type with a readable message. */
    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        val serverMessage = e.response()?.errorBody()?.string()?.let { body ->
            runCatching { NotesApi.json.decodeFromString<ApiErrorBody>(body).error }.getOrNull()
        }
        throw NotesException(serverMessage ?: defaultMessageFor(e.code()), e.code())
    } catch (e: IOException) {
        throw NotesException("Can't reach the server. Check your connection and try again.")
    }

    private fun defaultMessageFor(code: Int) = when (code) {
        404 -> "That note no longer exists."
        429 -> "Too many requests. Please wait a moment."
        in 500..599 -> "The server had a problem. Please try again."
        else -> "Request failed ($code)."
    }
}
