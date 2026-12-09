package com.rahil.notes.ui.notes

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rahil.notes.data.Note
import com.rahil.notes.ui.theme.NotesTheme

/** Test tags, shared with the UI tests so they find elements by role, not by text or position. */
object Tags {
    const val FAB = "fab_new_note"
    const val SEARCH = "search"
    const val NOTE_CARD = "note_card"
    const val EDITOR_TEXT = "editor_text"
    const val EDITOR_SAVE = "editor_save"
    const val EMPTY = "empty_state"
    const val ERROR = "error_state"
    const val RETRY = "retry"
    const val LOADING = "loading"
}

/** Connects the ViewModel to the stateless screen below. */
@Composable
fun NotesRoute(viewModel: NotesViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NotesScreen(
        state = state,
        actions = NotesActions(
            onRetry = viewModel::load,
            onRefresh = viewModel::refresh,
            onQueryChange = viewModel::onQueryChange,
            onNewNote = viewModel::startCreate,
            onEdit = viewModel::startEdit,
            onDelete = viewModel::delete,
            onUndoDelete = viewModel::undoDelete,
            onEditorTextChange = viewModel::onEditorTextChange,
            onSave = viewModel::save,
            onDismissEditor = viewModel::dismissEditor,
            onMessageShown = viewModel::messageShown,
        ),
    )
}

