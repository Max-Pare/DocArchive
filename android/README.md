# DocArchive for Android

A native client for the same DocArchive server as the web app, written in Kotlin with
Jetpack Compose. The interface is in Italian, like the web client. It talks to the
backend's existing `/api`, so it needs no server changes.

## What it does

- **Sign in** to your own server. The address is remembered and the session is sealed
  with a key from the Android Keystore. It lasts as long as the server's token (12 h),
  and an expired session sends you back to sign-in with a message saying why.
- **Archivio**: every document, newest first. Documents are grouped under year headers
  with a date stamp each; undated ones are collected under *Senza data*.
  - Full-text search (debounced), visit-type folder tabs, a filter sheet for period
    and tags, and pull to refresh.
  - Documents still being read by OCR update by themselves.
- **Carica**: take a photo of a paper document, or pick PDFs or images (several at
  once).
  - You can also share files *to* DocArchive from any other app.
  - Camera photos are straightened (EXIF) and scaled down before upload, because the
    backend stores what it gets.
  - A single upload opens the new document straight away.
- **Document**: page preview, plus a full-screen viewer with pinch zoom and swipe
  between PDF pages. Editable fields: date, title, visit type, tags and notes.
  - *Compila automaticamente* re-reads the text and proposes a date, visit type and
    tags. It never saves anything by itself.
  - Share or open the original file with another app, or delete the document
    (after a confirmation).
- **Utenti** (admins): list the accounts and create new ones.

## Build

Requirements: JDK 17+ and the Android SDK. Gradle fetches everything else, and
`compileSdk` is 37. The app runs on Android 8.0 (API 26) and up.

```bash
cd android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # if ANDROID_HOME isn't set
./gradlew :app:testDebugUnitTest                      # JVM unit tests (API client against MockWebServer, parsing, formatting)
./gradlew :app:assembleDebug                          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug                           # onto a connected device or emulator
```

The debug build installs as `app.docarchive.android.debug`, so it can sit next to a
release install.

## Trying it against a local server

Start the stack as in the main README, then sign in with an `http://` address:

| Where the app runs | Server address |
| --- | --- |
| Android emulator | `http://10.0.2.2:<port>`, the host machine's localhost |
| Phone on the same Wi-Fi | `http://<computer's LAN IP>:<port>` |

Type the scheme. A bare `archivio.example.it` is treated as `https://`, and a plain-HTTP
server then fails the TLS handshake. The app says so ("connessione sicura") rather than
claiming the server is down.

**Only debug builds may use `http://`.** They also trust user-installed CAs, so a
proxy such as mitmproxy works.

## Release builds

`./gradlew :app:assembleRelease` produces a shrunk (R8) APK of about 2.3 MB. It is
**unsigned**: add a `signingConfig` to `app/build.gradle.kts` with a keystore that
lives outside the repo, or sign the APK with `apksigner`.

Release builds only connect over HTTPS, which is what the Caddy deployment serves, and
refuse user-installed CAs. Every build, debug included:

- excludes all of its files from cloud backup and device-to-device transfer;
- hides its content in the recent-apps screen (Android 13+);
- deletes every downloaded, shared and uploaded file it cached on sign-out, or when
  the session expires;
- takes photos through the phone's camera app, so it never asks for the camera
  permission.

### Checking a minified build against a dev server

R8 can break serialization or type-safe navigation in ways that compile cleanly, and
an HTTPS-only release build can't reach a local `http://` stack. To exercise the
shrunk code anyway, add a temporary build type, use it, then remove it:

```kotlin
// app/build.gradle.kts, inside buildTypes { }: temporary, don't commit
create("qa") {
    initWith(getByName("release"))
    signingConfig = signingConfigs.getByName("debug")
    applicationIdSuffix = ".qa"
    matchingFallbacks += "release"
}
```

```bash
mkdir -p app/src/qa/res/xml
cp app/src/debug/res/xml/network_security_config.xml app/src/qa/res/xml/
./gradlew :app:installQa
```

Then sign in and open the library, a document, the viewer and Utenti. Everything
after sign-in goes through serialization and navigation routes.

## Design

The app looks like an Italian medical archive: green-bar listing paper, a folder tab
for each visit type, and one violet rubber **date stamp** per document. The stamp is the
app's single bold element. It tilts a little differently on every document. When a date
is set, it lands with a short spring, skipped if the system's reduced-motion setting
is on.

- Type: **Atkinson Hyperlegible Next** for text. It was designed by the Braille
  Institute for low-vision readers, and family archives get read by grandparents. Its
  slashed zero (`2Ø mg`) is deliberate, and the font has no plain-zero alternate.
  **Archivo** is used for stamps, year dividers and titles.
  Both fonts are under the SIL Open Font License; the texts are in [`licenses/`](licenses/).
- Light and dark palettes are fixed. Dynamic colour (Material You) is off on purpose,
  so the stamp stays violet on every phone.
- Interface strings are in `app/src/main/res/values/strings.xml`, Italian, sentence
  case, with typographic apostrophes. Material's own accessibility labels (for example
  "Close sheet") follow the phone's language.

## Layout of the code

```
app/src/main/kotlin/app/docarchive/android/
  data/     ApiClient (OkHttp + kotlinx.serialization), SessionManager + SessionStore
            (DataStore, Keystore-sealed token), Repository, uploads, PDF rendering
  ui/       one package per screen (login, library, document, users), shared
            components (DateStamp, Controls, DatePickers), theme
  util/     Italian date formatting, byte sizes, year grouping
```

No DI framework: `AppContainer` builds the handful of singletons, and screens take them
from a `CompositionLocal`.
