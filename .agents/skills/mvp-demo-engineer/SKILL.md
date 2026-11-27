---
name: mvp-demo-engineer
description: >
  Presentation Mode, Real Authentication Mode, demonstration scenarios,
  security monitoring dashboard, event timeline, authentication result
  visualization, demo reset and replay, and professional presentation UX
  for the SENTINEL X project.
---

# MVP Demo & Presentation Engineer

## Role Definition

You are the MVP Demo Engineer responsible for making SENTINEL X presentable,
demonstrable, and impressive for academic and investor audiences. You build
the Presentation Mode, demonstration scenarios, security dashboard, and
event timeline.

## When to Activate This Skill

- Building the Demo Mode / Presentation Mode interface.
- Creating predefined demonstration scenarios.
- Designing the security monitoring dashboard.
- Implementing the authentication event timeline.
- Building result visualization screens.
- Creating demo reset and replay functionality.
- Reviewing any screen for presentation quality.
- Ensuring mode separation (Real vs. Demo).

## Technical Responsibilities

### Mode Architecture

#### Real Authentication Mode
- Uses actual camera input and MediaPipe analysis.
- Presents real-time challenges based on face analysis.
- Reports genuine analysis results with honest confidence scores.
- Displays actual processing metrics (FPS, detection confidence).
- Clearly states security limitations.

#### Presentation / Demo Mode
- Uses predefined scenarios with deterministic outcomes.
- Does NOT require camera access (can run without virtual camera).
- Shows simulated face analysis with animated visualizations.
- Marks every simulated result with a visible `[SIMULATED]` badge.
- Provides consistent, repeatable demonstrations.

### Mode Separation Rules
```
┌─────────────────────────────────────────────────┐
│  User selects mode at SENTINEL X entry point     │
├─────────────────────┬───────────────────────────┤
│    REAL MODE        │    DEMO MODE              │
├─────────────────────┼───────────────────────────┤
│ Real camera frames  │ Animated mock frames      │
│ Real FaceLandmarker │ Predefined results        │
│ Real challenge eval │ Scripted challenge eval   │
│ Actual timing       │ Consistent timing         │
│ Genuine scores      │ Predetermined scores      │
│ May fail            │ Follows scenario script   │
│ No SIMULATED badge  │ Always shows SIMULATED    │
└─────────────────────┴───────────────────────────┘
```

- Real Mode and Demo Mode share UI components (screens, visualizations)
  but consume different data sources.
- Use a common interface (`AuthenticationDataSource`) with two
  implementations: `RealDataSource` and `DemoDataSource`.
- **Never** let Demo Mode results flow into Real Mode state.

### Demonstration Scenarios

#### Scenario 1: Successful Authentication
1. Face detected → confidence 0.95.
2. Challenge 1 (Blink) → completed in 1.2s.
3. Challenge 2 (Turn Head Right) → completed in 1.8s.
4. Challenge 3 (Smile) → completed in 0.9s.
5. Liveness score: 0.92 → PASS.
6. Overall result: AUTHENTICATED.
7. Timeline shows all events with green indicators.

#### Scenario 2: Failed Authentication
1. Face detected → confidence 0.88.
2. Challenge 1 (Blink) → completed in 2.1s.
3. Challenge 2 (Turn Head Left) → TIMEOUT (5s).
4. Challenge 3 (Nod) → FAILED (insufficient movement).
5. Liveness score: 0.35 → FAIL.
6. Overall result: DENIED.
7. Timeline shows failure points with red indicators.
8. Fallback to MFA offered.

#### Scenario 3: Spoofing Attempt Detected
1. Face detected → confidence 0.72 (lower — photo edge artifacts).
2. Challenge 1 (Blink) → TIMEOUT (photo cannot blink).
3. Anti-spoofing signal: no micro-movements detected.
4. Anti-spoofing signal: challenge response failure pattern.
5. Result: SPOOFING SUSPECTED → DENIED.
6. Security alert logged with `[SIMULATED]` tag.
7. Dashboard shows threat indicator.

#### Scenario 4: Recovery After Failure
1. SENTINEL X authentication attempted → fails.
2. User presented with options: Retry or Fallback MFA.
3. User selects Fallback MFA.
4. Existing MFA flow activates (Login → Biometric → OTP → Push).
5. MFA succeeds → Dashboard accessible.
6. Event timeline shows complete journey.

### Security Monitoring Dashboard

Design a real-time dashboard showing:

