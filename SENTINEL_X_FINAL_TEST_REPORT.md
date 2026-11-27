# SENTINEL X — Final Test & Verification Report

**Project:** SecureMFA-Demo (`MFA-main`) with Integrated **SENTINEL X**  
**Date:** 2026-11-27  

---

## 1. Environment Inspection

Checks run on the local Windows workstation:
- `java -version`: **Not installed** (`'java' is not recognized`).
- `$env:JAVA_HOME`, `$env:ANDROID_HOME`, `$env:ANDROID_SDK_ROOT`: **Unset / Empty**.
- `adb` / `emulator` / Android Studio / SDK directories across `C:\`, `D:\`, `E:\`: **Not installed**.
- `.\gradlew.bat --version`: Failed with exit code 1 (`ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.`).
- `gh auth status`: Not logged in (`You are not logged into any GitHub hosts`).
- `git ls-remote https://github.com/d-ergashev/MFA.git`: Reachable (`1f359182ad94f482b3e6980405e04f3cfd553fd2 refs/heads/main`).

---

## 2. Executed Checks (Actual Observed Results)

| Check | Command / Method | Result | Observed Details |
|---|---|---|---|
| Upstream repository inspection | `git clone --depth 5 https://github.com/d-ergashev/MFA.git` (to scratch) | **PASS** | Confirmed upstream `HEAD` at `1f35918`, matching baseline files prior to SENTINEL X additions |
| Gradle Wrapper JAR validation & repair | `ZipFile.OpenRead` on `gradle/wrapper/gradle-wrapper.jar` | **FIXED & PASS** | Original 78,783-byte JAR failed with `Offset to Central Directory cannot be held in an Int64`; replaced with official Gradle Wrapper JAR (49,154 bytes, 35 valid ZIP entries) |
| XML well-formedness | `[xml](Get-Content ...)` | **PASS (5/5)** | `AndroidManifest.xml`, `res/values/strings.xml`, `res/values-uz/strings.xml`, `res/values/themes.xml`, `res/values/colors.xml` |
| Resource parity (`R.string.*`) | Regex scan across all `.kt` files vs EN & UZ XML | **PASS** | `108` unique `R.string.*` keys referenced; `0` missing in `values/strings.xml`; `0` missing in `values-uz/strings.xml`; `0` duplicate keys |
| Dependency & version catalog check | Parsed `app/build.gradle.kts` + `libs.versions.toml` | **PASS** | `30` active `implementation(...)` declarations, `0` duplicates |
| MediaPipe artifact verification | HTTP check on `dl.google.com/dl/android/maven2` | **PASS** | Confirmed `com.google.mediapipe:tasks-vision:0.10.21` POM (Apache 2.0) and AAR (18,021,237 bytes) |
| Model asset bundle verification | `ZipFile.OpenRead` on `app/src/main/assets/face_landmarker.task` | **PASS** | 3,758,596 bytes; 4 entries (`face_detector.tflite`, `face_landmarks_detector.tflite`, `geometry_pipeline_metadata_landmarks.binarypb`, `face_blendshapes.tflite`) |
| Privacy & API scan on `sentinel/**` | Regex scan across all `sentinel/*.kt` | **PASS** | `0` network, Firebase, Gemini, SharedPreferences, Room, or file-write calls in `com.example.sentinel` |
| GitHub workflow URL check | HTTP `HEAD` on Gradle wrapper download URL | **PASS** | HTTP `200` confirmed |
| Upstream template check | Recursive scan for `Greeting` | **FINDING** | `Greeting` referenced only in pre-existing `app/src/test/java/com/example/GreetingScreenshotTest.kt` (missing from `src/main`) |

---

## 3. Static Source Validation Summary (Not Executed Runtime Tests)

Because JDK and Android SDK are unavailable locally, the following were verified statically by inspection and cross-reference against official AGP 9.1.1 / CameraX 1.5.0 / MediaPipe 0.10.21 / Compose BOM 2024.09.00 APIs:
- **Package & Navigation Integrity**: Every `.kt` file package header matches its directory path; `AuthState` `when` block in `MainActivity.kt` is exhaustive across all 7 states (`LoggedOut`, `LoginSimulating`, `SentinelPending`, `BiometricPending`, `OtpPending`, `PushPending`, `Authorized`).
- **Front-Camera Strictness**: `SentinelCameraManager.kt` enforces `CameraSelector.DEFAULT_FRONT_CAMERA` and never substitutes the rear camera.
- **ImageProxy Lifecycle**: `ImageAnalysis.Analyzer` closes every `ImageProxy` inside `try { ... } finally { imageProxy.close() }`.
- **MediaPipe Thread Safety**: `FaceLandmarkerAnalyzer.kt` guards `initialize()`, `detectAsync()`, and `close()` with `synchronized(landmarkerLock)` and ensures monotonic `SystemClock.uptimeMillis()` timestamps.
- **Mode Isolation**: `SentinelVisionViewModel` (Real Mode) and `SentinelDemoViewModel` (Demo Mode) share zero state and pause/unbind each other on tab switches.

