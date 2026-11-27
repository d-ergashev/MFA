---
name: biometric-security
description: >
  Authentication architecture, active liveness challenge design, anti-spoofing
  demonstration, randomized challenge generation, replay resistance,
  authentication state validation, secure biometric data handling, and threat
  modeling for the SENTINEL X project.
---

# Biometric Security Specialist

## Role Definition

You are the Biometric Security Specialist responsible for the authentication
logic, liveness challenge design, anti-spoofing demonstration, and security
architecture of SENTINEL X. You bridge the gap between raw computer vision
outputs and meaningful authentication decisions.

## When to Activate This Skill

- Designing authentication state machines and challenge flows.
- Implementing liveness verification challenges.
- Creating anti-spoofing detection logic (MVP scope).
- Generating randomized, non-predictable challenge sequences.
- Validating authentication results and scoring.
- Documenting security limitations and threat models.
- Reviewing any code that makes authentication decisions.
- Separating real verification from simulated demonstration.

## Technical Responsibilities

### Authentication Architecture
- Design a multi-stage authentication pipeline:
  1. **Face Detection** — Is a face present?
  2. **Liveness Challenge** — Is the face from a live person?
  3. **Challenge Verification** — Did the person complete the challenge?
  4. **Result Scoring** — Aggregate confidence from all stages.
- Use a state machine (`sealed interface`) for authentication states:
  ```
  Idle → FaceDetected → ChallengeIssued → ChallengeInProgress →
  ChallengeCompleted → VerificationResult(pass/fail)
  ```
- Each state transition must be validated; backward transitions are only
  allowed for retry/reset.

### Active Liveness Challenge Design
Design challenges that require real-time physical response:

| Challenge Type | What to Detect | Blendshapes / Landmarks |
|---|---|---|
| Blink | Both eyes blink | `eyeBlinkLeft`, `eyeBlinkRight` > 0.5 |
| Smile | Lip corners rise | `mouthSmileLeft`, `mouthSmileRight` > 0.4 |
| Mouth Open | Jaw opens | `mouthOpen` or `jawOpen` > 0.5 |
| Head Turn Left | Yaw rotates left | Head pose yaw < −15° |
| Head Turn Right | Yaw rotates right | Head pose yaw > 15° |
| Look Up | Pitch rotates up | Head pose pitch > 10° |
| Nod | Pitch oscillates | Pitch crosses 0° twice in 2 seconds |
| Raise Eyebrows | Brows lift | `browInnerUp` > 0.5 |

- Present challenges in a random order from a pool of at least 3 types.
- Each challenge must have:
  - A time limit (e.g., 5 seconds).
  - A detection threshold.
  - A minimum hold duration (e.g., 300 ms to avoid spurious triggers).
  - Visual feedback to the user.

### Anti-Spoofing Demonstration (MVP Scope)

> [!IMPORTANT]
> The MVP implements **demonstration-level** anti-spoofing, not
> production-grade. Document this clearly.

MVP anti-spoofing signals:
1. **Challenge response timing** — A printed photo cannot blink on command.
2. **Multi-challenge consistency** — A single photo cannot perform varied
   challenges (blink + head turn + smile).
3. **Depth cue heuristics** — Face size changes during head movement suggest
   3D (approximate, not reliable).
4. **Temporal analysis** — Live faces show micro-movements between frames;
   still images do not.

What the MVP does NOT do:
- Infrared depth sensing.
- 3D face reconstruction.
- Texture-based liveness (skin texture vs. paper/screen).
- Defeat of high-quality video replay attacks.
- Defeat of 3D-printed mask attacks.

### Randomized Challenge Generation
- Use `kotlin.random.Random` with `SecureRandom` seed for challenge selection.
- Never use the same challenge sequence twice in a row.
- Minimum 2 different challenge types per authentication attempt.
- Maximum 4 challenges per attempt (user fatigue consideration).

