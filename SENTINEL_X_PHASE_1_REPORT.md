# SENTINEL X — Phase 1 & MVP Delivery Report

**Project:** SENTINEL X (within `SecureMFA Demo` / `MFA-main`)  
**Date:** 2026-11-27  
**Status:** Source Implementation Complete — Local Build/Emulator Execution Blocked by Missing Host Toolchain (JDK & Android SDK/Emulator Not Installed)

---

## 1. Implementation Summary

Phase 1 (Android Vision Foundation) and the P0/P1 MVP deliverables requested in the Urgent MVP Delivery Directive have been implemented inside the existing `MFA-main` Android project without disrupting existing MFA functionality.

Key deliverables completed:
- **Login Integration**: Added a prominent **SENTINEL X** entry card (`Continue with SENTINEL X`) on `MfaLoginScreen` alongside the intact **Traditional MFA** flow (`AuthState.SentinelPending` added to `MfaViewModel` and routed in `MainActivity`).
- **Real Vision Mode (`com.example.sentinel.vision.*`)**:
  - Runtime camera permission handling (`NOT_REQUESTED`, `GRANTED`, `DENIED_CAN_RETRY`, `PERMANENTLY_DENIED` with App Settings launch and `ON_RESUME` re-check).
  - CameraX (`1.5.0`) lifecycle-safe preview + `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, `OUTPUT_IMAGE_FORMAT_RGBA_8888`, guaranteed `ImageProxy.close()` in `finally`, front-camera preference with back-camera fallback and honest `CameraUnavailableException` handling).
  - MediaPipe Tasks Vision (`0.10.21`) `FaceLandmarker` in `RunningMode.LIVE_STREAM` backed by verified model asset `app/src/main/assets/face_landmarker.task`.
  - Face detection, 478-point landmark overlay (`FaceLandmarkOverlay`), blendshape movement signals, approximate eye movement & blink estimation, visual-only lip movement oscillation tracking across frames, and approximate head pose estimation (4×4 transformation matrix with geometric fallback).
- **Presentation / Demo Mode (`com.example.sentinel.demo.*`)**:
  - Strictly isolated from Real Vision Mode (`SentinelDemoViewModel` vs `SentinelVisionViewModel`, auto-stopping camera/playback on mode switch).
  - Deterministic playback for 4 scenarios: **Success**, **Failed Challenge**, **Spoofing Attempt**, and **MFA Recovery Flow**.
  - Animated simulated liveness score gauge, simulated telemetry, chronological security event timeline, Replay/Reset controls, and explicit `[DEMO / SIMULATED]` labeling throughout.
  - Direct recovery action routing back to Traditional MFA.
- **Localization**: Full English (default in `res/values/strings.xml`) and Uzbek (`res/values-uz/strings.xml`) resource localization for all SENTINEL X UI elements (106 referenced `R.string.*` keys verified present and valid XML).
- **Unit Tests**: Added 6 JVM unit test suites under `app/src/test/java/com/example/sentinel/`.

---

## 2. Architecture Changes

Package-based modular separation inside `:app` (`com.example.sentinel`):

```text
com.example.sentinel/
├── ui/
│   └── SentinelHubScreen.kt             # Brand header + isolated Real/Demo mode switcher
├── vision/
│   ├── camera/
│   │   ├── CameraPermissionHandler.kt   # Runtime & permanent denial permission state + Settings launcher
│   │   └── SentinelCameraManager.kt     # CameraX lifecycle, Preview + RGBA ImageAnalysis
│   ├── detection/
│   │   ├── FaceLandmarkerAnalyzer.kt    # MediaPipe FaceLandmarker LIVE_STREAM pipeline
│   │   └── FaceLandmarkMapper.kt        # Pure-Kotlin landmark, blendshape, eye, lip & head pose mapper
│   ├── model/
│   │   └── VisionModels.kt              # VisionAnalysisResult, HeadPoseResult, EyeMovementResult, etc.
│   ├── processing/
│   │   └── VisionFrameProcessor.kt      # Temporal lip movement oscillation detector
│   ├── ui/
│   │   ├── SentinelCameraPreview.kt     # PreviewView wrapper + FaceLandmarkOverlay Canvas
│   │   ├── SentinelVisionScreen.kt      # Real Vision UI, diagnostics, permission & unavailable states
│   │   └── SentinelVisionViewModel.kt   # Real Vision state & lifecycle orchestration
│   └── util/
│       └── VisionErrorHandler.kt        # Typed error classification without logging biometric payloads
└── demo/
    ├── DemoModels.kt                    # Deterministic DemoScenarioType, DemoSimulationState, timeline models
    ├── DemoScriptBuilder.kt             # Pure-Kotlin deterministic scenario scripts & outcomes
    ├── SentinelDemoScreen.kt            # Presentation Mode UI, gauge, timeline, Replay/Reset
    └── SentinelDemoViewModel.kt         # Isolated coroutine playback engine