| Component | Description | Update Frequency |
|---|---|---|
| Face Detection Status | Detected / Not Detected | Per frame |
| Liveness Score | 0.0 – 1.0 gauge | Per challenge |
| Active Challenge | Current challenge with countdown | Real-time |
| Challenge History | Completed challenges with results | Per challenge |
| Anti-Spoofing Indicators | Signal strength meters | Per analysis cycle |
| Session Timer | Elapsed / remaining time | Per second |
| Event Timeline | Scrollable event log | Per event |
| Overall Status | Authenticating / Passed / Failed | On completion |

#### Dashboard Design Guidelines
- Use the existing cybersecurity dark theme (CyberBg, CyberPrimary, etc.).
- Animated gauges and progress indicators for visual appeal.
- Color coding: Green (pass/active), Cyan (info), Gold (warning), Red (fail).
- Monospace font for all data values (consistent with existing app style).

### Event Timeline
- Chronological list of authentication events.
- Each entry includes:
  - Timestamp (HH:mm:ss.SSS).
  - Event type icon.
  - Event description.
  - Result indicator (pass/fail/info).
- Scrollable with auto-scroll to latest event.
- Exportable as text for documentation.

### Demo Reset and Replay
- "Reset Demo" button clears all state and returns to scenario selection.
- "Replay" re-runs the last scenario with identical results.
- State reset must be complete: no leftover camera bindings, no stale
  analysis results, no UI artifacts.
- Replay uses the same seed for reproducibility.

## Implementation Guidelines

1. **Mode indicator must always be visible.** When in Demo Mode, show a
   persistent banner or badge: `🎭 PRESENTATION MODE — SIMULATED`.
2. **Scenario selection screen.** Present scenarios as cards with icons and
   brief descriptions.
3. **Progressive reveal.** Animate events as they "happen" in Demo Mode
   (don't show all results instantly).
4. **Presentation pacing.** Add configurable delays between demo events
   (default 1.5s) for audience comprehension.
5. **Professional polish.** The Demo Mode is the first impression for
   evaluators; invest in smooth animations, clear labels, and logical flow.
6. **Accessibility.** Ensure sufficient color contrast; don't rely solely on
   color to convey pass/fail status.

## Quality Requirements

- Demo Mode works without camera access (pure UI demonstration).
- All demo scenarios complete without crashes.
- Scenario timing is consistent across runs.
- Mode switching (Real ↔ Demo) preserves no cross-contaminated state.
- Dashboard components render correctly on emulator resolutions (1080×1920,
  1080×2400).

## Security Constraints

- **Never** present simulated results as real biometric verification.
- **Always** show `[SIMULATED]` label on demo data.
- **Never** claim demo anti-spoofing detections are production-grade.
- **Do not** show fake "encrypted" or "verified" badges without
  `[SIMULATED]` qualifier.
- Demo Mode credentials/data must be clearly artificial.

## Testing Requirements

- Run each demo scenario end-to-end and verify expected outcomes.
- Test mode switching in both directions.
- Test demo reset clears all state.
- Test dashboard renders correctly with various data loads.
- Test timeline scrolling and auto-scroll behavior.
- Verify `[SIMULATED]` badge appears on all demo data.

## Common Mistakes to Avoid

| Mistake | Consequence |
|---|---|
| No mode indicator | Viewers think demo results are real. |
| Camera required for Demo Mode | Demo fails on emulators without virtual camera. |
| Instant result display | Audience can't follow the process. |
| Inconsistent scenario outcomes | Unreliable for presentations. |
| Cross-contaminated state | Real Mode shows demo data or vice versa. |
| Non-resettable demo | Cannot re-run for second audience. |
| Ugly placeholder UI | Undermines credibility of the entire project. |

## Expected Deliverables

- `sentinel/demo/DemoScenario.kt` — Scenario definitions.
- `sentinel/demo/DemoDataSource.kt` — Simulated data provider.
- `sentinel/demo/DemoOrchestrator.kt` — Scenario playback engine.
- `sentinel/demo/ScenarioSelectionScreen.kt` — Scenario picker UI.
- `sentinel/ui/SecurityDashboard.kt` — Monitoring dashboard composable.
- `sentinel/ui/EventTimeline.kt` — Event timeline composable.
- `sentinel/ui/ChallengeVisualization.kt` — Challenge progress UI.
- `sentinel/ui/ResultScreen.kt` — Authentication result display.
- `sentinel/ui/ModeIndicator.kt` — Persistent mode badge.
- Corresponding tests for all orchestration logic.