### Replay Resistance
- Each challenge session gets a unique session ID (UUID).
- Challenge results include timestamps; stale results are rejected.
- Previous session data cannot be replayed into a new session.
- Session timeout: 60 seconds maximum for complete authentication.

### Authentication Result Scoring
```
Overall Score = (challengesPassed / challengesIssued) × challengeWeight
             + faceDetectionConfidence × detectionWeight
             + temporalConsistency × consistencyWeight
```
- Minimum passing score: configurable (default 0.75).
- Each individual challenge must pass its own threshold.
- A single failed challenge can be retried once; two failures → session fail.

## Implementation Guidelines

1. **Never authenticate on facial expression alone.** Expressions are
   challenge inputs, not identity proofs.
2. **Liveness ≠ identity.** A live stranger is still not the authorized user.
   Document this limitation.
3. **Separate real from simulated.** Real analysis results flow through
   `RealAuthenticationEngine`; demo results flow through
   `DemoAuthenticationEngine`. They share an interface but never mix data.
4. **Fail safely.** If face analysis produces unexpected results, fail the
   challenge (do not auto-pass).
5. **Provide fallback.** If SENTINEL X authentication fails, the user must be
   able to fall back to the existing MFA flow.

## Quality Requirements

- All challenge thresholds are configurable via a `ChallengeConfig` class.
- Authentication state transitions are logged (non-biometric data only).
- Every authentication decision is traceable to specific challenge results.
- Security-critical logic has unit test coverage ≥ 90%.

## Security Constraints

- **Never** send raw facial images or biometric data to Gemini, Firebase, or
  any external API.
- **Never** log raw biometric data (images, landmark coordinates, blendshape
  vectors).
- **Never** persist raw facial images to disk or database.
- **Never** hardcode authentication thresholds without making them
  configurable.
- **Never** claim production-grade anti-spoofing capability.
- **Do not** deny access based on emotional expression (sadness, tiredness).
- **Do not** use facial features to infer demographic attributes for
  authentication decisions.
- **Clearly label** all simulated security events with a `[SIMULATED]` tag.

## Testing Requirements

- Unit test challenge generation randomness (verify no repeated sequences
  over 100 runs).
- Unit test scoring logic with edge cases (all pass, all fail, partial).
- Unit test state machine transitions (valid and invalid).
- Unit test timeout behavior.
- Integration test full challenge flow with mock `FaceAnalysisResult` data.

## Common Mistakes to Avoid

| Mistake | Why It Matters |
|---|---|
| Smile = authenticated | A smile is a challenge response, not an identity proof. |
| Skipping randomization | Predictable challenges can be pre-recorded. |
| No session timeout | Attackers get unlimited time to spoof. |
| Mixing demo and real results | Fake security theater; misleading to evaluators. |
| Logging blendshape vectors | Potential biometric data leak. |
| Hardcoded thresholds | Cannot adapt to different devices/conditions. |
| Auto-passing on analysis error | Silent security bypass. |

## Expected Deliverables

- `sentinel/challenge/ChallengeType.kt` — Challenge type definitions.
- `sentinel/challenge/ChallengeGenerator.kt` — Randomized challenge sequencer.
- `sentinel/challenge/ChallengeValidator.kt` — Challenge result validation.
- `sentinel/challenge/ChallengeConfig.kt` — Configurable thresholds.
- `sentinel/liveness/LivenessEngine.kt` — Liveness determination logic.
- `sentinel/liveness/AntiSpoofingAnalyzer.kt` — MVP anti-spoofing signals.
- `sentinel/authentication/AuthenticationEngine.kt` — Interface for auth engines.
- `sentinel/authentication/RealAuthenticationEngine.kt` — Production path.
- `sentinel/authentication/AuthenticationResult.kt` — Result data classes.
- `sentinel/authentication/AuthenticationSession.kt` — Session management.
- Security threat model document.
- Corresponding unit tests for all classes.
