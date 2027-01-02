# Deckle: Document Scanner

Deckle turns photos of paper into clean PDFs. It runs on Android and on the Desktop, and it works offline.

* Scan pages with the camera on Android, or import images.
* The page is found automatically, and its corners can be adjusted at any time.
* Rotate, flip, reorder and filter pages.
* Search the recognised text of all documents.
* Export a PDF or images.
* Sync chosen documents with your own Google Drive. This is optional.

Text recognition runs on the device. The current version is 0.1.0, an early version.

## Screenshots

### Android

| Editor | Filters | Black and white | Crop | Magnifier |
|---|---|---|---|---|
| ![A three-page document in the editor](screenshots/android-editor.png) | ![The filters below the page](screenshots/android-filters.png) | ![An invoice in black and white](screenshots/android-black-and-white.png) | ![The page outline with handles at the corners](screenshots/android-crop.png) | ![A magnifier above the corner that is being dragged](screenshots/android-magnifier.png) |

### Desktop

The editor with the pages on the left and the tools on the right:

![The Desktop editor with an invoice](screenshots/desktop-editor.png)

The crop screen with the detected page:

![The Desktop crop screen](screenshots/desktop-crop.png)

## Build

You need JDK 21 and the Android SDK.

```bash
./gradlew :androidApp:assembleDebug     # Android app
./gradlew :composeApp:run               # Desktop app
./gradlew allTests testAndroidHostTest  # Tests
```

Google Drive needs your own OAuth clients from the Google Cloud console:

* Android: a client for the package name and the SHA-1 fingerprint of your signing key.
* Desktop: a client of the type "Desktop app". Put `GOOGLE_DESKTOP_CLIENT_ID` and `GOOGLE_DESKTOP_CLIENT_SECRET` into `local.properties`.

Everything else works without them.

## Architecture

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Licence

Copyright (c) 2026 Kalpesh Pawar.

Deckle is licensed under the [GNU General Public License, version 3](LICENSE). If you share a copy or a changed version, you must:

* keep this licence and publish your source code under it,
* keep the credit to the author and the link to this project, as described in [NOTICE](NOTICE).

[NOTICE](NOTICE) also holds a permission to combine the app with Google ML Kit and Google Play services.
