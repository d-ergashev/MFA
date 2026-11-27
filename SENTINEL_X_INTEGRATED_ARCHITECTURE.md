# SecureMFA + SENTINEL X — Integrated Authentication Architecture

## 1. Architectural Shift: Old Flow vs. Unified Flow

### Previous Disconnected Flow
Previously, **SENTINEL X** acted as an unauthenticated entry card separate from Traditional MFA:
- Unauthenticated user opened SENTINEL X -> ran camera steps -> returned back to `AuthState.LoggedOut`.
- The user still had to sign in with Email + Password + PIN afterward, repeating login steps without a shared transaction binding.

### New Unified Authentication Pipeline
**SENTINEL X** and **SecureMFA** now operate as a single continuous authentication journey bound by an ephemeral `AuthenticationTransaction`:

1. **Stage A — Login (`MfaLoginScreen`)**: User enters credentials once. SecureMFA validates credentials, discards plaintext password and PIN immediately, and creates a unique in-memory `AuthenticationTransaction` with short TTL. Invalid credentials move to `AuthState.CredentialRejected` (staying on login UI with inline error) and never enter SENTINEL X.
2. **Stage B — SENTINEL X (`SentinelHubScreen` -> `SentinelVisionScreen`)**: Executes the 7 sequential on-device vision steps bound to `transactionId`. Temporary retry preserves the active transaction within TTL; user cancellation or expiry clears pending state cleanly.
3. **Stage C — Verification Success & Policy Evaluation (`AuthState.SentinelVerified`)**: SENTINEL X emits a structured `SentinelVerificationResult` (`transactionId`, `sentinelSessionId`, step completion, timestamps, `isSimulated = false`) to SecureMFA's `AuthenticationTransactionManager`. SecureMFA verifies transaction binding, session uniqueness (anti-replay), timestamp freshness, non-simulation, and TTL before displaying **Verification Success** (distinct from final login authorization) and routing directly to the next policy-required factor.
4. **Stage D — Required MFA Factors (`AuthState.MfaPending`)**: Preserves configured MFA factors in policy order (`BiometricPending` -> `OtpPending` -> `PushPending`). No second login occurs. If `SENTINEL X` failed or hardware camera is unavailable, normal MFA progression is blocked (`AuthState.SentinelFailed`) while an explicit policy-gated **Traditional MFA Recovery** fallback enforces all 3 MFA factors on the active validated transaction.
5. **Stage E — Final Access Decision & Dashboard (`AuthState.Authorized`)**: Only SecureMFA (`AuthenticationTransactionManager.finalizeAuthorization`) transitions to `AuthState.Authorized` after confirming valid credentials, required SENTINEL X completion (or permitted recovery mode), all required MFA factors, and non-expired transaction state. `MfaDashboardScreen` renders the approval summary banner alongside all 5 original tabs.

---

## 2. Responsibility Separation & Security Boundaries

| Component | Package | Responsibilities | Explicit Non-Responsibilities |
| :--- | :--- | :--- | :--- |
| **SENTINEL X** | `com.example.sentinel.vision.*` | Front-camera init, single-face stability, temporal blink/head/mouth movement challenges, 6 blendshape validity checks, structured `SentinelVerificationResult` | Never grants `Authorized`, never establishes identity or demographic traits, never guarantees production anti-spoofing |
| **SecureMFA Engine** | `com.example.sentinel.authentication.*` + `MfaViewModel.kt` | Credential check, `AuthenticationTransaction` lifecycle, replay/freshness/TTL checks, MFA policy evaluation, recovery fallback gating, `Authorized` session creation | Never receives or stores raw facial frames or biometric templates |
| **Presentation Demo** | `com.example.sentinel.demo.*` | Deterministic 4-scenario showcase (`SUCCESS`, `FAILURE`, `SPOOFING_ATTEMPT`, `RECOVERY`) marked `[DEMO / SIMULATED]` | Strictly isolated (`isSimulated = true` rejected by real transaction engine; `DemoShowcase` cannot authorize a session) |

### Transaction Security Controls
- **Zero Secret Retention**: Plaintext `password` and 4-digit `pin` are cleared immediately upon Stage A validation and never stored in `AuthenticationTransaction` or logs.
- **Short Lifetime (`TTL`)**: Default 5-minute transaction TTL (`300_000L` ms) and 60-second result freshness window (`60_000L` ms), monitored both on transition calls and periodically in `MainActivity`.
- **Replay & Duplicate Protection**: Consumed `sentinelSessionId` tokens and completed `MfaFactor` sets reject duplicate callbacks and stale results.
- **Cancellation & Logout**: `cancelAuthentication()`, `handlePushResponse(false)`, `TransactionExpired`, and `logout()` wipe pending transaction state and transient inputs.

---

## 3. State Machine Overview

