# SENTINEL X — Preparation Report

**Project:** SENTINEL X MVP
**Base Application:** SecureMFA Demo (MFA-main)
**Date:** 2026-11-27
**Status:** Phase 0 — Preparation Complete. Awaiting approval to begin Phase 1.

---

## 1. Created Skills

| # | Skill | Location | Purpose |
|---|---|---|---|
| 1 | android-mvp-engineer | `.agents/skills/android-mvp-engineer/SKILL.md` | Android architecture, Kotlin, Compose UI, ViewModel, Gradle, navigation, permissions, emulator compatibility |
| 2 | computer-vision | `.agents/skills/computer-vision/SKILL.md` | CameraX, MediaPipe Face Landmarker, landmarks, blendshapes, eye tracking, lip detection, head pose |
| 3 | biometric-security | `.agents/skills/biometric-security/SKILL.md` | Auth architecture, liveness challenges, anti-spoofing demo, challenge randomization, threat modeling |
| 4 | android-emulator-testing | `.agents/skills/android-emulator-testing/SKILL.md` | Build verification, emulator testing, permission testing, regression testing, lifecycle testing |
| 5 | mvp-demo-engineer | `.agents/skills/mvp-demo-engineer/SKILL.md` | Presentation Mode, demo scenarios, security dashboard, event timeline, result visualization |

## 2. Project Rules

**Location:** `.agents/rules/sentinel-x-project-rules.md`

Covers: project preservation, development discipline, MVP constraints, security & privacy, code quality standards, file organization, and version control.

---

## 3. Existing Project Architecture Audit

### 3.1 Project Structure

```
MFA-main/
├── .github/workflows/main.yml      # GitHub Actions: build debug APK
├── app/
│   ├── build.gradle.kts             # App-level Gradle (AGP 9.1.1, Kotlin 2.2.10)
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Single activity, no permissions declared
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt           # AppCompatActivity, state-driven navigation
│       │   │   ├── MfaViewModel.kt           # Central ViewModel, all state + business logic
│       │   │   ├── MfaLoginScreen.kt         # Login with email/password/PIN
│       │   │   ├── MfaBiometricScreen.kt     # Fingerprint simulation + system BiometricPrompt
│       │   │   ├── MfaOtpScreen.kt           # 6-digit OTP with custom on-screen keypad
│       │   │   ├── MfaPushScreen.kt          # Push notification approval simulation
│       │   │   ├── MfaDashboardScreen.kt     # 5-tab dashboard (1114 lines)
│       │   │   └── ui/theme/
│       │   │       ├── Color.kt              # Cybersecurity dark palette
│       │   │       ├── Theme.kt              # Material 3 dark theme
│       │   │       └── Type.kt               # Typography (minimal customization)
│       │   └── res/                          # Standard resource directories
│       ├── test/                             # Unit tests (3 files)
│       └── androidTest/                     # Instrumented tests (1 file)
├── assets/.aistudio/                        # AI Studio marker
├── gradle/
│   ├── libs.versions.toml                   # Version catalog (96 lines, comprehensive)
│   └── wrapper/                             # Gradle 9.3.1
├── build.gradle.kts                         # Root build file
├── settings.gradle.kts                      # Single :app module
├── .env.example                             # Gemini API key placeholder
├── metadata.json                            # AI Studio app metadata
└── README.md                                # Setup instructions
```

### 3.2 Build Configuration

| Property | Value | Notes |
|---|---|---|
| AGP | 9.1.1 | Latest; uses `release(36)` syntax |
| Kotlin | 2.2.10 | Kotlin 2.x with Compose compiler plugin |
| Gradle | 9.3.1 | Very recent |
| Compose BOM | 2024.09.00 | September 2024 release |
| compileSdk | 36 (minorApiLevel 1) | Android 16 |
| minSdk | 24 | Android 7.0 Nougat |
| targetSdk | 36 | Android 16 |
| Java compatibility | 11 | Source and target |
| Namespace | `com.example` | Should be changed for production |
| Application ID | `com.aistudio.securemfademo.axpkzw` | AI Studio generated |

### 3.3 Dependencies — Active vs. Commented Out

