package com.rahil.notes.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rahil.notes.data.Note
import com.rahil.notes.data.NotesException
import com.rahil.notes.data.NotesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val MAX_NOTE_LENGTH = 500

/** What the editor sheet is doing: creating a new note or editing an existing one. */
data class EditorState(
    val editing: Note? = null,
    val text: String = editing?.text.orEmpty(),
    val isSaving: Boolean = false,
    val error: String? = null,
) {
    val trimmed: String get() = text.trim()
    val canSave: Boolean
        get() = !isSaving && trimmed.isNotEmpty() && text.length <= MAX_NOTE_LENGTH &&
            trimmed != editing?.text
}

/** A one-off message for the snackbar, optionally with an Undo for a deleted note. */
data class UserMessage(val text: String, val undoDelete: Note? = null, val id: Long = System.nanoTime())

data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val loadError: String? = null,
    val editor: EditorState? = null,
    val message: UserMessage? = null,
) {
    val visibleNotes: List<Note>
        get() = if (query.isBlank()) notes else notes.filter { it.text.contains(query.trim(), ignoreCase = true) }
}

class NotesViewModel(private val repository: NotesRepository) : ViewModel() {

    private val _state = MutableStateFlow(NotesUiState())
    val state: StateFlow<NotesUiState> = _state.asStateFlow()

    init {
        load()
    }

    // ---- Loading -----------------------------------------------------------------------------

    fun load() = fetch(isRefresh = false)
    fun refresh() = fetch(isRefresh = true)

    private fun fetch(isRefresh: Boolean) {
        _state.update {
            if (isRefresh) it.copy(isRefreshing = true) else it.copy(isLoading = true, loadError = null)
        }
        viewModelScope.launch {
            try {
                val notes = repository.list()
                _state.update { it.copy(notes = notes, isLoading = false, isRefreshing = false, loadError = null) }
            } catch (e: NotesException) {
                _state.update {
                    // Keep showing old notes if we have them; only show the full-screen error if empty.
                    if (it.notes.isEmpty()) it.copy(isLoading = false, isRefreshing = false, loadError = e.message)
                    else it.copy(isLoading = false, isRefreshing = false, message = UserMessage(e.message.orEmpty()))
                }
            }
        }
    }

    fun onQueryChange(query: String) = _state.update { it.copy(query = query) }

    // ---- Editor (create + update) --------------------------------------------------------------

    fun startCreate() = _state.update { it.copy(editor = EditorState()) }
    fun startEdit(note: Note) = _state.update { it.copy(editor = EditorState(editing = note)) }
    fun dismissEditor() = _state.update { it.copy(editor = null) }

    fun onEditorTextChange(text: String) = _state.update {
        it.copy(editor = it.editor?.copy(text = text.take(MAX_NOTE_LENGTH), error = null))
    }

    fun save() {
        val editor = _state.value.editor ?: return
        if (!editor.canSave) return
        _state.update { it.copy(editor = editor.copy(isSaving = true, error = null)) }

        viewModelScope.launch {
            try {
                val saved = editor.editing?.let { repository.update(it.id, editor.trimmed) }
                    ?: repository.create(editor.trimmed)
                _state.update { s ->
                    val others = s.notes.filterNot { it.id == saved.id }
                    s.copy(
                        notes = listOf(saved) + others, // newest change goes to the top
                        editor = null,
                        message = UserMessage(if (editor.editing == null) "Note created" else "Note updated"),
                    )
                }
            } catch (e: NotesException) {
                if (e.httpCode == 404) {
                    // Someone deleted it elsewhere: drop it locally and close the editor.
                    _state.update { s ->
                        s.copy(
                            notes = s.notes.filterNot { it.id == editor.editing?.id },
                            editor = null,
                            message = UserMessage(e.message.orEmpty()),
                        )
                    }
                } else {
                    _state.update { it.copy(editor = it.editor?.copy(isSaving = false, error = e.message)) }
                }
            }
        }
    }

    // ---- Delete with Undo ----------------------------------------------------------------------

    fun delete(note: Note) {
        val before = _state.value.notes
        // Optimistic: remove right away so the UI feels instant, roll back on failure.
        _state.update { s -> s.copy(notes = s.notes.filterNot { it.id == note.id }, editor = null) }
        viewModelScope.launch {
            try {
                repository.delete(note.id)
                _state.update { it.copy(message = UserMessage("Note deleted", undoDelete = note)) }
            } catch (e: NotesException) {
                _state.update { it.copy(notes = before, message = UserMessage(e.message.orEmpty())) }
            }
        }
    }

    /** The API has no "restore", so Undo re-creates the note with the same text. */
    fun undoDelete(note: Note) {
        viewModelScope.launch {
            try {
                val restored = repository.create(note.text)
                _state.update { s -> s.copy(notes = (s.notes + restored).sortedByDescending { it.lastChangedAt }) }
            } catch (e: NotesException) {
                _state.update { it.copy(message = UserMessage(e.message.orEmpty())) }
            }
        }
    }

    fun messageShown(id: Long) = _state.update { if (it.message?.id == id) it.copy(message = null) else it }

    companion object {
        fun factory(repository: NotesRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { NotesViewModel(repository) }
        }
    }
}
