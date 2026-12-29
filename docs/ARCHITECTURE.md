# Architecture

Deckle is a Kotlin Multiplatform app with Compose Multiplatform. Android and the Desktop (JVM) share the screens and nearly all of the logic. The device owns the documents, and Google Drive is only an optional target for sync.

## Modules

| Module | Purpose |
|---|---|
| `androidApp` | Android application: start, crash reports and signing |
| `composeApp` | Shared app: navigation and dependency injection, and the Desktop application with its packages |
| `feature:*` | One module for each part of the interface: `library`, `search`, `scan`, `crop`, `editor`, `export-share`, `conflict`, `settings` |
| `core:model` | Documents, pages, edits and sync states, without any platform code |
| `core:common` | `Result`, errors, dispatchers and logging |
| `core:data` | Repositories, the only way for features to read and change documents |
| `core:database`, `core:datastore` | Room database with full-text search, and preferences |
| `core:image-storage` | Image files of the pages, decoding and encoding |
| `core:imaging`, `core:imaging-opencv` | Page detection, crop, filters and rendering; the second module holds the OpenCV code for both platforms |
| `core:processing` | Limits how many pages are processed at once, by processor cores and memory |
| `core:ocr` | Text recognition: ML Kit on Android, Tesseract on the Desktop |
| `core:export` | Writes and reads PDF files, and exports images |
| `core:drive` | Google sign-in and the Google Drive REST API |
| `core:sync` | Upload, download and conflicts |
| `core:designsystem`, `core:ui` | Theme and basic components, and components that know the models |
| `build-logic` | Gradle convention plugins |

Dependencies point in one direction: the apps use the features, the features use `core`. A feature never depends on another feature; `composeApp` connects them.

## Screens

Every screen has a state, a set of actions and a ViewModel. The screen shows the state and sends actions, and the ViewModel changes the state. Events are used only for things that happen once, such as opening another screen. Koin provides the dependencies.

## From photo to PDF

1. The original image is stored and stays on the device.
2. `core:imaging` looks for the page. It collects possible outlines and scores how clearly the colours change along each side.
3. Corners, rotation, flip and filter are stored as values. The original image is never changed, so every edit can be adjusted later.
4. The finished page is rendered from the original when it is shown, recognised, exported or uploaded.
5. A PDF contains one JPEG for each page.

## Sync

* The user turns sync on for each document. The files are in the hidden app data folder of the user's own Google Drive.
* A document is stored as a PDF and an info file with its name, page order and recognised text. Original photos are not uploaded.
* A new PDF is uploaded first and the info file last, so an interrupted upload never replaces a complete document.
* Every change writes a random revision. A document that was changed on the device and on Drive is a conflict, and the user chooses the version to keep. Clocks are not compared.

## Tests

Shared tests are in `commonTest` and run for both platforms. Tests with real files, databases or OpenCV are named `...IntegrationTest`. `docs/design/tokens.json` holds the colours, sizes and text styles of the design, and a test compares the theme with it.