#### Active Dependencies
| Category | Libraries |
|---|---|
| Compose UI | BOM, Material3, UI, Graphics, Tooling Preview, Icons (Core + Extended) |
| AndroidX | Core KTX, Activity Compose, Lifecycle (Runtime KTX, ViewModel Compose, Runtime Compose), Navigation Compose, AppCompat |
| Biometrics | `androidx.biometric:biometric:1.2.0-alpha05` (direct, not in catalog) |
| Database | Room (runtime, ktx, compiler via KSP) |
| Networking | Retrofit, Converter-Moshi, OkHttp, Logging-Interceptor |
| Serialization | Moshi Kotlin, Moshi Kotlin Codegen (via KSP) |
| Coroutines | kotlinx-coroutines-android, kotlinx-coroutines-core |
| Firebase | firebase-bom (platform only; `firebase-ai` commented out) |
| Testing | JUnit, AndroidX JUnit, Espresso, Robolectric, Roborazzi, Compose UI Test |

#### Commented Out (In Catalog But Not Active)
| Library | Catalog Key | Required for SENTINEL X? |
|---|---|---|
| CameraX Camera2 | `androidx-camera-camera2` | **YES** — Core camera capture |
| CameraX Core | `androidx-camera-core` | **YES** — Core camera API |
| CameraX Lifecycle | `androidx-camera-lifecycle` | **YES** — Lifecycle-safe binding |
| CameraX View | `androidx-camera-view` | **YES** — PreviewView composable |
| Accompanist Permissions | `accompanist-permissions` | **YES** — Runtime permission handling |
| DataStore Preferences | `androidx-datastore-preferences` | Optional — Settings storage |
| Coil Compose | `coil-compose` | Optional — Image loading |
| Play Services Location | `play-services-location` | No — Not needed for MVP |
| Firebase AI | `firebase-ai` | No — Explicitly forbidden for biometric data |

#### Not in Catalog (Must Be Added)
| Library | Purpose | Required? |
|---|---|---|
| MediaPipe Tasks Vision | Face Landmarker, blendshapes | **YES** |
| `com.google.mediapipe:tasks-vision:0.10.x` | | |

### 3.4 AndroidManifest Analysis

**Current state:** Minimal manifest.
- Single activity: `.MainActivity` (launcher).
- **No permissions declared.** Camera, biometric, and notification permissions are NOT in the manifest.
- No services, receivers, or content providers.
- No `uses-feature` declarations.

**Required additions for SENTINEL X:**
```xml
<uses-permission android:name="android.permission.CAMERA" />
<uses-feature android:name="android.hardware.camera" android:required="false" />
<uses-feature android:name="android.hardware.camera.front" android:required="false" />
```

> [!IMPORTANT]
> Setting `android:required="false"` is critical for emulator compatibility.
> Some emulators do not declare camera hardware features.

### 3.5 Application Architecture

#### Navigation Pattern
The app uses a **ViewModel-driven state machine** instead of Navigation Compose:
```
AuthState.LoggedOut          → MfaLoginScreen
AuthState.LoginSimulating    → MfaLoginScreen (loading state)
AuthState.BiometricPending   → MfaBiometricScreen
AuthState.OtpPending         → MfaOtpScreen
AuthState.PushPending        → MfaPushScreen
AuthState.Authorized         → MfaDashboardScreen
```
`MainActivity` observes `authState: StateFlow<AuthState>` and renders the
appropriate screen via a `when` block.

#### State Management
- Single `MfaViewModel` manages ALL application state.
- Uses `MutableStateFlow` / `StateFlow` throughout (no LiveData).
- State is non-persistent (resets on process death).

#### Existing MFA Flow
```
Login (email + password + PIN)
  → Simulated API call (2s delay)
  → Biometric (fingerprint simulation OR system BiometricPrompt)
  → OTP (6-digit code "554433" via custom keypad + mock SMS notification)
  → Push (approval dialog with device/IP info)
  → Dashboard (5-tab: Home, Security, Devices, Permissions, Profile)
```

**All credentials are hardcoded demo values:**
- Email: `demo@mfa.uz`
- Password: `password123`
- PIN: `1234`
- OTP: `554433`

### 3.6 Existing Biometric Implementation

The `MfaBiometricScreen` provides two authentication paths:
1. **Simulation button** — 2-second delay, then auto-passes. Works on all emulators.
2. **System BiometricPrompt** — Uses `androidx.biometric` library to trigger the
   Android system fingerprint dialog. Requires `FragmentActivity` (satisfied by
   `AppCompatActivity`). Falls back to `DEVICE_CREDENTIAL` if no biometric
   hardware.

**Assessment:** The existing biometric implementation is a UI demonstration.
It does not perform actual biometric verification beyond what the Android
system provides. The simulation path always succeeds.

### 3.7 UI/Theme Assessment