```text
AuthState.LoggedOut
  ├──(invalid creds)──────────────────────▶ AuthState.CredentialRejected (remains on Login)
  ├──(demo showcase)──────────────────────▶ AuthState.DemoShowcase (isolated, simulated only)
  └──(valid creds)──▶ AuthState.CredentialValidation (secrets cleared, TX created)
                        └──▶ AuthState.SentinelPending (7-step on-device vision)
                               ├──(fail)──▶ AuthState.SentinelFailed
                               │              ├──(retry)────▶ AuthState.SentinelPending (same TX)
                               │              ├──(recovery if allowed)──▶ AuthState.MfaPending
                               │              └──(cancel)───▶ AuthState.AuthenticationCancelled
                               └──(pass)──▶ AuthState.SentinelVerified (Stage 3 distinct banner)
                                              └──▶ AuthState.MfaPending (policy order)
                                                     ├── BiometricPending
                                                     ├── OtpPending
                                                     └── PushPending
                                                           ├──(reject)──▶ AuthState.MfaRejected
                                                           ├──(ttl end)─▶ AuthState.TransactionExpired
                                                           ├──(cancel)──▶ AuthState.AuthenticationCancelled
                                                           └──(all pass)▶ AuthState.Authorized (Dashboard)
```

---

## 4. Changed & Created Files (Architecture Upgrade)

### Created Files
- `app/src/main/java/com/example/sentinel/authentication/AuthenticationModels.kt`
- `app/src/main/java/com/example/sentinel/authentication/AuthenticationTransactionManager.kt`
- `app/src/main/java/com/example/sentinel/ui/UnifiedAuthJourneyComponents.kt`
- `app/src/test/java/com/example/sentinel/authentication/AuthenticationTransactionManagerTest.kt`
- `SENTINEL_X_INTEGRATED_ARCHITECTURE.md`

### Modified Files
- `app/src/main/java/com/example/MfaViewModel.kt`
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/MfaLoginScreen.kt`
- `app/src/main/java/com/example/MfaBiometricScreen.kt`
- `app/src/main/java/com/example/MfaOtpScreen.kt`
- `app/src/main/java/com/example/MfaPushScreen.kt`
- `app/src/main/java/com/example/MfaDashboardScreen.kt`
- `app/src/main/java/com/example/sentinel/ui/SentinelHubScreen.kt`
- `app/src/main/java/com/example/sentinel/vision/verification/SequentialVerificationEngine.kt`
- `app/src/main/java/com/example/sentinel/vision/ui/SentinelVisionViewModel.kt`
- `app/src/main/java/com/example/sentinel/vision/ui/SentinelVisionScreen.kt`
- `app/src/main/java/com/example/sentinel/demo/SentinelDemoScreen.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-uz/strings.xml`
- `app/src/test/java/com/example/sentinel/MfaViewModelIntegrationTest.kt`
- `app/src/test/java/com/example/sentinel/vision/verification/SequentialVerificationEngineTest.kt`
- `README.md`

---

## 5. Verification & Build Status

### Static Validation Results
- XML parsing (`AndroidManifest.xml`, `res/values/strings.xml`, `res/values-uz/strings.xml`): `XML_OK`.
- Localization parity: `189` English keys (`188` translatable + `app_name` marked `translatable="false"`), `188` Uzbek keys, `0` duplicates, `0` missing translatable keys, `0` unresolved `R.string.*` usages.
- Stale navigation/symbol scan across `app/src/**/*.kt`: `0` leftover references.
- Kotlin structural check across all `42` `.kt` files: `0` package-path mismatches and `0` brace/parenthesis imbalances.
- Security log audit: `0` occurrences of plaintext password, PIN, or OTP logged via `addLog(...)`.

### Build, Tests & GitHub Actions Readiness
- **Local Toolchain Unavailable**: `JAVA_HOME` and `ANDROID_HOME` are unset and `java` is absent from `PATH` on this Windows host (`.\gradlew.bat --version` fails on missing `JAVA_HOME`). Consequently, local Gradle compilation, APK assembly, JUnit test execution (`40` `@Test` functions across `8` `com.example.sentinel.*` test suites + `3` pre-existing root test files), and Android Emulator runs were **not** executed locally.
- **CI Workflow Prepared**: [.github/workflows/main.yml](.github/workflows/main.yml) is configured on `push`/`pull_request` (`main`) and `workflow_dispatch` to provision Java 17 (`temurin`), verify the Gradle wrapper, initialize `debug.keystore`, run `./gradlew assembleDebug --no-daemon --stacktrace`, and upload `app/build/outputs/apk/debug/app-debug.apk` as `SecureMFA-Demo-APK`.
- **Pre-existing Upstream Root Tests Note**: Untouched upstream files `GreetingScreenshotTest.kt` (`Greeting`) and `ExampleRobolectricTest.kt` (`"My Application"`) remain outside `com.example.sentinel.*`.
