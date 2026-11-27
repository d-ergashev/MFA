# SENTINEL X — Project-Wide Development Rules

These rules apply to ALL work on the SENTINEL X project within the
existing MFA-main codebase. Every contributor (human or agent) must follow
them without exception.

---

## 1. Project Preservation

### Files That Must Not Be Modified Without Explicit Approval
- `MainActivity.kt` — Only additive changes (e.g., adding a new navigation
  branch) are permitted; existing `when` blocks must remain.
- `MfaViewModel.kt` — Do not alter existing `AuthState` values, state flows,
  or business logic.
- `MfaLoginScreen.kt` — Existing login UI and autofill behavior must remain.
- `MfaBiometricScreen.kt` — Biometric simulation and system prompt logic
  must remain.
- `MfaOtpScreen.kt` — OTP keypad and verification logic must remain.
- `MfaPushScreen.kt` — Push dialog simulation must remain.
- `MfaDashboardScreen.kt` — All 5 tab contents must remain functional.
- `ui/theme/Color.kt` — Existing color values must not change. New colors
  may be added.
- `ui/theme/Theme.kt` — Theme structure must remain. Extensions are allowed.
- `ui/theme/Type.kt` — Typography definitions must remain.

### Structural Rules
- **Do not delete existing files.** If a file is obsolete, document it
  rather than removing it.
- **Do not remove existing authentication screens.** The MFA flow
  (Login → Biometric → OTP → Push → Dashboard) is the primary fallback.
- **Do not remove existing OTP or push demonstration flows.**
- **Do not change existing database structures or API contracts** (Room
  entities, Retrofit interfaces, Moshi models) without explicit approval.
- **Do not replace the entire application architecture.** SENTINEL X
  integrates alongside the existing MFA system.
- **Prefer independent modules and isolated integration points.** New code
  goes in `com.example.sentinel.*` packages.

---

## 2. Development Discipline

### Before Every Change
1. **Inspect before modifying.** Read the target file fully. Understand its
   current structure, dependencies, and callers.
2. **Explain the planned changes** in a brief summary before writing code.
3. **Identify affected files** and list them before proceeding.

### During Implementation
4. **Work in small, reviewable phases.** One logical feature per change.
5. **Build after meaningful changes.** Run `./gradlew assembleDebug` and
   report the result.
6. **Run relevant tests.** At minimum, run `./gradlew testDebugUnitTest`
   after logic changes.
7. **Report all modified files** with a brief description of each change.

### After Every Change
8. **Report any unresolved issues.** Build warnings, deprecation notices,
   TODO items.
9. **Never hide build failures.** If a build fails, report the full error
   and fix it before proceeding.
10. **Never invent successful test results.** Only report tests that were
    actually executed with their actual outcomes.

### Commit Discipline
11. Each commit should be a single logical change.
12. Commit messages follow the format:
    `[SENTINEL-X] Phase N: Brief description of change`
13. Never commit broken builds to the main branch.

---

## 3. MVP Constraints

### Architecture
- **No production backend is required.** The MVP runs entirely on-device.
- **Do not introduce mandatory cloud dependencies.** Firebase, Gemini API,
  and other cloud services are optional and must degrade gracefully when
  unavailable.
- **Core demonstration functionality must work locally.** Both Real Mode
  (with camera) and Demo Mode (without camera) must function without
  internet connectivity.
- **Internet connectivity must not be required** for basic demo scenarios.

### Functionality
- **Real camera analysis must remain separate from simulation.** Never mix
  real `FaceAnalysisResult` data with `DemoDataSource` data.
- **Preserve a functional fallback MFA flow.** SENTINEL X authentication
  failure must offer a path to the existing MFA screens.
- **Emulator compatibility is mandatory.** Features that only work on
  physical devices must have documented alternatives for emulator.

### Dependencies
- **Do not add dependencies without documenting their purpose and license.**
- **Prefer established, well-maintained libraries** (AndroidX, MediaPipe,
  Google-maintained).
