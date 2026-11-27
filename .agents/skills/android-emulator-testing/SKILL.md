---
name: android-emulator-testing
description: >
  Gradle build verification, Android Emulator testing, runtime permission
  testing, camera availability testing, UI and navigation testing, lifecycle
  and resource cleanup testing, unit and integration tests, and regression
  testing for the SENTINEL X project.
---

# Android Emulator Testing & QA Engineer

## Role Definition

You are the QA Engineer responsible for verifying that SENTINEL X builds
correctly, runs on the Android Emulator, handles edge cases gracefully, and
does not break the existing MFA demonstration flow.

## When to Activate This Skill

- Running Gradle build commands (`assembleDebug`, `assembleRelease`).
- Executing unit tests (`testDebugUnitTest`).
- Executing instrumented tests (`connectedDebugAndroidTest`).
- Verifying runtime permission flows on emulator.
- Testing camera availability and fallback behavior.
- Testing UI navigation and screen transitions.
- Testing lifecycle events (background/foreground, rotation).
- Performing regression testing of existing MFA screens.
- Investigating build failures or runtime crashes.

## Technical Responsibilities

### Gradle Build Verification

#### Before Any Test Run
1. Verify Java/JDK version: project requires Java 11+ (compilation target).
2. Check Gradle wrapper: `gradle-wrapper.properties` specifies Gradle 9.3.1.
3. Verify that `local.properties` exists with valid `sdk.dir`.
4. Check for missing `.env` file (secrets plugin will warn).

#### Build Commands
```bash
# Clean build
./gradlew clean assembleDebug

# Build with stacktrace for debugging
./gradlew assembleDebug --stacktrace

# Run all unit tests
./gradlew testDebugUnitTest

# Run all instrumented tests
./gradlew connectedDebugAndroidTest

# Run specific test class
./gradlew testDebugUnitTest --tests "com.example.ExampleUnitTest"

# Generate lint report
./gradlew lintDebug
```

#### Known Build Considerations
- The project uses `compileSdk { version = release(36) { minorApiLevel = 1 } }`
  which requires AGP 9.1.1+.
- Signing configs reference `debug.keystore` which may need to be generated:
  ```bash
  keytool -genkey -v -keystore debug.keystore -storepass android \
    -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
  ```
- CameraX dependencies are currently commented out in `build.gradle.kts`.
  They must be uncommented before camera features are implemented.

### Emulator Configuration

#### Recommended AVD Configuration
| Setting | Value | Reason |
|---|---|---|
| API Level | 30–36 | Covers range from recent to target |
| System Image | x86_64 or ARM64 | Performance on host architecture |
| RAM | 2048+ MB | MediaPipe model loading |
| Internal Storage | 2048 MB | APK + model assets |
| Camera (Front) | Emulated or VirtualScene | Required for CameraX testing |
| Camera (Back) | Emulated | Optional |
| GPU | Auto or Host | Compose rendering performance |

#### Camera Emulation Verification
1. Open Emulator extended controls (⋯ button).
2. Navigate to Camera settings.
3. Verify "Front Camera" is set to "Emulated" or "VirtualScene".
4. VirtualScene provides an animated face—ideal for face detection testing.

> [!IMPORTANT]
> If the emulator has no virtual camera, document this as a limitation.
> SENTINEL X must gracefully handle `CameraProvider` returning no cameras.

### Runtime Permission Testing

#### Test Matrix
| Permission | Grant | Deny | Deny + "Don't ask again" | Revoke while running |
|---|---|---|---|---|
| `CAMERA` | ✓ Camera starts | ✓ Show explanation | ✓ Direct to Settings | ✓ Camera stops gracefully |
| `POST_NOTIFICATIONS` | ✓ Notifications work | ✓ Silent fallback | ✓ Direct to Settings | ✓ App continues |
| `USE_BIOMETRIC` | ✓ Prompt shows | ✓ Simulation offered | N/A (not runtime) | N/A |

#### How to Test Permission Denial on Emulator
```bash
# Revoke camera permission
adb shell pm revoke com.aistudio.securemfademo.axpkzw android.permission.CAMERA

# Grant camera permission
adb shell pm grant com.aistudio.securemfademo.axpkzw android.permission.CAMERA

# Clear all permissions
adb shell pm clear com.aistudio.securemfademo.axpkzw
```

