package com.rahil.notes.data

import kotlinx.serialization.Serializable

/** One note, exactly as the Lambda returns it (timestamps are Unix seconds). */
@Serializable
data class Note(
    val id: String,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long? = null,
) {
    /** The time shown in the UI and used for sorting: last edit, or creation. */
    val lastChangedAt: Long get() = updatedAt ?: createdAt
    val isEdited: Boolean get() = updatedAt != null
}

@Serializable
data class NotesPage(val notes: List<Note>, val count: Int)

@Serializable
data class NoteDraft(val text: String)

@Serializable
data class ApiErrorBody(val error: String)
