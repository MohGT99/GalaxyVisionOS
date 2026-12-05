# Galaxy Vision OS 0.2.0

A visionOS-inspired spatial launcher for Android (Kotlin, Compose, CameraX, MediaPipe, Media3).
Target: Samsung Galaxy M14 5G (ARM64, 4 GB RAM, Android 16). minSdk 26, compile/target SDK 36,
AGP 8.10.1, Gradle 8.11.1, Kotlin 2.0.21, Java 17.

## BUILD STATUS – READ THIS
The code was written in a sandbox with **no Android SDK and no access to Google's Maven/SDK hosts**, so it
has **never been compiled or run**. Nothing below is verified on a device. Expect to fix a few compile errors
on the first build. Hand-tracking quality, gesture thresholds and VR sensor axes in particular need tuning on
the real phone.

## Build the APK
**Android Studio (Ladybug or newer):** open this folder → let Gradle sync (installs SDK 36 if asked) → Build ▸ Build APK(s).
**Command line:** `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
**No PC? GitHub Actions:** push this folder to a GitHub repo; `.github/workflows/build.yml` builds the debug APK;
download it from the run's *Artifacts*.

### Hand model (`hand_landmarker.task`)
`app/build.gradle.kts` downloads it automatically into `app/src/main/assets/` on first build. If your build
machine is offline, download it manually and place it at `app/src/main/assets/hand_landmarker.task`:
https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task
Without it the app still runs; hand tracking shows "Tracker error".

### Release APK
Create `keystore.properties` in the project root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), then
`./gradlew assembleRelease`. Without it the release build is unsigned.

## What is implemented
- Boot animation, glass floating windows (drag, resize, minimize, maximize, close, z-order, positions remembered per session), dock, status bar with tracking/CAM/MIC indicators, floating notifications, Control Center, System monitor.
- App launcher: installed apps via `<queries>` LAUNCHER intent (no QUERY_ALL_PACKAGES), icons, search, categories, favorites (long-press), recents, launches real apps.
- Hand tracking: CameraX `ImageAnalysis` (RGBA, 320×240–640×480, 15/24/30 FPS throttle) → MediaPipe Hand Landmarker (LIVE_STREAM, 2 hands, on-device). Gestures: index-finger cursor, pinch = touch down, pinch-hold-move = drag, release = drop, open palm held 0.7 s = Control Center, fast open-hand swipe = switch window, two-hand pinch spread = resize focused window. Pinch is injected as real touch events, so every control works with hands or touch.
- AR mode: camera preview behind the same windows, adjustable opacity, front/rear. Phone-camera AR, **not** see-through.
- Cinema: Media3 ExoPlayer, local video picker, URL playback, seek/volume, big-screen fullscreen mode.
- VR: side-by-side eyes, rotation-vector (gyro fallback) head tracking, IPD and distance controls, exit button + Back. Uses two muted/synced players (one per eye). **No lens-distortion correction; ordinary apps/games do not become stereoscopic.**
- Assistant: offline commands (open app/window, AR/VR, gesture help, low-memory…), voice via the system speech recognizer, optional OpenAI-compatible or Anthropic endpoint. API key is entered at runtime and stored with EncryptedSharedPreferences; text is sent only with explicit consent.
- Low-memory mode (default ON for <5 GB devices), auto-enable on critical memory trim, camera/model released when backgrounded or unneeded.

## Honest limits
- Windows are **in-app Compose windows**. Real Android apps open as normal full-screen activities. "Floating launch" only works on ROMs with freeform windows enabled.
- Hand gestures drive **this app only**. Controlling other apps would need an AccessibilityService or system privileges, which are not included.
- "Frosted glass" is translucent tint + highlights, not a true backdrop blur.
- Swipe switches between windows (the launcher grid scrolls by touch/pinch-drag).
- Left/right hand label is swapped to compensate for unmirrored frames — verify on device.
- Android cannot report total CPU usage to apps, so the monitor shows memory, battery temperature and tracker stats.
- Hand tracking is off by default; the camera permission is requested only when you enable Hands or AR.

## Layout
`camera/ tracking/ gestures/ spatial/ apps/ ai/ cinema/ vr/ performance/ data/ ui/{home,windows,launcher,settings}`