data class NotesActions(
    val onRetry: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onNewNote: () -> Unit = {},
    val onEdit: (Note) -> Unit = {},
    val onDelete: (Note) -> Unit = {},
    val onUndoDelete: (Note) -> Unit = {},
    val onEditorTextChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDismissEditor: () -> Unit = {},
    val onMessageShown: (Long) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(state: NotesUiState, actions: NotesActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    state.message?.let { message ->
        LaunchedEffect(message.id) {
            val result = snackbarHostState.showSnackbar(
                message = message.text,
                actionLabel = if (message.undoDelete != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undoDelete?.let(actions.onUndoDelete)
            actions.onMessageShown(message.id)
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LargeTopAppBar(
                title = { Text("Notes") },
                actions = {
                    IconButton(onClick = actions.onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = {
            if (state.loadError == null) {
                ExtendedFloatingActionButton(
                    onClick = actions.onNewNote,
                    expanded = fabExpanded,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("New note") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag(Tags.FAB),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            when {
                state.isLoading && state.notes.isEmpty() -> LoadingSkeleton()
                state.loadError != null -> MessageState(
                    icon = Icons.Outlined.CloudOff,
                    title = "Couldn't load notes",
                    body = state.loadError,
                    tag = Tags.ERROR,
                    action = {
                        FilledTonalButton(onClick = actions.onRetry, modifier = Modifier.testTag(Tags.RETRY)) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Try again")
                        }
                    },
                )
                else -> NotesList(state, actions, listState)
            }
        }
    }

    state.editor?.let { editor -> NoteEditorSheet(editor, actions) }
}

@Composable
private fun NotesList(state: NotesUiState, actions: NotesActions, listState: androidx.compose.foundation.lazy.LazyListState) {
    val visible = state.visibleNotes
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.notes.isNotEmpty()) {
            item(key = "search") { SearchField(state.query, actions.onQueryChange) }
            item(key = "count") {
                Text(
                    text = if (state.query.isBlank()) "${state.notes.size} ${if (state.notes.size == 1) "note" else "notes"}"
                    else "${visible.size} of ${state.notes.size} match",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
        }
        when {
            state.notes.isEmpty() -> item(key = "empty") {
                MessageState(
                    icon = Icons.AutoMirrored.Outlined.StickyNote2,
                    title = "No notes yet",
                    body = "Tap New note to write your first one. It's saved to DynamoDB through your AWS API.",
                    tag = Tags.EMPTY,
                    modifier = Modifier.padding(top = 72.dp),
                )
            }
            visible.isEmpty() -> item(key = "nomatch") {
                MessageState(
                    icon = Icons.Outlined.SearchOff,
                    title = "No matches",
                    body = "No notes contain \"${state.query.trim()}\".",
                    modifier = Modifier.padding(top = 48.dp),
                )
            }
            else -> items(visible, key = { it.id }) { note ->
                NoteCard(note, onEdit = { actions.onEdit(note) }, onDelete = { actions.onDelete(note) },
                    modifier = Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search notes") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().testTag(Tags.SEARCH),
    )
}

/** Soft accent colors; each note gets a stable one from its id. */
private val accents = listOf(
    Color(0xFF3D5AFE), Color(0xFF00897B), Color(0xFFF4511E), Color(0xFF8E24AA), Color(0xFFFFB300),
)

@Composable
fun NoteCard(note: Note, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    val accent = accents[Math.floorMod(note.id.hashCode(), accents.size)]

    Card(
        onClick = onEdit,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag(Tags.NOTE_CARD),
    ) {
        Row(Modifier.heightIn(min = 88.dp)) {
            Box(Modifier.width(5.dp).fillMaxHeight().heightIn(min = 88.dp).background(accent))
            Column(Modifier.weight(1f).padding(start = 16.dp, top = 14.dp, bottom = 6.dp)) {
                Text(
                    text = note.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Schedule, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = relativeTime(note.lastChangedAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (note.isEdited) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                "Edited",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Box(Modifier.padding(top = 4.dp, end = 4.dp)) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(editor: EditorState, actions: NotesActions) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = actions.onDismissEditor,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (editor.editing == null) "New note" else "Edit note",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (editor.editing != null) {
                    IconButton(onClick = { actions.onDelete(editor.editing) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = editor.text,
                onValueChange = actions.onEditorTextChange,
                placeholder = { Text("What's on your mind?") },
                minLines = 5,
                maxLines = 10,
                enabled = !editor.isSaving,
                isError = editor.error != null,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                supportingText = {
                    Row(Modifier.fillMaxWidth()) {
                        Text(editor.error.orEmpty(), modifier = Modifier.weight(1f))
                        Text("${editor.text.length} / $MAX_NOTE_LENGTH")
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag(Tags.EDITOR_TEXT),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = actions.onDismissEditor) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = actions.onSave,
                    enabled = editor.canSave,
                    modifier = Modifier.testTag(Tags.EDITOR_SAVE),
                ) {
                    if (editor.isSaving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp, modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (editor.editing == null) "Save note" else "Save changes")
                }
            }
        }
    }
}

@Composable
private fun MessageState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().padding(32.dp).let { if (tag != null) it.testTag(tag) else it },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

@Composable
private fun LoadingSkeleton() {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.45f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha",
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).alpha(alpha).testTag(Tags.LOADING),
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        repeat(4) {
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(16.dp),
            ) {
                Bar(0.9f); Spacer(Modifier.height(8.dp)); Bar(0.65f); Spacer(Modifier.height(14.dp)); Bar(0.3f)
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float) = Box(
    Modifier.fillMaxWidth(fraction).height(12.dp).clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
)

private fun relativeTime(epochSeconds: Long): String {
    val millis = epochSeconds * 1000
    val now = System.currentTimeMillis()
    return if (now - millis < DateUtils.MINUTE_IN_MILLIS) "Just now"
    else DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.MINUTE_IN_MILLIS).toString()
}

// ---- Previews (Android Studio design view) -----------------------------------------------------

private val previewNotes = listOf(
    Note("a1", "Ship the Android client for the Notes API", 1_796_770_000, 1_796_776_000),
    Note("b2", "DynamoDB returns numbers as Decimal — remember to convert them before json.dumps", 1_796_700_000),
)

@Preview(showBackground = true)
@Composable
private fun NotesScreenPreview() = NotesTheme {
    NotesScreen(NotesUiState(notes = previewNotes, isLoading = false), NotesActions())
}

@Preview(showBackground = true)
@Composable
private fun NotesErrorPreview() = NotesTheme {
    NotesScreen(NotesUiState(isLoading = false, loadError = "Can't reach the server."), NotesActions())
}