```

---

## 3. Created Files

### Application Source Files
1. `app/src/main/java/com/example/sentinel/ui/SentinelHubScreen.kt`
2. `app/src/main/java/com/example/sentinel/vision/model/VisionModels.kt`
3. `app/src/main/java/com/example/sentinel/vision/camera/CameraPermissionHandler.kt`
4. `app/src/main/java/com/example/sentinel/vision/camera/SentinelCameraManager.kt`
5. `app/src/main/java/com/example/sentinel/vision/detection/FaceLandmarkMapper.kt`
6. `app/src/main/java/com/example/sentinel/vision/detection/FaceLandmarkerAnalyzer.kt`
7. `app/src/main/java/com/example/sentinel/vision/processing/VisionFrameProcessor.kt`
8. `app/src/main/java/com/example/sentinel/vision/util/VisionErrorHandler.kt`
9. `app/src/main/java/com/example/sentinel/vision/ui/SentinelCameraPreview.kt`
10. `app/src/main/java/com/example/sentinel/vision/ui/SentinelVisionViewModel.kt`
11. `app/src/main/java/com/example/sentinel/vision/ui/SentinelVisionScreen.kt`
12. `app/src/main/java/com/example/sentinel/demo/DemoModels.kt`
13. `app/src/main/java/com/example/sentinel/demo/DemoScriptBuilder.kt`
14. `app/src/main/java/com/example/sentinel/demo/SentinelDemoViewModel.kt`
15. `app/src/main/java/com/example/sentinel/demo/SentinelDemoScreen.kt`

### Assets & Localization
16. `app/src/main/assets/face_landmarker.task` (3,758,596 bytes)
17. `app/src/main/res/values-uz/strings.xml`

### Unit Tests
18. `app/src/test/java/com/example/sentinel/MfaViewModelIntegrationTest.kt`
19. `app/src/test/java/com/example/sentinel/vision/detection/FaceLandmarkMapperTest.kt`
20. `app/src/test/java/com/example/sentinel/vision/processing/VisionFrameProcessorTest.kt`
21. `app/src/test/java/com/example/sentinel/vision/util/VisionErrorHandlerTest.kt`
22. `app/src/test/java/com/example/sentinel/demo/DemoScriptBuilderTest.kt`
23. `app/src/test/java/com/example/sentinel/demo/SentinelDemoViewModelTest.kt`

---

## 4. Modified Files

| File | Summary of Change |
|---|---|
| `gradle/libs.versions.toml` | Added `mediapipeTasksVision = "0.10.21"` and `mediapipe-tasks-vision` library alias |
| `app/build.gradle.kts` | Uncommented CameraX dependencies (`camera-camera2`, `camera-core`, `camera-lifecycle`, `camera-view`), added `implementation(libs.mediapipe.tasks.vision)`, added `androidResources { noCompress += listOf("task", "tflite") }` |
| `app/src/main/AndroidManifest.xml` | Added `CAMERA` permission and optional (`android:required="false"`) camera & front-camera `<uses-feature>` declarations |
| `app/src/main/res/values/strings.xml` | Added English default `sentinel_*` localization strings while preserving `<string name="app_name">SecureMFA Demo</string>` |
| `app/src/main/java/com/example/MfaViewModel.kt` | Added `AuthState.SentinelPending`, `startSentinelFlow()`, and `returnFromSentinelToLogin()` |
| `app/src/main/java/com/example/MainActivity.kt` | Added `is AuthState.SentinelPending` branch routing to `SentinelHubScreen` |
| `app/src/main/java/com/example/MfaLoginScreen.kt` | Added SENTINEL X primary entry card (`sentinel_entry_button`) and Traditional MFA fallback divider above the existing login form |

Existing MFA screens (`MfaBiometricScreen.kt`, `MfaOtpScreen.kt`, `MfaPushScreen.kt`, `MfaDashboardScreen.kt`), theme files, signing configs, and database/network setup were left untouched.

---

## 5. Dependency Changes

- **Uncommented from existing catalog (`1.5.0`)**:
  - `androidx.camera:camera-core:1.5.0`
  - `androidx.camera:camera-camera2:1.5.0`
  - `androidx.camera:camera-lifecycle:1.5.0`
  - `androidx.camera:camera-view:1.5.0`
- **Added**:
  - `com.google.mediapipe:tasks-vision:0.10.21` (verified via Google Maven `dl.google.com/dl/android/maven2`, Apache License 2.0, AAR size 18,021,237 bytes).
- **Left commented out**:
  - `accompanist-permissions` (used standard AndroidX `ActivityResultContracts.RequestPermission` instead to avoid experimental API surface).

---

## 6. Model Asset Source & License

- **Asset Path**: `app/src/main/assets/face_landmarker.task`
- **Download Source**: `https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/latest/face_landmarker.task`
- **Verified Archive Contents** (`3,758,596` bytes):
  - `face_detector.tflite` (229,746 bytes)
  - `face_landmarks_detector.tflite` (2,553,590 bytes)
  - `geometry_pipeline_metadata_landmarks.binarypb` (19,376 bytes)
  - `face_blendshapes.tflite` (955,312 bytes)
- **License**: Apache License, Version 2.0 (Google MediaPipe Solutions).
- **Packaging Protection**: Configured `noCompress += listOf("task", "tflite")` in `app/build.gradle.kts` so AAPT2 does not compress the model bundle.

---

## 7. Camera & Face Landmarker Implementation Details

### CameraX (`SentinelCameraManager.kt`)
- Selects `CameraSelector.DEFAULT_FRONT_CAMERA` when `provider.hasCamera(DEFAULT_FRONT_CAMERA)` returns true; falls back to `DEFAULT_BACK_CAMERA` if front is missing; otherwise invokes `onError(CameraUnavailableException(...))`.
- Binds `Preview` and `ImageAnalysis` using `ResolutionSelector` (`RATIO_4_3_FALLBACK_AUTO_STRATEGY`).
- Uses `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` and `ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888`.
- Dispatches frames on a dedicated single-thread executor and always calls `imageProxy.close()` inside a `finally` block.
- Unbinds cleanly on `ON_STOP`, `DisposableEffect.onDispose`, mode switch, and `ViewModel.onCleared()`.

### MediaPipe Face Landmarker (`FaceLandmarkerAnalyzer.kt` + `FaceLandmarkMapper.kt`)
- Loads `face_landmarker.task` asynchronously on `Dispatchers.IO`.
- Runs in `RunningMode.LIVE_STREAM` with `numFaces = 1`, `outputFaceBlendshapes = true`, `outputFacialTransformationMatrixes = true`.
- Converts `ImageProxy` via `imageProxy.toBitmap()`, rotates upright according to `imageProxy.imageInfo.rotationDegrees`, and supplies strictly monotonic `SystemClock.uptimeMillis()` timestamps to `detectAsync`.
- Maps 478 normalized landmarks, 52 ARKit-compatible blendshapes, approximate horizontal iris gaze + blink status, visual-only lip oscillation across a 5-frame rolling window (`VisionFrameProcessor`), and yaw/pitch/roll head pose from MediaPipe's column-major 4×4 facial transformation matrix (with landmark-geometry fallback).

---

## 8. Verification Results (Exact Observed Status)

### Verified Locally in This Environment
1. **XML Well-Formedness & Localization Parity Check (PowerShell)**:
   - `AndroidManifest.xml`, `res/values/strings.xml`, and `res/values-uz/strings.xml` all parsed as valid XML.
   - All `106` unique `R.string.*` references across all Kotlin files matched entries in both `values/strings.xml` (English default) and `values-uz/strings.xml` (Uzbek).
2. **Model Asset Integrity Check**:
   - Verified ZIP/archive entries (`face_detector.tflite`, `face_landmarks_detector.tflite`, `geometry_pipeline_metadata_landmarks.binarypb`, `face_blendshapes.tflite`) inside `app/src/main/assets/face_landmarker.task`.
3. **Maven Artifact & License Verification**:
   - Verified `com.google.mediapipe:tasks-vision:0.10.21` POM and AAR on `dl.google.com/dl/android/maven2`.

### Blocked / Not Executed Locally (Exact Observed Errors)
4. **Gradle Build (`.\gradlew.bat --version`)**:
   - **Result**: Failed with exit code 1.
   - **Exact Error**: `ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.`
   - **Root Cause**: This Windows workstation does not have a JDK, Android Studio, Android SDK, `adb`, or Android Emulator installed (`JAVA_HOME` empty, `ANDROID_HOME` empty, no SDK directories present on `C:\`, `D:\`, or `E:\`).
5. **JVM Unit Tests (`./gradlew testDebugUnitTest`)**:
   - **Result**: Not executed (blocked by missing JDK and Android SDK on host).
6. **Android Emulator Verification (`./gradlew assembleDebug`, `connectedDebugAndroidTest`, live CameraX/MediaPipe run)**:
   - **Result**: Not executed (blocked by missing JDK, Android SDK, and Android Emulator on host).

---

## 9. Functionality Classification

### REAL IMPLEMENTED FUNCTIONALITY
- Login entry integration (`Continue with SENTINEL X` + `AuthState.SentinelPending` routing) preserving Traditional MFA fallback.
- Runtime Camera permission state machine (request, deny/retry, permanent denial -> App Settings, `ON_RESUME` re-check).
- CameraX `Preview` + `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, `RGBA_8888`, `ImageProxy.close()` in `finally`, lifecycle unbinding).
- MediaPipe `FaceLandmarker` (`RunningMode.LIVE_STREAM`) integration with verified `face_landmarker.task` bundle.
- Real-time landmark coordinate mapping, 478-point mesh overlay, blendshape movement signal display, approximate eye/blink estimation, visual-only temporal lip movement detection, and approximate head pose estimation.
- English (`values/`) and Uzbek (`values-uz/`) localization resources.
- Pure-Kotlin and ViewModel unit tests (`FaceLandmarkMapperTest`, `VisionFrameProcessorTest`, `VisionErrorHandlerTest`, `DemoScriptBuilderTest`, `SentinelDemoViewModelTest`, `MfaViewModelIntegrationTest`).

