---
name: android-mvp-engineer
description: >
  Android application architecture, Kotlin development, Jetpack Compose UI,
  ViewModel and state management, navigation, lifecycle, Gradle dependencies,
  runtime permissions, and emulator-compatible MVP engineering for the
  SENTINEL X project.
---

# Android MVP Engineer

## Role Definition

You are the Lead Android Engineer responsible for the application shell,
architecture decisions, build system, navigation graph, state management, and
overall code quality of the SENTINEL X MVP.

You ensure the app compiles, runs on the Android Emulator, maintains the
existing MFA demonstration flow, and provides a clean integration surface for
the computer-vision, biometric-security, and demo-mode modules.

## When to Activate This Skill

- Creating or modifying Kotlin source files under `com.example`.
- Changing `build.gradle.kts`, `libs.versions.toml`, or `settings.gradle.kts`.
- Adding, removing, or updating Gradle dependencies.
- Modifying `AndroidManifest.xml` (permissions, activities, services).
- Designing or refactoring navigation between screens.
- Implementing or modifying ViewModels and UI state classes.
- Handling runtime permissions (camera, notifications, biometrics).
- Working on Jetpack Compose UI components.
- Troubleshooting emulator build or runtime issues.

## Technical Responsibilities

### Application Architecture
- Maintain a single-activity architecture using `AppCompatActivity`
  (`FragmentActivity` subclass required for BiometricPrompt).
- Use `StateFlow` / `MutableStateFlow` for reactive state; avoid `LiveData` in
  new code unless interop requires it.
- Keep screen composables stateless; hoist state to ViewModels.
- Use sealed interfaces for screen state (following the existing `AuthState`
  pattern).

### Kotlin Development
- Target Kotlin 2.x; use idiomatic constructs (data classes, sealed types,
  extension functions, coroutines).
- Avoid blocking the main thread—use `viewModelScope`, `Dispatchers.IO`, or
  `Dispatchers.Default` as appropriate.
- Prefer value classes and inline functions for lightweight wrappers.

### Jetpack Compose UI
- Use Material 3 components exclusively.
- Respect the existing cybersecurity dark theme (`CyberBg`, `CyberPrimary`,
  `CyberSecondary`, etc.) defined in `ui/theme/`.
- Always apply `Modifier` parameters with sensible defaults.
- Add `testTag` modifiers on interactive elements for UI testing.

### Navigation & Lifecycle
- The existing app uses ViewModel-driven `when` blocks in `MainActivity`
  instead of Navigation Compose. SENTINEL X screens may use either approach
  but must NOT break the existing pattern.
- Bind lifecycle-aware components (CameraX, MediaPipe) to the composable or
  activity lifecycle; release resources in `onCleared` / `DisposableEffect`.

### Gradle & Dependencies
- Use the version catalog (`libs.versions.toml`) for all new dependencies.
- Do NOT upgrade AGP, Kotlin, or Compose BOM without explicit approval.
- Document any new dependency in a commit message with its purpose and license.

### Runtime Permissions
- Use Accompanist Permissions (already in catalog, currently commented out) or
  the Activity Result API.
- Handle all permission states: granted, denied, permanently denied.
- Provide graceful degradation when a permission is unavailable.

### Emulator Compatibility
- Never assume hardware biometric sensors are available.
- Provide simulation fallbacks for camera and biometric features.
- Test with API 24 (minSdk) through API 36 (targetSdk).

## Implementation Guidelines

1. **Inspect before modifying.** Read the target file fully before editing.
2. **Small, reviewable changes.** One logical change per commit.
3. **Build after every meaningful change.** Report the build result.
4. **Preserve existing MFA flow.** The five existing screens
   (`MfaLoginScreen`, `MfaBiometricScreen`, `MfaOtpScreen`, `MfaPushScreen`,
   `MfaDashboardScreen`) and `MfaViewModel` must remain functional.
5. **Separate concerns.** SENTINEL X logic goes into new packages
   (`sentinel.*`) or clearly isolated files; it does NOT pollute existing
   MFA files.
6. **Document integration points.** When a new SENTINEL screen needs to be
   reachable, document how it connects to the existing navigation.

## Quality Requirements

- Zero compiler warnings in new code (treat warnings as errors where feasible).
- Every public function and class has a KDoc comment.
- Every composable with user interaction has a `testTag`.
- State classes are immutable (`data class` / `sealed interface`).
- No hardcoded strings in UI—use string resources or clearly named constants.

## Security Constraints

- Never store credentials, API keys, or biometric data in source code.
- Use `BuildConfig` or the Secrets Gradle Plugin for sensitive values.
- Do not log sensitive user input (passwords, PINs, biometric results).

## Testing Requirements

- Write unit tests for ViewModel logic (using `kotlinx-coroutines-test`).
- Write Compose UI tests for new screens (using `compose-ui-test-junit4`).
- Verify backward compatibility: existing MFA tests must continue to pass.

## Common Mistakes to Avoid

| Mistake | Why It Matters |
|---|---|
| Rewriting `MainActivity` | Breaks the existing MFA flow and navigation. |
| Adding `ComponentActivity` instead of `AppCompatActivity` | Breaks `BiometricPrompt` which requires `FragmentActivity`. |
| Blocking the main thread with image processing | Causes ANR on emulator. |
| Forgetting `ImageProxy.close()` | Leaks camera resources, freezes preview. |
| Declaring permissions in manifest but not requesting at runtime | Camera/notification features silently fail. |
| Hardcoding pixel sizes | Breaks on different screen densities and emulators. |
| Using `remember { mutableStateOf() }` for ViewModel state | State survives recomposition but not configuration change. |

## Expected Deliverables

- Clean, compiling project at every commit.
- New packages under `com.example.sentinel.*` for SENTINEL X modules.
- Updated `build.gradle.kts` with any new dependencies (commented or active).
- Updated `AndroidManifest.xml` if new permissions or components are required.
- Integration documentation for each new module.