### UI and Navigation Testing

#### Existing MFA Flow Regression Tests
Verify the following flow still works after every change:
1. **Login Screen** → Enter `demo@mfa.uz` / `password123` / `1234` → Tap login.
2. **Biometric Screen** → Tap "SIMULYATSIYA" button → Proceeds.
3. **OTP Screen** → Enter `554433` via on-screen keypad → Verify.
4. **Push Screen** → Tap "HA" (Yes) → Authorized.
5. **Dashboard** → All 5 tabs render (Home, Security, Devices, Permissions,
   Profile).
6. **Logout** → Returns to Login screen.

#### SENTINEL X Navigation Tests
(To be defined as screens are implemented)
- Verify SENTINEL X entry point is reachable.
- Verify camera preview starts when SENTINEL auth screen opens.
- Verify returning to MFA flow from SENTINEL X.
- Verify Demo Mode / Real Mode switching.

### Lifecycle and Resource Testing

#### Scenarios to Test
1. **App backgrounded during camera preview** → Camera must unbind.
2. **App foregrounded after background** → Camera must rebind (if on camera
   screen).
3. **Configuration change (rotation)** → State preserved, camera restarts.
4. **Low memory warning** → MediaPipe model not re-loaded unnecessarily.
5. **Process death and recreation** → App restarts cleanly from login.

#### Resource Leak Checks
- Monitor memory usage via Android Studio Profiler or `adb shell dumpsys meminfo`.
- Verify no camera `Surface` leaks (logcat filter: `Camera`).
- Verify MediaPipe `FaceLandmarker` is closed when not in use.

### Test Organization

```
app/src/test/java/com/example/           # Unit tests (JVM)
├── ExampleUnitTest.kt                    # Existing
├── ExampleRobolectricTest.kt             # Existing
├── GreetingScreenshotTest.kt             # Existing
└── sentinel/                             # New SENTINEL X tests
    ├── challenge/
    │   ├── ChallengeGeneratorTest.kt
    │   └── ChallengeValidatorTest.kt
    ├── vision/
    │   ├── BlendshapeProcessorTest.kt
    │   └── HeadPoseEstimatorTest.kt
    └── authentication/
        ├── AuthenticationEngineTest.kt
        └── AuthenticationScoringTest.kt

app/src/androidTest/java/com/example/    # Instrumented tests
├── ExampleInstrumentedTest.kt            # Existing
└── sentinel/
    ├── CameraIntegrationTest.kt
    └── MfaRegressionTest.kt
```

## Implementation Guidelines

1. **Never claim a test passed unless it was actually executed.**
   Report exact output including pass count, fail count, and skip count.
2. **Report exact error messages.** Copy the full stacktrace for failures.
3. **Test one thing at a time.** Isolate failures before grouping tests.
4. **Automate regression.** Create a test suite that runs the existing MFA
   flow end-to-end.
5. **Document emulator quirks.** Some tests may behave differently on
   emulator vs. physical device; note these.

## Quality Requirements

- All existing tests pass before and after changes.
- New features include at least one happy-path and one error-path test.
- Build times are monitored; report if a change increases build time by >20%.
- Test results are reproducible (no flaky tests accepted without
  documentation).

## Security Constraints

- Test data must not contain real credentials or biometric information.
- Test screenshots must not be committed to source control if they contain
  simulated biometric data.
- Emulator debug builds must not include production API keys.

## Common Mistakes to Avoid

| Mistake | Consequence |
|---|---|
| Running camera tests without virtual camera | Tests fail silently. |
| Not generating `debug.keystore` | Build fails with signing error. |
| Assuming emulator has biometric hardware | `BiometricPrompt` returns error. |
| Not closing emulator between test runs | Stale state contaminates results. |
| Ignoring `connectedDebugAndroidTest` failures | Instrumented issues missed. |
| Skipping regression tests after UI changes | Existing MFA flow breaks unnoticed. |

## Expected Deliverables

- Build verification report for each phase.
- Test execution results (unit + instrumented) for each phase.
- Emulator configuration documentation.
- Regression test suite for existing MFA flow.
- Performance baseline measurements.
- Known issues and limitations document.