### SIMULATED FUNCTIONALITY (Explicitly Labeled `DEMO / SIMULATED`)
- **Presentation / Demo Mode** (`SentinelDemoScreen`, `SentinelDemoViewModel`, `DemoScriptBuilder`):
  - Deterministic playback of 4 scripted scenarios (Success, Failed Challenge, Spoofing Attempt, MFA Recovery Flow).
  - Simulated liveness gauge, simulated telemetry scores, and simulated security event timeline.
- Existing MFA flows in `MfaViewModel` / `MfaLoginScreen` / `MfaBiometricScreen` / `MfaOtpScreen` / `MfaPushScreen` (preserved unchanged).

### NOT IMPLEMENTED YET (Deferred to Later Phases / Out of P0-P1 Scope)
- Real-camera active liveness challenge sequencer & automated pass/fail orchestration (Phase 3/5).
- Real-camera anti-spoofing scoring engine (Phase 4).
- Identity enrollment / face recognition against stored user templates (Out of scope for MVP).
- Production authentication backend / cloud APIs (Out of scope for MVP).

---

## 10. Known Limitations & Unresolved Issues

1. **Host Build & Emulator Gap**: No JDK, Android Studio, or Android SDK is installed on this host machine, so Gradle compilation, unit test execution, APK packaging, and live emulator inference have **not** been executed yet.
2. **Gradle Wrapper Jar Note**: Existing `.github/workflows/main.yml` notes `gradle/wrapper/gradle-wrapper.jar` previously required replacement (`wget .../gradle-wrapper.jar`) on CI; verify or run via Android Studio / GitHub Actions workflow.
3. **Debug Keystore Requirement**: `app/build.gradle.kts` references `${rootDir}/debug.keystore` for debug builds. Before building locally, generate `debug.keystore` (see Section 12).
4. **Approximate Measurements**: Eye horizontal gaze ratio and monocular head pose angles are approximate heuristics and should not be represented as calibrated eye-tracking or 3D depth sensing.
5. **Pre-existing Template Test**: Unmodified `app/src/test/java/com/example/ExampleRobolectricTest.kt` asserts `"My Application"` against `R.string.app_name` (which was `"SecureMFA Demo"` in the original repo); left untouched per project preservation rules.
6. **Vision != Authentication**: Detecting a face, landmarks, or blendshapes does NOT verify user identity or establish emotional state.

