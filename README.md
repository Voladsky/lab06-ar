# StickyAR

An Android AR sticky-note prototype built with Kotlin, Jetpack Compose, SceneView 4.18.0, ARCore, Room, and Fused Location Provider.

## Features implemented

- ARCore camera session and horizontal/vertical plane detection through SceneView.
- Center reticle and tap-to-place surface hit testing.
- Compose sticky-note cards rendered in the AR scene with `ViewNode`.
- Interactive rich-text editor backed by a WebView `contenteditable` document: bold, italic, underline, headings, unordered lists, color, and links.
- Room database persistence for note title, HTML, GPS coordinates, timestamps, and last-session anchor pose diagnostics.
- Nearby-note filtering within 100 metres using device location.
- Device-heading + GPS bearing guidance for notes that are nearby but not currently visible.
- AR-relative direction guidance for anchors that are still live in the current AR session.
- Off-screen target frame/arrow hides when a tracked note is in the approximate camera view; Edit/Delete/Close actions then appear.
- Re-attach workflow: after an app/session restart, choose a nearby note (or one of the saved notes in the bottom panel) and tap a newly detected surface to place it again.
- GPS is optional; notes can still be created and stored without a location fix.

## Requirements

- Android Studio with JDK 17.
- Android Gradle Plugin 8.13.2 and Gradle 8.13. The included wrapper properties pin Gradle 8.13; this source export does not include the generated wrapper JAR/scripts, so use Android Studio with Gradle 8.13 or generate the wrapper once with `gradle wrapper --gradle-version 8.13`.
- Android SDK Platform 36 and Build Tools installed through SDK Manager.
- A physical ARCore-supported Android phone. An emulator is not a suitable test target for plane detection and GPS guidance.
- Google Play Services for AR installed and up to date on the phone.

SceneView 4.18.0 is deliberately pinned because it supports the AGP 8 / compileSdk 36 / Kotlin 2.2 toolchain. Newer SceneView 4.6x/4.7x releases use a newer Android toolchain.

## Open and run

1. Extract the archive.
2. Open the `StickyAR` folder in Android Studio.
3. Install Android SDK Platform 36 if prompted and use JDK 17 for Gradle.
4. In Android Studio, select Gradle 8.13 if it asks for a local Gradle distribution, then allow Gradle sync to finish. If you have Gradle 8.13 on your PATH, you can generate the usual command-line wrapper with `gradle wrapper --gradle-version 8.13`.
5. Connect an ARCore-supported Android phone and run the `app` configuration.
6. Grant Camera permission. Grant precise or approximate Location permission to enable nearby-note discovery and GPS arrows.
7. Move the phone slowly until the surface scanner detects a wall or floor.
8. Tap **Place note**, then tap a detected surface in the camera view. The editor opens; save the note.
9. When a note comes into view, use the Edit/Delete/Close toolbar.

## Important persistence limitation

Room stores note content and geographic coordinates across app restarts. It also stores the last ARCore anchor pose for diagnostics. **A raw ARCore anchor pose is session-local and cannot be treated as a persistent world coordinate after a new ARCore Session starts.** This project therefore does not silently pretend to restore exact wall placement after process death. It finds GPS-nearby notes and offers **Reattach to a surface**; aim at a surface and tap to create a fresh ARCore anchor for the note.

For automatic, precise cross-session restoration, add one of:

- ARCore Cloud Anchors (requires an ARCore Cloud project/API configuration and network access), or
- ARCore Geospatial Anchors (requires geospatial/VPS configuration, fine location, and a suitable VPS-supported area).

A GPS coordinate alone is not accurate enough to identify a specific spot on a wall or indoor surface.

## Notes on the prototype

- The guidance arrow uses the device rotation-vector sensor for geographic notes. Compass accuracy can be affected by magnetic interference and needs calibration outdoors.
- AR anchor visibility is estimated from the anchor pose relative to the camera pose. It is a useful prototype frustum test, not a pixel-perfect occlusion/visibility test. Real-world occlusion is not evaluated.
- `ViewNode` content is intentionally a single-touch UI surface. SceneView forwards taps and one-finger gestures; complex multi-touch editing inside the 3D card is not required because editing happens in the screen dialog.
- Room is local-only. There is no account, cloud sync, or cross-device sharing.
- This archive was source-checked, but it was not run through a full Android Gradle build or on a phone in the generation environment because that environment had no Android SDK/Gradle installation. Resolve dependencies and compile in Android Studio before deploying.
- Android permissions are requested at runtime. GPS is optional; Camera is mandatory for AR mode.

## Project layout

```text
StickyAR/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/stickyar/
│       │   ├── MainActivity.kt
│       │   ├── data/
│       │   │   ├── StickyNoteEntity.kt
│       │   │   ├── StickyNoteDao.kt
│       │   │   └── StickyNotesDatabase.kt
│       │   ├── location/LocationTracking.kt
│       │   └── ui/
│       │       ├── StickyNotesApp.kt
│       │       ├── ARNotesScreen.kt
│       │       ├── RichTextEditorDialog.kt
│       │       └── HtmlText.kt
│       └── res/values/styles.xml
├── gradle/wrapper/gradle-wrapper.properties
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```