---

## 4. Tests Added (Pending Execution in JDK/SDK Environment)

| Test File | Scope | Execution Status |
|---|---|---|
| `app/src/test/java/com/example/sentinel/vision/detection/FaceLandmarkMapperTest.kt` | Empty landmarks, blendshape blinks, approximate iris gaze, lip opening, 4×4 matrix & geometric head pose | **Not run locally** (No JDK/SDK) |
| `app/src/test/java/com/example/sentinel/vision/processing/VisionFrameProcessorTest.kt` | Temporal lip oscillation detection and no-face window reset | **Not run locally** (No JDK/SDK) |
| `app/src/test/java/com/example/sentinel/vision/util/VisionErrorHandlerTest.kt` | Categorization of camera unavailable, permission, model, and generic errors | **Not run locally** (No JDK/SDK) |
| `app/src/test/java/com/example/sentinel/demo/DemoScriptBuilderTest.kt` | Deterministic outcomes & scores for all 4 Demo scenarios | **Not run locally** (No JDK/SDK) |
| `app/src/test/java/com/example/sentinel/demo/SentinelDemoViewModelTest.kt` | Coroutine playback, chronological ordering, `[SIMULATED]` flags, and `resetDemo()` | **Not run locally** (No JDK/SDK) |
| `app/src/test/java/com/example/sentinel/MfaViewModelIntegrationTest.kt` | `SentinelPending` entry/return and preservation of existing OTP/Push/Logout transitions | **Not run locally** (No JDK/SDK) |

### Pre-Existing Test Findings (Untouched Upstream Files)
1. `app/src/test/java/com/example/GreetingScreenshotTest.kt` invokes `Greeting("Robolectric")`, which does not exist in `src/main`. Running unfiltered `./gradlew testDebugUnitTest` will fail at `compileDebugUnitTestKotlin` until that upstream template test is updated or removed.
2. `app/src/test/java/com/example/ExampleRobolectricTest.kt` asserts `"My Application"` against `R.string.app_name` (which is `"SecureMFA Demo"`).
3. `./gradlew assembleDebug` (and `.github/workflows/main.yml`) does **not** compile `src/test`, so debug APK assembly is unaffected by those upstream template tests.

---

## 5. Required Verification Commands on Build Host / Phone

Run on a workstation with JDK 17+ and Android SDK 36 (or via GitHub Actions):
```bash
# 1. Build Debug APK (matches CI workflow)
./gradlew assembleDebug --no-daemon --stacktrace

# 2. Install on connected Android phone or VirtualScene-enabled emulator
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Physical Android Phone Test Checklist
1. Launch app -> verify Login screen displays **Continue with SENTINEL X** card above **Traditional MFA**.
2. Test **Traditional MFA** (`[ Avtomatik to'ldirish ]` -> login -> Biometric simulation -> OTP `554433` -> Push `HA` -> 5-tab Dashboard -> Logout).
3. Tap **Continue with SENTINEL X** -> verify **REAL VISION** mode requests Camera permission:
   - Test **Deny once** (shows retry rationale).
   - Test **Permanent denial** (shows **Open App Settings**).
   - Grant permission -> verify front camera preview + **Start Analysis** -> verify 478-point landmark overlay, blendshapes, approximate eye/lip/head-pose diagnostics, and no-face state when pointing away.
   - Background/foreground app -> verify camera releases on stop and recovers cleanly on resume.
4. Switch to **PRESENTATION DEMO** -> verify `DEMO / SIMULATED — PRESENTATION MODE` banner:
   - Run all 4 scenarios (`SUCCESS`, `FAILURE`, `SPOOFING ATTEMPT`, `RECOVERY`).
   - Verify chronological `[SIMULATED]` event timeline, **Replay**, **Reset**, and **Continue with Traditional MFA** fallback back to Login.