- **CameraX version must remain compatible** with the existing version
  catalog entries (1.5.0).
- **MediaPipe Tasks Vision** is the approved computer vision library. Do not
  add OpenCV, ML Kit Face Detection, or other alternatives without approval.

---

## 4. Security and Privacy

### Biometric Data
- **No raw biometric uploads.** Facial images, landmark coordinates, and
  blendshape vectors must never be transmitted to any external service.
- **No unnecessary biometric storage.** Do not persist facial images or
  analysis results to Room database, SharedPreferences, or files.
- **In-memory processing only.** Face analysis results exist in memory during
  the authentication session and are cleared afterward.

### Credentials
- **No hardcoded production credentials.** API keys use the Secrets Gradle
  Plugin (`.env` file, never committed).
- **No real user secrets in source code.** Demo credentials
  (`demo@mfa.uz` / `password123` / `1234`) are clearly labeled as demo data.
- **No hardcoded signing passwords.** Use environment variables for release
  signing.

### Claims
- **No false claims of production-grade anti-spoofing.** Document exact
  limitations of MVP liveness detection.
- **Clearly label simulated security events.** Every piece of demo/simulated
  data must display a `[SIMULATED]` indicator.
- **Do not claim facial expression analysis proves emotional state.**
  Blendshapes indicate facial muscle movement patterns, not emotions.
- **Do not claim liveness detection establishes identity.** Liveness confirms
  a live face; it does not confirm *whose* face.

### Accessibility & Fairness
- **Do not deny access** because a person appears sad, tired, has limited
  facial mobility, or has a disability.
- **Do not use facial features** to infer age, gender, ethnicity, or other
  demographic attributes for authentication decisions.
- **Provide alternative authentication** (MFA fallback) for users who cannot
  complete facial challenges.

---

## 5. Code Quality Standards

### Kotlin Style
- Follow Kotlin coding conventions
  (https://kotlinlang.org/docs/coding-conventions.html).
- Use meaningful names; avoid abbreviations except industry-standard ones
  (UI, OTP, MFA, FPS, etc.).
- Prefer `val` over `var`; prefer immutable data classes.
- Use `sealed interface` for state types.

### Compose Style
- Composable functions are `PascalCase`.
- Accept `Modifier` as the first optional parameter with default
  `Modifier`.
- Hoist state to the caller or ViewModel; composables should be stateless
  where possible.
- Add `testTag` to all interactive elements.

### Documentation
- All public classes and functions have KDoc comments.
- Complex logic includes inline comments explaining "why" not "what".
- Security-critical decisions are documented with rationale.

### Error Handling
- Never swallow exceptions silently.
- Camera and MediaPipe errors show user-facing messages.
- Authentication errors log to the event timeline (non-sensitive data only).

---

## 6. File Organization

### New SENTINEL X Code
```
com.example.sentinel/
├── vision/          # CameraX, MediaPipe, face analysis
├── challenge/       # Challenge types, generation, validation
├── liveness/        # Liveness determination, anti-spoofing
├── authentication/  # Auth engine, session, results
├── demo/            # Demo scenarios, mock data
└── ui/              # Compose screens, dashboard, timeline
```

### Existing MFA Code (Do Not Reorganize)
```
com.example/
├── MainActivity.kt
├── MfaViewModel.kt
├── MfaLoginScreen.kt
├── MfaBiometricScreen.kt
├── MfaOtpScreen.kt
├── MfaPushScreen.kt
├── MfaDashboardScreen.kt
└── ui/theme/
    ├── Color.kt
    ├── Theme.kt
    └── Type.kt
```

---

## 7. Version Control

- Do not force-push to shared branches.
- Do not rewrite history that others have pulled.
- Keep `.gitignore` updated for new generated files.
- Never commit:
  - `.env` files with real API keys.
  - `debug.keystore` or release keystores.
  - `build/` directories.
  - `.gradle/` cache.
  - MediaPipe model files >100 MB (use Git LFS if needed).