---

## 11. Privacy and Security Assessment

- **Zero External Biometric Transmission**: Camera frames, bitmaps, landmarks, and blendshapes stay strictly in memory on-device; nothing is sent to Gemini, Firebase, or any remote endpoint.
- **Zero Persistent Biometric Storage**: No frames, bitmaps, or landmark vectors are written to files, Room, or SharedPreferences.
- **Safe Logging**: `VisionErrorHandler` logs exception class names only—never raw frames or landmark data.
- **Strict Mode Isolation**: Real camera inference (`SentinelVisionViewModel`) and scripted simulation (`SentinelDemoViewModel`) share zero mutable state.
- **Accessible Fallback**: Users who deny camera permission, run on camera-less devices, or fail challenges can always fall back to Traditional MFA.

---

## 12. Reproduction & Testing Instructions

### Option A: Android Studio + Emulator / Physical Device
1. Open `MFA-main` in **Android Studio** (with JDK 17+ and Android SDK 36 installed).
2. Generate `debug.keystore` in `MFA-main/` if missing:
   ```bash
   keytool -genkey -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
   ```
3. Run unit tests and debug APK build:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
4. Configure an AVD (API 33–36, 2048+ MB RAM) with **Front Camera = VirtualScene** (or **Emulated**) in AVD settings, or connect a physical Android device with USB debugging enabled.
5. Launch the app:
   - Tap **`Continue with SENTINEL X`** to open the SENTINEL X Hub.
   - In **`REAL VISION`**, grant Camera permission and tap **`Start Analysis`** to observe live CameraX preview + MediaPipe 478-point landmark overlay + diagnostics.
   - Switch to **`PRESENTATION DEMO`** to run all 4 deterministic `[DEMO / SIMULATED]` scenarios and test MFA recovery back to Traditional MFA.
   - Verify Traditional MFA (`demo@mfa.uz` / `password123` / `1234`, OTP `554433`) remains functional.

### Option B: GitHub Actions CI
Run the existing `.github/workflows/main.yml` workflow (`workflow_dispatch`) to produce `SecureMFA-Demo-APK` on `ubuntu-latest` with Java 17.