The app uses a consistent **cybersecurity dark theme**:
- Near-black background (`#030712`).
- Neon cyan primary (`#00E5FF`).
- Neon green secondary (`#00E676`).
- Warning gold tertiary (`#FFB300`).
- Red error (`#FF3333`).
- Monospace font throughout.

**Assessment:** The theme is well-designed and visually appropriate for
SENTINEL X. It should be reused for SENTINEL X screens to maintain visual
consistency.

### 3.8 Localization

All UI text is in **Uzbek** (Latin script). The app was built as an academic
presentation simulator for a university in Uzbekistan.

**Decision needed:** Should SENTINEL X screens be in Uzbek or English?
Recommend English for broader MVP audience with Uzbek as optional.

---

## 4. Existing MFA Functionality Assessment

| Component | Status | Notes |
|---|---|---|
| Login Screen | ✅ Functional | Hardcoded credentials, autofill helper |
| Biometric Screen | ✅ Functional | Simulation + system prompt, animated UI |
| OTP Screen | ✅ Functional | Custom keypad, mock SMS popup |
| Push Screen | ✅ Functional | Overlay dialog with approve/deny |
| Dashboard - Home | ✅ Functional | Devices list, security logs |
| Dashboard - Security | ✅ Functional | Score gauge, scan simulation, checklist |
| Dashboard - Devices | ✅ Functional | Add/remove trusted devices |
| Dashboard - Permissions | ✅ Functional | Toggle switches (UI-only, not actual runtime) |
| Dashboard - Profile | ✅ Functional | Name editing, security details, logout |
| State Management | ✅ Functional | Complete state machine in ViewModel |
| Theme | ✅ Functional | Consistent cybersecurity dark palette |
| Animations | ✅ Functional | Pulse, scan line, transitions |
| Test Tags | ✅ Present | On most interactive elements |

**Key observation:** The Permissions tab toggles are **UI-only simulations**.
They don't actually request or revoke Android runtime permissions. This is
consistent with the app being an academic demonstration.

---

## 5. Proposed SENTINEL X Architecture

### 5.1 Module Strategy

**Recommendation: Package-based modules within the existing `:app` module.**

Rationale:
- The existing project is a single-module app.
- Creating separate Gradle modules adds build complexity disproportionate to
  MVP scope.
- Package-based separation provides logical isolation with less overhead.
- Can be refactored to Gradle modules later if the project scales.

### 5.2 Package Structure

```
com.example.sentinel/
├── vision/
│   ├── CameraManager.kt                 # CameraX lifecycle management
│   ├── FaceAnalyzer.kt                  # ImageAnalysis.Analyzer implementation
│   ├── FaceAnalysisResult.kt            # Result data classes
│   ├── BlendshapeProcessor.kt           # Threshold-based expression classification
│   ├── HeadPoseEstimator.kt             # Head rotation (yaw/pitch/roll)
│   ├── EyeTracker.kt                    # Gaze direction estimation
│   └── LipMovementDetector.kt           # Lip movement analysis
│
├── challenge/
│   ├── ChallengeType.kt                 # Sealed type: Blink, Smile, HeadTurn, etc.
│   ├── ChallengeConfig.kt              # Configurable thresholds and timing
│   ├── ChallengeGenerator.kt           # Randomized challenge sequence creation
│   └── ChallengeValidator.kt           # Challenge completion validation
│
├── liveness/
│   ├── LivenessEngine.kt               # Aggregate liveness determination
│   └── AntiSpoofingAnalyzer.kt         # MVP anti-spoofing heuristics
│
├── authentication/
│   ├── AuthenticationEngine.kt          # Interface for auth engines
│   ├── RealAuthenticationEngine.kt      # Production path using real camera
│   ├── AuthenticationSession.kt         # Session management, timeout, UUID
│   └── AuthenticationResult.kt          # Result data classes and scoring
│
├── demo/
│   ├── DemoScenario.kt                  # Predefined scenario definitions
│   ├── DemoDataSource.kt               # Simulated face analysis data
│   └── DemoOrchestrator.kt             # Scenario playback engine
│
└── ui/
    ├── SentinelEntryScreen.kt           # Mode selection (Real / Demo)
    ├── CameraPreviewScreen.kt           # Camera viewfinder + overlay
    ├── ChallengeScreen.kt               # Active challenge UI
    ├── SecurityDashboard.kt             # Monitoring dashboard
    ├── EventTimeline.kt                 # Chronological event log
    ├── ResultScreen.kt                  # Auth result display
    ├── ScenarioSelectionScreen.kt       # Demo scenario picker
    └── ModeIndicator.kt                 # Persistent mode badge
```

