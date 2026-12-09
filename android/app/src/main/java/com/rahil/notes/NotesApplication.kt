package com.rahil.notes

import android.app.Application
import com.rahil.notes.data.NotesApi
import com.rahil.notes.data.NotesRepository
import com.rahil.notes.data.RemoteNotesRepository

/** Tiny manual dependency container: one repository for the whole app. */
class NotesApplication : Application() {
    val repository: NotesRepository by lazy {
        RemoteNotesRepository(NotesApi.create(BuildConfig.API_BASE_URL))
    }
}
