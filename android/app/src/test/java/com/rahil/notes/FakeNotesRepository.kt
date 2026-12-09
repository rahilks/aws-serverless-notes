package com.rahil.notes

import com.rahil.notes.data.Note
import com.rahil.notes.data.NotesException
import com.rahil.notes.data.NotesRepository

/** In-memory repository for ViewModel tests. Set [failNext] to make the next call fail. */
class FakeNotesRepository(initial: List<Note> = emptyList()) : NotesRepository {
    val notes = initial.toMutableList()
    var failNext: NotesException? = null
    private var nextId = 1
    private var clock = 1_000L

    private fun maybeFail() { failNext?.let { failNext = null; throw it } }

    override suspend fun list(): List<Note> { maybeFail(); return notes.sortedByDescending { it.lastChangedAt } }

    override suspend fun create(text: String): Note {
        maybeFail()
        return Note("id${nextId++}", text, clock++).also { notes += it }
    }

    override suspend fun update(id: String, text: String): Note {
        maybeFail()
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) throw NotesException("That note no longer exists.", 404)
        return notes[i].copy(text = text, updatedAt = clock++).also { notes[i] = it }
    }

    override suspend fun delete(id: String) { maybeFail(); notes.removeAll { it.id == id } }
}
