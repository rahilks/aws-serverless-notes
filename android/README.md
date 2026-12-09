# Notes for Android

A native Android client for the [serverless Notes API](../README.md) built in this lab
(API Gateway → Lambda → DynamoDB). Written in Kotlin with Jetpack Compose and Material 3.

<p align="center">
  <img src="docs/screenshots/01_list.png" width="230" alt="Notes list" />
  <img src="docs/screenshots/02_create.png" width="230" alt="Create a note" />
  <img src="docs/screenshots/03_edit.png" width="230" alt="Edit a note" />
</p>
<p align="center">
  <img src="docs/screenshots/04_search.png" width="230" alt="Search" />
  <img src="docs/screenshots/05_deleted_undo.png" width="230" alt="Delete with undo" />
  <img src="docs/screenshots/06_dark.png" width="230" alt="Dark theme" />
</p>

## Features

| | |
|---|---|
| **Full CRUD** | List, create, edit (`PUT`) and delete notes against the live AWS API |
| **Search** | Filters notes as you type, without a network call |
| **Delete with Undo** | The note disappears at once (an *optimistic update*), and a snackbar offers Undo |
| **Pull to refresh** | Swipe down or tap ⟳ to reload |
| **Loading, empty and error states** | A skeleton placeholder while loading, a friendly empty state, and a retry screen when offline |
| **Clear error messages** | Server errors (`{"error": …}`), `429` throttling and network failures each get a readable message |
| **Light and dark themes** | A fixed indigo brand palette, edge-to-edge layout, a splash screen and an adaptive icon |

## How it works

```
 ┌───────────── UI layer ─────────────┐   ┌──────── Data layer ────────┐
 NotesScreen  ◀── StateFlow ──  NotesViewModel ──▶ NotesRepository ──▶ NotesApi (Retrofit)
 (Compose,       NotesUiState    (state + logic)    (errors → messages)    │ HTTPS + JSON
  stateless)  ── user actions ──▶                                          ▼
                                                         API Gateway → Lambda → DynamoDB
```

- **Unidirectional data flow.** The ViewModel holds a single `NotesUiState`. The screen only draws that state and passes user actions back up, so it is easy to preview and test.
- **Repository pattern.** The `NotesRepository` interface hides the network. The tests replace it with an in-memory fake, and the app uses `RemoteNotesRepository`.
- **Retrofit + kotlinx.serialization** describe the REST API in [`NotesApi.kt`](app/src/main/java/com/rahil/notes/data/NotesApi.kt) and turn its JSON into Kotlin objects.
- **Manual dependency injection** through [`NotesApplication`](app/src/main/java/com/rahil/notes/NotesApplication.kt). The app is small enough that it doesn't need Hilt.
- **HTTPS only.** The network security config blocks plain HTTP (cleartext) traffic.

| File | What it does |
|---|---|
| `data/Note.kt` | The data models, matching the Lambda's JSON (`id`, `text`, `createdAt`, `updatedAt`) |
| `data/NotesApi.kt` | The Retrofit interface and HTTP client setup |
| `data/NotesRepository.kt` | Makes the API calls and turns failures into user-friendly messages |
| `ui/notes/NotesViewModel.kt` | Screen state, the editor, optimistic delete with Undo, and search |
| `ui/notes/NotesScreen.kt` | All the Compose UI: list, cards, bottom-sheet editor, empty, error and loading states |
| `ui/theme/Theme.kt` | Colors, typography and shapes |

## Run it

**Requirements:** Android Studio (or the Android SDK), JDK 17, and the Notes API deployed (steps 1–4 of the [lab](../README.md)).

1. Tell the app where your API is. Add your API URL to `android/local.properties`. This file is git-ignored, so your endpoint never gets committed.
   ```properties
   notes.apiBaseUrl=https://abc123.execute-api.us-east-2.amazonaws.com/
   ```
   You can print the URL from the lab folder with `cat ../.api_url`. Keep the trailing `/`.
2. Build and install on a running emulator or a connected phone:
   ```bash
   ./gradlew :app:installDebug
   ```
   Or open the `android/` folder in Android Studio and press ▶.

## Tests

```bash
./gradlew :app:testDebugUnitTest
```
These 19 JVM tests run in seconds with no device:
- **`NotesViewModelTest`**: loading, refresh failure, create, edit, input validation, the 500-character limit, 404 on edit, delete rollback, Undo and search.
- **`RemoteNotesRepositoryTest`**: the real Retrofit code against **MockWebServer**, a fake HTTP server. It checks the HTTP methods and paths, the JSON bodies, `204` handling, server error messages, `429` throttling and dropped connections.

```bash
./gradlew :app:connectedDebugAndroidTest
```
These 6 Compose UI tests run on an emulator or a phone, using the real screen and ViewModel with an in-memory repository. They cover the empty state, create, edit (with the "Edited" badge), delete with Undo, search, and retry after an error.

## Notes

- The API has **no authentication**. Anyone with the URL can read and write notes, which is fine for a lab. A production app would add sign-in, for example with Amazon Cognito and a JWT authorizer on the HTTP API.
- **Undo** re-creates the note with a `POST` request, because the API has no "restore" route, so the restored note gets a new `id`.
- The release build turns on R8 code shrinking, and `proguard-rules.pro` keeps the classes that kotlinx.serialization needs.
