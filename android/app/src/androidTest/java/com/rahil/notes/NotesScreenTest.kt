package com.rahil.notes

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rahil.notes.data.Note
import com.rahil.notes.data.NotesException
import com.rahil.notes.data.NotesRepository
import com.rahil.notes.ui.notes.NotesRoute
import com.rahil.notes.ui.notes.NotesViewModel
import com.rahil.notes.ui.notes.Tags
import com.rahil.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests on a real device/emulator: the real screen + real ViewModel,
 * with an in-memory repository instead of the network (fast and deterministic).
 */
@RunWith(AndroidJUnit4::class)
class NotesScreenTest {

    @get:Rule val compose = createComposeRule()

    private class InMemoryRepo(initial: List<Note> = emptyList(), var failLoads: Int = 0) : NotesRepository {
        val notes = initial.toMutableList()
        private var n = 0
        override suspend fun list(): List<Note> {
            if (failLoads > 0) { failLoads--; throw NotesException("Can't reach the server.") }
            return notes.toList()
        }
        override suspend fun create(text: String) =
            Note("t${n++}", text, System.currentTimeMillis() / 1000).also { notes.add(0, it) }
        override suspend fun update(id: String, text: String): Note {
            val i = notes.indexOfFirst { it.id == id }
            return notes[i].copy(text = text, updatedAt = System.currentTimeMillis() / 1000).also { notes[i] = it }
        }
        override suspend fun delete(id: String) { notes.removeAll { it.id == id } }
    }

    private fun launch(repo: NotesRepository) = compose.setContent {
        NotesTheme { NotesRoute(NotesViewModel(repo)) }
    }

    @Test fun emptyState_isShown_whenThereAreNoNotes() {
        launch(InMemoryRepo())
        compose.onNodeWithTag(Tags.EMPTY).assertIsDisplayed()
        compose.onNodeWithText("No notes yet").assertIsDisplayed()
    }

    @Test fun createNote_appearsInList() {
        launch(InMemoryRepo())
        compose.onNodeWithTag(Tags.FAB).performClick()
        compose.onNodeWithTag(Tags.EDITOR_SAVE).assertIsNotEnabled() // empty -> can't save
        compose.onNodeWithTag(Tags.EDITOR_TEXT).performTextInput("Buy oat milk")
        compose.onNodeWithTag(Tags.EDITOR_SAVE).assertIsEnabled().performClick()

        compose.waitUntil(3_000) { compose.onAllNodesWithTag(Tags.NOTE_CARD).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Buy oat milk").assertIsDisplayed()
        compose.onNodeWithText("1 note").assertIsDisplayed()
    }

    @Test fun editNote_updatesTextAndShowsEditedBadge() {
        launch(InMemoryRepo(listOf(Note("a", "Draft", 1_000))))
        compose.onNodeWithText("Draft").performClick()
        compose.onNodeWithText("Edit note").assertIsDisplayed()
        compose.onNodeWithTag(Tags.EDITOR_TEXT).performTextReplacement("Final")
        compose.onNodeWithTag(Tags.EDITOR_SAVE).performClick()

        compose.waitUntil(3_000) { compose.onAllNodesWithText("Final").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Edited").assertIsDisplayed()
    }

    @Test fun deleteNote_removesIt_andUndoBringsItBack() {
        launch(InMemoryRepo(listOf(Note("a", "Temporary", 1_000))))
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onAllNodesWithTag(Tags.NOTE_CARD).assertCountEquals(0)

        compose.waitUntil(3_000) { compose.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntil(3_000) { compose.onAllNodesWithText("Temporary").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun search_filtersNotes() {
        launch(InMemoryRepo(listOf(Note("a", "Groceries", 2_000), Note("b", "Workout plan", 1_000))))
        compose.onNodeWithTag(Tags.SEARCH).performTextInput("groc")
        compose.onAllNodesWithTag(Tags.NOTE_CARD).assertCountEquals(1)
        compose.onNodeWithText("1 of 2 match").assertIsDisplayed()
    }

    @Test fun loadError_showsRetry_thatRecovers() {
        launch(InMemoryRepo(listOf(Note("a", "Back online", 1_000)), failLoads = 1))
        compose.onNodeWithTag(Tags.ERROR).assertIsDisplayed()
        compose.onNodeWithTag(Tags.RETRY).performClick()
        compose.waitUntil(3_000) { compose.onAllNodesWithText("Back online").fetchSemanticsNodes().isNotEmpty() }
    }
}