### 5.3 Integration with Existing App

```mermaid
flowchart TD
    A["MainActivity"] --> B{"AuthState?"}
    B -->|LoggedOut| C["MfaLoginScreen"]
    B -->|BiometricPending| D["MfaBiometricScreen"]
    B -->|OtpPending| E["MfaOtpScreen"]
    B -->|PushPending| F["MfaPushScreen"]
    B -->|Authorized| G["MfaDashboardScreen"]
    B -->|SentinelPending| H["SentinelEntryScreen"]
    
    H --> I{"Mode?"}
    I -->|Real| J["CameraPreviewScreen"]
    I -->|Demo| K["ScenarioSelectionScreen"]
    
    J --> L["ChallengeScreen"]
    K --> L
    L --> M["ResultScreen"]
    M -->|Pass| G
    M -->|Fail| N{"Retry or Fallback?"}
    N -->|Retry| H
    N -->|Fallback MFA| D
```

**Integration point:** Add a new `AuthState.SentinelPending` state to the
existing `AuthState` sealed interface. The `when` block in `MainActivity`
routes to the SENTINEL entry screen. This is the **only** required change
to existing files.

### 5.4 Dual-Mode Data Flow

```mermaid
flowchart LR
    subgraph "Real Mode"
        RC[CameraX] --> RA[FaceAnalyzer]
        RA --> RB[BlendshapeProcessor]
        RB --> RV[ChallengeValidator]
    end
    
    subgraph "Demo Mode"
        DS[DemoDataSource] --> DV[ChallengeValidator]
    end
    
    RV --> AE["AuthenticationEngine"]
    DV --> AE
    AE --> UI["UI Layer"]
```

---

## 6. Dependency and Compatibility Assessment

### 6.1 Dependencies to Uncomment
```kotlin
// These are already in libs.versions.toml — just uncomment in build.gradle.kts
implementation(libs.accompanist.permissions)
implementation(libs.androidx.camera.camera2)
implementation(libs.androidx.camera.core)
implementation(libs.androidx.camera.lifecycle)
implementation(libs.androidx.camera.view)
```

### 6.2 Dependencies to Add

| Library | Catalog Entry | Version | License |
|---|---|---|---|
| MediaPipe Tasks Vision | New entry needed | 0.10.21+ | Apache 2.0 |

```toml
# Add to [versions]
mediapipeTasks = "0.10.21"

# Add to [libraries]
mediapipe-tasks-vision = { group = "com.google.mediapipe", name = "tasks-vision", version.ref = "mediapipeTasks" }
```

### 6.3 Model Assets

| Asset | Source | Size | License |
|---|---|---|---|
| `face_landmarker.task` | MediaPipe Solutions | ~6 MB | Apache 2.0 |

Must be downloaded from Google's MediaPipe model repository and placed in
`app/src/main/assets/`.

### 6.4 Compatibility Concerns

| Concern | Risk | Mitigation |
|---|---|---|
| AGP 9.1.1 is very recent | Low | Already working in project |
| Kotlin 2.2.10 Compose compiler | Low | Compose BOM should be compatible |
| CameraX 1.5.0 on emulator | Medium | Test virtual camera binding |
| MediaPipe on x86_64 emulator | Medium | Verify native library compatibility |
| Compose BOM 2024.09.00 age | Low | Stable, well-tested |
| `minSdk 24` MediaPipe compat | Low | MediaPipe supports API 21+ |

> [!WARNING]
> MediaPipe Tasks Vision on Android emulators with x86_64 system images has
> been reported to work but should be verified early in Phase 1. If native
> library loading fails, ARM64 system images may be required.

---

## 7. Emulator Testing Recommendations

### Recommended AVD Configuration
- **Device:** Pixel 7 or Medium Phone
- **API Level:** 33 (Android 13) or 34 (Android 14) — good balance of features and stability
- **System Image:** Google APIs x86_64 (or ARM64 on Apple Silicon)
- **RAM:** 2048 MB
- **Internal Storage:** 2048 MB
- **Front Camera:** VirtualScene (provides animated face for testing)
- **GPU:** Host or Auto

### Testing Priority
1. Build verification (clean assembleDebug)
2. Existing MFA flow regression
3. Camera availability detection
4. MediaPipe model loading on emulator
5. Camera preview rendering
6. Face detection on emulator virtual camera
7. Performance profiling (FPS, memory)

