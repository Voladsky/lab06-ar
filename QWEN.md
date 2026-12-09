# QWEN.md — StickyAR

Instructional context for working in this repository.

## Project Overview

StickyAR is an **Android AR sticky-note prototype** written in Kotlin with Jetpack Compose. It uses ARCore (via **SceneView 4.18.0**) to place yellow sticky-note cards on detected horizontal/vertical surfaces. Notes are rich-text (HTML from a WebView `contenteditable` editor), persisted in **Room** with optional GPS coordinates, and rediscovered later through device location + heading guidance.

| | |
|---|---|
| Type | Android application (single module `:app`) |
| Package/namespace | `com.example.stickyar` |
| UI | Jetpack Compose (Material 3, dark theme only), single activity |
| Key libs | SceneView `arsceneview` 4.18.0, ARCore (via SceneView), Room 2.8.5 (KSP), play-services-location 21.3.0 |
| minSdk / targetSdk / compileSdk | 24 / 35 / 36 |
| JDK | 17 (`jvmToolchain(17)`) |
| State management | Plain Compose `remember`/`mutableStateOf` — **no ViewModel, no DI, no navigation library** |

## Key Facts / Constraints

- **SceneView 4.18.0 is deliberately pinned.** It is the 4.x line that supports the AGP 8 / compileSdk 36 / Kotlin 2.2 toolchain. Do not bump to newer SceneView 4.6x/4.7x releases without re-verifying the whole toolchain.
- **The Gradle wrapper JAR/scripts are NOT in this export** (only `gradle/wrapper/gradle-wrapper.properties`, which pins Gradle 8.13). Regenerate with `gradle wrapper --gradle-version 8.13` (requires Gradle 8.13 on PATH) or open in Android Studio and let it sync.
- **A raw ARCore anchor pose is session-local.** Persisted `anchorT*`/`anchorQ*` columns are diagnostics only; cross-session restore is done via GPS-nearby notes + **Reattach to a surface** (tapping a fresh plane creates a new anchor). Cloud/Geospatial Anchors are explicitly out of scope.
- **No test sources exist** (`src/main` only; no `src/test`, no `src/androidTest`), despite `testInstrumentationRunner` being declared. Verification is manual on a physical device; an emulator is not suitable (plane detection + GPS).
- **AR is optional at install time** (`android.hardware.camera.ar` required=false, ARCore meta-data `optional`). Camera permission is required at runtime for AR mode; location permission is optional and only enables nearby-note discovery/guidance.

## Building and Running

Environment-specific (this machine): `local.properties` points `sdk.dir` at `C:\Users\krylo\AppData\Local\Android\Sdk`; the session shell is `cmd.exe`.

Commands (from repo root, after regenerating the wrapper):

```
gradle wrapper --gradle-version 8.13       # one-time: recreate wrapper scripts
gradlew.bat :app:assembleDebug             # build
gradlew.bat :app:installDebug              # install on connected device
```

Run from Android Studio instead: open the `StickyAR` folder, let Gradle sync (8.13), pick the `app` configuration, and deploy to a physical ARCore-supported phone with Google Play Services for AR installed.

Runtime flow (for manual verification):
1. Grant Camera (mandatory); grant Location if nearby-note discovery is wanted.
2. Move the phone until a surface is detected (HUD shows status).
3. **＋ Place note** → tap a detected surface → rich-text editor opens → Save.
4. On a later session, nearby notes appear in the guidance card / bottom panel; use **Reattach to a surface** to re-place on a freshly detected plane.

## Project Structure

```text
StickyAR/
├── build.gradle.kts                     # AGP 8.13.2, Kotlin 2.2.21, compose plugin, KSP (all apply false)
├── settings.gradle.kts                   # google()/mavenCentral() only, foojay toolchain resolver, :app
├── gradle.properties                     # jvmargs -Xmx3g, parallel, caching, AndroidX
└── app/
    ├── build.gradle.kts                  # compileSdk 36, JDK 17, Compose BOM 2025.11.00 + deps
    └── src/main/
        ├── AndroidManifest.xml           # CAMERA + FINE/COARSE_LOCATION, AR optional
        ├── java/com/example/stickyar/
        │   ├── MainActivity.kt          # single activity; dark Material 3 color scheme
        │   ├── data/
        │   │   ├── StickyNoteEntity.kt  # Room entity + withSessionAnchor(anchor) extension
        │   │   ├── StickyNoteDao.kt     # observeAll(): Flow, upsert (REPLACE), deleteById
        │   │   └── StickyNotesDatabase.kt # version 1, singleton via Room.databaseBuilder
        │   ├── location/
        │   │   └── LocationTracking.kt  # FusedLocationProvider callbackFlow + distance/bearing helpers
        │   └── ui/
        │       ├── StickyNotesApp.kt    # root: Room wiring, runtime permissions, GPS flow, device heading
        │       ├── ARNotesScreen.kt     # AR scene, anchors, ViewNode cards, HUD, guidance, reattach
        │       ├── RichTextEditorDialog.kt # WebView contenteditable editor (execCommand formatting)
        │       └── HtmlText.kt          # HtmlCompat Spanned → Compose AnnotatedString
        └── res/values/styles.xml        # Theme.StickyAR (dark bars, no action bar)
```

