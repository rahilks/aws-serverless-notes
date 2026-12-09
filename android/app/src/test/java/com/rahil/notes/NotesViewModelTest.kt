package com.rahil.notes

import com.rahil.notes.data.Note
import com.rahil.notes.data.NotesException
import com.rahil.notes.ui.notes.MAX_NOTE_LENGTH
import com.rahil.notes.ui.notes.NotesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val existing = Note("n1", "First", createdAt = 10)

    @Test fun `loads notes on start`() {
        val vm = NotesViewModel(FakeNotesRepository(listOf(existing)))
        val s = vm.state.value
        assertFalse(s.isLoading)
        assertEquals(listOf(existing), s.notes)
    }

    @Test fun `load failure with no notes shows full-screen error, retry recovers`() {
        val repo = FakeNotesRepository(listOf(existing)).apply { failNext = NotesException("offline") }
        val vm = NotesViewModel(repo)
        assertEquals("offline", vm.state.value.loadError)

        vm.load()
        assertNull(vm.state.value.loadError)
        assertEquals(1, vm.state.value.notes.size)
    }

    @Test fun `refresh failure keeps existing notes and shows a snackbar`() {
        val repo = FakeNotesRepository(listOf(existing))
        val vm = NotesViewModel(repo)
        repo.failNext = NotesException("offline")
        vm.refresh()
        assertEquals(listOf(existing), vm.state.value.notes)
        assertNull(vm.state.value.loadError)
        assertEquals("offline", vm.state.value.message?.text)
    }

    @Test fun `create puts new note on top, trims text, closes editor`() {
        val vm = NotesViewModel(FakeNotesRepository(listOf(existing)))
        vm.startCreate()
        vm.onEditorTextChange("  Buy milk  ")
        vm.save()
        val s = vm.state.value
        assertEquals("Buy milk", s.notes.first().text)
        assertNull(s.editor)
        assertEquals("Note created", s.message?.text)
    }

    @Test fun `cannot save blank text or unchanged edit`() {
        val vm = NotesViewModel(FakeNotesRepository(listOf(existing)))
        vm.startCreate(); vm.onEditorTextChange("   ")
        assertFalse(vm.state.value.editor!!.canSave)

        vm.startEdit(existing)
        assertFalse(vm.state.value.editor!!.canSave)
        vm.onEditorTextChange("First, edited")
        assertTrue(vm.state.value.editor!!.canSave)
    }

    @Test fun `editor text is capped at max length`() {
        val vm = NotesViewModel(FakeNotesRepository())
        vm.startCreate()
        vm.onEditorTextChange("x".repeat(MAX_NOTE_LENGTH + 50))
        assertEquals(MAX_NOTE_LENGTH, vm.state.value.editor!!.text.length)
    }

    @Test fun `update replaces the note and marks it edited`() {
        val vm = NotesViewModel(FakeNotesRepository(listOf(existing)))
        vm.startEdit(existing)
        vm.onEditorTextChange("Renamed")
        vm.save()
        val note = vm.state.value.notes.single()
        assertEquals("Renamed", note.text)
        assertTrue(note.isEdited)
    }

    @Test fun `update of a note deleted elsewhere removes it locally`() {
        val repo = FakeNotesRepository(listOf(existing))
        val vm = NotesViewModel(repo)
        repo.notes.clear() // deleted by someone else
        vm.startEdit(existing); vm.onEditorTextChange("too late"); vm.save()
        assertTrue(vm.state.value.notes.isEmpty())
        assertNull(vm.state.value.editor)
    }

    @Test fun `save failure keeps editor open with error`() {
        val repo = FakeNotesRepository()
        val vm = NotesViewModel(repo)
        vm.startCreate(); vm.onEditorTextChange("hello")
        repo.failNext = NotesException("Too many requests", 429)
        vm.save()
        val editor = vm.state.value.editor!!
        assertEquals("Too many requests", editor.error)
        assertFalse(editor.isSaving)
        assertEquals("hello", editor.text)
    }

    @Test fun `delete removes note and offers undo, which re-creates it`() {
        val repo = FakeNotesRepository(listOf(existing))
        val vm = NotesViewModel(repo)
        vm.delete(existing)
        assertTrue(vm.state.value.notes.isEmpty())
        val undo = vm.state.value.message!!.undoDelete!!
        vm.undoDelete(undo)
        assertEquals("First", vm.state.value.notes.single().text)
        assertEquals(1, repo.notes.size)
    }

    @Test fun `failed delete rolls back`() {
        val repo = FakeNotesRepository(listOf(existing))
        val vm = NotesViewModel(repo)
        repo.failNext = NotesException("offline")
        vm.delete(existing)
        assertEquals(listOf(existing), vm.state.value.notes)
    }

    @Test fun `search filters case-insensitively`() {
        val vm = NotesViewModel(FakeNotesRepository(listOf(existing, Note("n2", "Groceries", 20))))
        vm.onQueryChange("GROC")
        assertEquals(listOf("Groceries"), vm.state.value.visibleNotes.map { it.text })
    }
}