### Known Emulator Limitations
- No real biometric hardware → existing simulation handles this.
- Virtual camera may not provide realistic face images → affects detection
  confidence.
- Camera rotation/orientation may differ from physical devices.
- Performance is significantly lower than physical devices.

---

## 8. Phased Implementation Roadmap

### Phase 0 — Project Preparation and Audit ✅ COMPLETE

**Objectives:** Understand existing codebase, create skills and rules, propose architecture.

**Definition of Done:** All five skills created, project rules documented, audit report delivered, architecture proposed, roadmap prepared.

---

### Phase 1 — Android Vision Foundation

**Objectives:**
- Uncomment and verify CameraX dependencies.
- Add MediaPipe Tasks Vision dependency.
- Implement basic camera preview with CameraX.
- Verify camera binding lifecycle.
- Create SENTINEL X package structure.

**Required Files and Components:**
- `build.gradle.kts` (uncomment CameraX, add MediaPipe)
- `libs.versions.toml` (add MediaPipe version)
- `AndroidManifest.xml` (add CAMERA permission + uses-feature)
- `sentinel/vision/CameraManager.kt`
- `sentinel/ui/CameraPreviewScreen.kt`
- Camera permission handling

**Dependencies:** Phase 0 complete.

**Implementation Tasks:**
1. Uncomment CameraX dependencies in `build.gradle.kts`.
2. Add MediaPipe Tasks Vision to version catalog and dependencies.
3. Add CAMERA permission and camera feature declarations to manifest.
4. Create `com.example.sentinel` package structure.
5. Implement `CameraManager` with lifecycle-safe binding.
6. Implement `CameraPreviewScreen` composable with `PreviewView`.
7. Implement camera permission request flow.
8. Add a temporary entry point to test camera preview.
9. Build and verify on emulator.

**Acceptance Criteria:**
- Project builds without errors.
- Camera preview displays on emulator.
- Camera permission is requested and handled (grant + deny).
- Camera unbinds when screen is left.
- Existing MFA flow still works.

**Test Scenarios:**
- Build debug APK successfully.
- Camera preview shows emulator virtual camera feed.
- Deny camera permission → graceful error message.
- Background app → camera released.
- Foreground app → camera re-acquired.
- Navigate through existing MFA flow → all screens work.

**Potential Risks:**
- MediaPipe native libraries may not load on x86_64 emulator.
- CameraX version may have API changes from catalog versions.
- Build time increase from new dependencies.

**Definition of Done:**
Camera preview works on emulator. MediaPipe dependency resolves. Existing MFA flow passes regression. All build commands succeed.

---

### Phase 2 — Facial Movement Intelligence

**Objectives:**
- Integrate MediaPipe Face Landmarker.
- Implement facial landmark extraction.
- Implement blendshape coefficient processing.
- Implement eye movement estimation.
- Implement lip movement detection.
- Implement head pose estimation.

**Required Files and Components:**
- `assets/face_landmarker.task` (model file)
- `sentinel/vision/FaceAnalyzer.kt`
- `sentinel/vision/FaceAnalysisResult.kt`
- `sentinel/vision/BlendshapeProcessor.kt`
- `sentinel/vision/HeadPoseEstimator.kt`
- `sentinel/vision/EyeTracker.kt`
- `sentinel/vision/LipMovementDetector.kt`
- Unit tests for all processors

**Dependencies:** Phase 1 complete (camera working).

**Implementation Tasks:**
1. Download and bundle `face_landmarker.task` model.
2. Implement `FaceAnalyzer` as `ImageAnalysis.Analyzer`.
3. Configure MediaPipe Face Landmarker (LIVE_STREAM mode, blendshapes enabled).
4. Implement `FaceAnalysisResult` data class.
5. Implement `BlendshapeProcessor` with threshold-based classification.
6. Implement `HeadPoseEstimator` from facial transformation matrices.
7. Implement `EyeTracker` from iris/eye corner landmarks.
8. Implement `LipMovementDetector` from lip landmarks and blendshapes.
9. Connect FaceAnalyzer to camera pipeline via ImageAnalysis use case.
10. Display real-time analysis results overlay on camera preview.
11. Write unit tests for all processor classes.

**Acceptance Criteria:**
- Face detected on emulator virtual camera.
- Blendshape scores displayed in real-time.
- Head pose direction classified (left/right/up/down/center).
- Eye and lip movement indicators update in real-time.
- Processing does not block main thread.
- `ImageProxy.close()` verified in all paths.