## Architecture Notes / Data Flow

- **Persistence:** `StickyNoteEntity` (id: UUID string, title, html, nullable lat/lon/altitude, anchor pose diagnostics, timestamps) ↔ `StickyNoteDao` ↔ `StickyNotesDatabase` ("sticky_notes.db"). DAO exposes `observeAll(): Flow<List<StickyNoteEntity>>`; the UI collects it as state. No migrations yet (version 1, `exportSchema = false`).
- **Location:** `LocationTracking.locations()` is a `callbackFlow` emitting a cached fix immediately, then balanced-power fixes (~5 s interval, ≥2.5 s min update, ≥3 m move). Helpers: `distanceMeters()` (via `Location.distanceBetween`) and `bearingFrom()`.
- **AR state lives inside `ARNotesScreen.kt`** (no ViewModel): `activeAnchors: SnapshotStateMap<String, Anchor>` keyed by note id; `latestFrame` + `lastUiFrameTime` throttle per-frame work to ≥250 ms (plane detection, camera pose, visibility test). Taps are handled by `rememberOnGestureListener` → `frame.hitTest` filtered to TRACKING `Plane` instances whose hit pose is inside the plane polygon.
- **In-scene notes:** `AnchorNode { ViewNode(unlit, scale 0.20, rotated -90°) { StickyNoteCard3D } }` — an actual Compose surface rendered inside the AR scene. Cards are a single-touch surface by design; editing happens in the screen dialog.
- **Guidance (priority order):**
  1. Live AR anchor in session → angle from camera pose (`relativeBearingDegrees`).
  2. GPS note within 100 m + location + heading → `bearingFrom` minus rotation-vector heading.
  3. Otherwise the arrow hides.
  `isPoseInCameraView` is a frustum heuristic, NOT a pixel-perfect occlusion/visibility test.
- **Reattach workflow:** pick a note via guidance card or bottom panel → `placementMode` with `pendingReattachId` → tap a detected surface → new anchor replaces the old in `activeAnchors` and the pose diagnostics are upserted via `withSessionAnchor`.
- **Fresh placement:** tap surface → anchor held in `pendingAnchor` → editor dialog opens; on Save the entity is created with GPS (if known) + anchor pose, and the anchor enters `activeAnchors`. Canceling detaches `pendingAnchor`.

## Development Conventions

- **Kotlin:** official code style; Kotlin 2.2.21 with the built-in Compose compiler plugin (`org.jetbrains.kotlin.plugin.compose`), not the old `composeOptions` block.
- **KSP** is used for the Room compiler (`ksp("androidx.room:room-compiler:2.8.5")`).
- **Compose dependencies** come from BOM `androidx.compose:compose-bom:2025.11.00` (no explicit compose artifact versions except activity-compose/lifecycle).
- All UI in Compose, no XML layouts; only `styles.xml` defines the app theme (`Theme.Material.Light.NoActionBar` parent with dark bars — the dark look comes from the Material 3 `darkColorScheme` in `MainActivity`).
- Namespace, applicationId, and package all `com.example.stickyar`; keep new code in the matching package (`data`, `location`, `ui`).
- Comments are sparse and only explain non-obvious things (session-local anchors, the SceneView pin reason, ViewNode single-touch rationale).
- Defensive style: GPS is always optional — nullable lat/lon/altitude, empty location → notes still placeable; permission results re-checked via `ContextCompat` after the launcher callback.
- `runCatching` is used around ARCore calls (hit tests, trackable queries, pose math) rather than try/catch noise; failures degrade gracefully (HUD text changes, `getOrDefault` fallbacks).
- IDs for new notes: `UUID.randomUUID().toString()`.

## Gotchas / Pitfalls Seen in This Codebase

- **Do not naively upgrade SceneView** — the pin to 4.18.0 is toolchain-motivated.
- **Do not treat persisted anchors as world coordinates** — restore must go through the reattach flow.
- **No wrapper in the export** — `gradlew` won't exist until regenerated (README documents this; running `gradlew` directly will fail).
- **Plane detection is not instant** — the HUD drives user expectations ("move slowly"); per-frame work is throttled in `onSessionUpdated`, so keep new per-frame logic inside that throttled block.
- **WebView editor HTML round-trip** — `RichTextEditorDialog` stores raw HTML; `HtmlText.htmlToAnnotatedString` maps only a subset of spans (bold/italic/underline/color/relative size/URL) — arbitrary HTML degrades to plain text on the card.
- **`local.properties` is machine-specific** and must not be committed.
- **Compass accuracy** (rotation-vector heading) is affected by magnetic interference; guidance arrows degrade indoors/without calibration.