**Test Scenarios:**
- Face detection with virtual camera face → detected.
- No face in frame → "No face detected" displayed.
- Blendshape thresholds → mock data unit tests.
- Head pose classification → synthetic landmark unit tests.
- Performance: analysis runs at ≥10 FPS on emulator.

**Potential Risks:**
- MediaPipe model may not detect virtual camera's animated face.
- Face Landmarker initialization time may be noticeable.
- Memory pressure from model + camera buffers.

**Definition of Done:**
Real-time face analysis works on emulator with visual feedback. All processor unit tests pass. Camera and analysis resources are properly managed.

---

### Phase 3 — Dynamic Authentication Challenges

**Objectives:**
- Design and implement challenge types.
- Implement randomized challenge generation.
- Implement challenge validation with timing.
- Create challenge UI with visual feedback.

**Required Files and Components:**
- `sentinel/challenge/ChallengeType.kt`
- `sentinel/challenge/ChallengeConfig.kt`
- `sentinel/challenge/ChallengeGenerator.kt`
- `sentinel/challenge/ChallengeValidator.kt`
- `sentinel/ui/ChallengeScreen.kt`
- Unit tests for generator and validator

**Dependencies:** Phase 2 complete (face analysis working).

**Implementation Tasks:**
1. Define challenge types (Blink, Smile, HeadTurn, MouthOpen, Nod, RaiseBrows).
2. Implement `ChallengeConfig` with configurable thresholds and timing.
3. Implement `ChallengeGenerator` with randomized non-repeating selection.
4. Implement `ChallengeValidator` consuming `FaceAnalysisResult` stream.
5. Create `ChallengeScreen` with visual instructions, countdown, and feedback.
6. Connect challenge validation to real face analysis results.
7. Handle challenge timeout, success, and failure states.
8. Write unit tests for generation and validation logic.

**Acceptance Criteria:**
- At least 3 different challenge types working.
- Challenges are randomized (no identical sequences).
- Each challenge has a visual instruction, countdown timer, and result indicator.
- Challenge completes on correct facial response.
- Challenge fails on timeout.
- Thresholds are configurable.

**Test Scenarios:**
- Generate 100 challenge sequences → no identical adjacent sequences.
- Validate blink challenge with mock blendshape data above threshold → pass.
- Validate blink challenge with data below threshold → fail.
- Challenge timeout after configured duration → fail.
- Multiple challenges in sequence → state transitions correct.

**Potential Risks:**
- Challenge thresholds may need emulator-specific tuning.
- Virtual camera face may not produce sufficient blendshape variation.
- User experience balance between security and usability.

**Definition of Done:**
Full challenge flow works: random challenges issued, real-time validation, visual feedback, timeout handling. Unit tests pass.

---

### Phase 4 — Liveness and Anti-Spoofing Demonstration

**Objectives:**
- Implement liveness determination logic.
- Implement MVP anti-spoofing heuristics.
- Create liveness score visualization.
- Document limitations clearly.

**Required Files and Components:**
- `sentinel/liveness/LivenessEngine.kt`
- `sentinel/liveness/AntiSpoofingAnalyzer.kt`
- Updated UI for liveness indicators
- Security limitation documentation

**Dependencies:** Phase 3 complete (challenges working).

**Implementation Tasks:**
1. Implement `LivenessEngine` aggregating challenge results + temporal signals.
2. Implement `AntiSpoofingAnalyzer` with:
   - Challenge response timing analysis.
   - Multi-challenge consistency check.
   - Micro-movement detection between frames.
3. Create liveness score visualization (gauge/meter).
4. Add anti-spoofing signal indicators to dashboard.
5. Document MVP anti-spoofing limitations.
6. Write unit tests for liveness scoring.

**Acceptance Criteria:**
- Liveness score computed from challenge results + temporal data.
- Anti-spoofing signals displayed with confidence indicators.
- Limitations documented (what it can and cannot detect).
- No false claims of production-grade anti-spoofing.

**Test Scenarios:**
- All challenges passed + good temporal signals → high liveness score.
- Challenges failed + no micro-movement → low liveness score.
- Edge cases: partial pass, timeout mix.

**Potential Risks:**
- Anti-spoofing heuristics may produce false positives/negatives.
- Difficult to test spoofing detection without actual spoof material.

**Definition of Done:**
Liveness engine produces meaningful scores. Anti-spoofing signals are visible. Limitations are documented. Tests pass.

---

### Phase 5 — Authentication Orchestration

**Objectives:**
- Build complete authentication pipeline.
- Implement session management.
- Implement result scoring.
- Connect to existing MFA as fallback.

**Required Files and Components:**
- `sentinel/authentication/AuthenticationEngine.kt` (interface)
- `sentinel/authentication/RealAuthenticationEngine.kt`
- `sentinel/authentication/AuthenticationSession.kt`
- `sentinel/authentication/AuthenticationResult.kt`
- Updated `AuthState` with SENTINEL states
- Updated `MainActivity` navigation
- `sentinel/ui/ResultScreen.kt`

**Dependencies:** Phase 4 complete (liveness working).

**Implementation Tasks:**
1. Define `AuthenticationEngine` interface.
2. Implement `RealAuthenticationEngine` orchestrating vision → challenge → liveness → result.
3. Implement `AuthenticationSession` with UUID, timeout, and state tracking.
4. Implement `AuthenticationResult` with scoring logic.
5. Add `AuthState.SentinelPending` to existing sealed interface.
6. Update `MainActivity` `when` block to route to SENTINEL screens.
7. Implement `ResultScreen` with pass/fail/retry/fallback options.
8. Connect fallback to existing MFA flow.
9. Write integration tests for full pipeline.

**Acceptance Criteria:**
- Complete authentication flow: entry → camera → challenges → result.
- Session timeout enforced (60 seconds).
- Result screen shows score, challenge results, and liveness assessment.
- "Retry" returns to SENTINEL entry.
- "Fallback MFA" routes to existing biometric screen.
- Existing MFA flow unchanged.

**Test Scenarios:**
- Full flow to successful authentication.
- Full flow to failed authentication.
- Session timeout during challenges.
- Fallback to MFA after SENTINEL failure.
- Existing MFA flow regression.

**Potential Risks:**
- Adding `AuthState.SentinelPending` changes `MfaViewModel` — must be minimal and careful.
- Navigation between SENTINEL and MFA must be seamless.

**Definition of Done:**
End-to-end authentication flow works in Real Mode. Fallback to MFA functional. Session management enforced. All tests pass.

---

### Phase 6 — Presentation Mode and Security Dashboard

**Objectives:**
- Implement Demo Mode with predefined scenarios.
- Build security monitoring dashboard.
- Build event timeline.
- Implement mode indicator and switching.

**Required Files and Components:**
- `sentinel/demo/DemoScenario.kt`
- `sentinel/demo/DemoDataSource.kt`
- `sentinel/demo/DemoOrchestrator.kt`
- `sentinel/ui/ScenarioSelectionScreen.kt`
- `sentinel/ui/SecurityDashboard.kt`
- `sentinel/ui/EventTimeline.kt`
- `sentinel/ui/ModeIndicator.kt`
- `sentinel/ui/SentinelEntryScreen.kt` (mode selection)

**Dependencies:** Phase 5 complete (auth flow working).

**Implementation Tasks:**
1. Define demo scenarios (Success, Failure, Spoofing, Recovery).
2. Implement `DemoDataSource` with scripted analysis results.
3. Implement `DemoOrchestrator` with paced playback.
4. Create `ScenarioSelectionScreen` with scenario cards.
5. Create `SecurityDashboard` with real-time metrics visualization.
6. Create `EventTimeline` with chronological event log.
7. Create `ModeIndicator` persistent badge.
8. Update `SentinelEntryScreen` with Real/Demo mode selection.
9. Implement demo reset and replay.
10. Verify `[SIMULATED]` labels on all demo data.

**Acceptance Criteria:**
- All 4 demo scenarios play through correctly.
- Dashboard shows face detection, liveness score, challenges, anti-spoofing.
- Event timeline records all events chronologically.
- Mode indicator visible at all times in Demo Mode.
- Demo works without camera access.
- Reset clears all state.
- Replay produces identical results.

**Test Scenarios:**
- Each demo scenario end-to-end.
- Mode switching Real → Demo → Real.
- Demo reset clears all state.
- Demo without camera permission → works.
- `[SIMULATED]` badge present on all demo data.

**Potential Risks:**
- Dashboard complexity may impact emulator performance.
- Animation timing consistency across emulators.

**Definition of Done:**
Demo Mode fully functional with all scenarios. Dashboard and timeline working. Mode separation verified. No cross-contamination between modes.

---

### Phase 7 — Emulator QA, Performance Optimization, and MVP Release

**Objectives:**
- Full regression testing.
- Performance optimization.
- Build release APK.
- Final documentation.

**Required Files and Components:**
- Test suites (unit + instrumented)
- Performance profiling results
- Release build configuration
- Final README and documentation

**Dependencies:** Phase 6 complete (all features implemented).

**Implementation Tasks:**
1. Run full unit test suite.
2. Run full instrumented test suite on emulator.
3. Run existing MFA regression tests.
4. Profile memory usage, frame rate, and startup time.
5. Optimize any performance bottlenecks.
6. Verify all SENTINEL X features on target emulator config.
7. Build release APK.
8. Update README with SENTINEL X usage instructions.
9. Create final demo walkthrough guide.
10. Document all known limitations and future work.

**Acceptance Criteria:**
- All unit tests pass.
- All instrumented tests pass.
- Existing MFA flow passes regression.
- App starts in <3 seconds on emulator.
- Camera analysis runs at ≥10 FPS.
- Memory usage stays below 200 MB.
- Release APK builds successfully.
- Documentation complete.

**Test Scenarios:**
- Full test suite execution.
- Complete MFA flow end-to-end.
- Complete SENTINEL Real Mode flow.
- Complete SENTINEL Demo Mode (all scenarios).
- App lifecycle (background/foreground/rotation).
- Permission denial and recovery.

**Potential Risks:**
- Performance issues may require feature scaling.
- Emulator-specific bugs may be discovered late.

**Definition of Done:**
All tests pass. Performance targets met. Release APK produced. Documentation complete. MVP ready for demonstration.

---

## 9. Risks and Unresolved Technical Questions

### High Priority

| # | Risk / Question | Impact | Mitigation |
|---|---|---|---|
| 1 | MediaPipe Tasks Vision native library compatibility with x86_64 Android emulator | Blocks all face analysis | Test early in Phase 1; have ARM64 fallback AVD |
| 2 | Emulator virtual camera may not produce detectable face landmarks | Blocks challenge validation | Test with VirtualScene camera; consider supplying test images |
| 3 | Performance of MediaPipe + CameraX + Compose on emulator | May cause ANR or low FPS | Profile early; reduce analysis resolution; skip frames |

### Medium Priority

| # | Risk / Question | Impact | Mitigation |
|---|---|---|---|
| 4 | Adding `AuthState.SentinelPending` modifies shared ViewModel | Could affect existing MFA flow | Minimal change; thorough regression testing |
| 5 | MediaPipe model file size (~6 MB) in assets | Increases APK size | Acceptable for MVP; consider download-on-demand later |
| 6 | CameraX 1.5.0 API stability | API may differ from documentation examples | Verify against actual API surface |
| 7 | Compose BOM 2024.09.00 compatibility with latest CameraX viewfinder | Possible composable API mismatch | Test integration; use `AndroidView` wrapper as fallback |

### Low Priority

| # | Risk / Question | Impact | Mitigation |
|---|---|---|---|
| 8 | UI text localization (Uzbek vs English) | Presentation clarity | Decision needed: recommend English for MVP |
| 9 | Firebase BOM in dependencies but Firebase AI commented out | Unused dependency bloat | Leave as-is; removing changes existing config |
| 10 | `applicationId` is AI-Studio generated format | Unprofessional for release | Can be changed in future; not MVP-blocking |

### Unresolved Questions
1. **Localization:** Should SENTINEL X screens be in English or Uzbek?
2. **Entry Point:** Should SENTINEL X be accessible from the login screen (before MFA) or from the dashboard (after MFA)?
3. **Model Version:** Which exact version of `face_landmarker.task` model should be used?
4. **Scoring Thresholds:** What passing score should be used for MVP demonstrations?
5. **Demo Timing:** What pacing delays between demo events feel professional?

---

## 10. Summary

**Phase 0 is complete.** The existing MFA-main project has been thoroughly
audited. Five comprehensive skills have been created to guide development. Project
rules are documented. The proposed architecture integrates SENTINEL X as a
parallel system alongside the existing MFA flow.

**The project is ready for controlled Phase 1 implementation.**

> [!IMPORTANT]
> **Action Required:** Please review this report and approve before Phase 1
> begins. Key decisions needed:
> 1. Approve the package-based module strategy (vs. separate Gradle modules).
> 2. Confirm the SENTINEL X entry point location.
> 3. Decide on English vs. Uzbek localization for SENTINEL X screens.
> 4. Approve proceeding to Phase 1 — Android Vision Foundation.
