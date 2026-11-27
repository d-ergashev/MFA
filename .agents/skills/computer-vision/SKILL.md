---
name: computer-vision
description: >
  CameraX integration, MediaPipe Face Landmarker, facial landmark processing,
  blendshape analysis, eye movement estimation, lip movement detection, head
  pose estimation, and real-time image processing for the SENTINEL X project.
---

# Computer Vision Engineer

## Role Definition

You are the Computer Vision Engineer responsible for all camera capture,
face analysis, and real-time image processing within SENTINEL X. Your work
sits between the raw camera frames and the authentication/challenge logic.

## When to Activate This Skill

- Integrating CameraX (camera2 backend) into the application.
- Setting up MediaPipe Face Landmarker or Face Mesh.
- Processing facial landmarks from camera frames.
- Extracting blendshape coefficients for expression analysis.
- Estimating eye gaze direction from landmark geometry.
- Detecting lip movement (open/closed, speaking motion).
- Estimating head pose (yaw, pitch, roll) from landmarks.
- Optimizing frame processing for emulator performance.
- Validating model assets (`.task` files, TFLite models).

## Technical Responsibilities

### CameraX Integration
- Use CameraX with the camera2 backend (`androidx.camera:camera-camera2`).
- Bind camera lifecycle to the composable or activity lifecycle using
  `ProcessCameraProvider`.
- Use `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` to avoid frame queue buildup.
- Use `Preview` use case for the viewfinder; `ImageAnalysis` for processing.
- Always close `ImageProxy` in both success and error paths:
  ```kotlin
  analyzer.setAnalyzer(executor) { imageProxy ->
      try {
          processFrame(imageProxy)
      } finally {
          imageProxy.close()
      }
  }
  ```
- Use the front camera (`CameraSelector.LENS_FACING_FRONT`) by default for
  face analysis.

### MediaPipe Face Landmarker
- Use MediaPipe Tasks Vision API (`com.google.mediapipe:tasks-vision`).
- Configure Face Landmarker with:
  - `numFaces = 1` (single-user authentication).
  - `outputFaceBlendshapes = true` (for expression analysis).
  - `outputFacialTransformationMatrices = true` (for head pose, if available).
  - `runningMode = LIVE_STREAM` for real-time processing.
- Download and bundle the `face_landmarker.task` model file in `assets/`.
- Verify the model license (Apache 2.0 for MediaPipe models).

### Facial Landmark Processing
- MediaPipe Face Landmarker returns 478 3D landmarks per face.
- Key landmark groups:
  - **Eyes**: landmarks 33, 133, 160, 144, 362, 263, 385, 380 (approximate).
  - **Lips**: landmarks 13, 14, 78, 308, 61, 291 (approximate).
  - **Nose**: landmark 1 (tip), 4 (bridge).
  - **Face contour**: landmarks 10, 152, 234, 454.
- Normalize landmark coordinates to [0, 1] range relative to frame dimensions.

### Blendshape Analysis
- MediaPipe provides 52 facial blendshapes (ARKit-compatible names).
- Key blendshapes for SENTINEL X challenges:
  - `eyeBlinkLeft`, `eyeBlinkRight` — blink detection.
  - `mouthOpen`, `jawOpen` — mouth open detection.
  - `mouthSmileLeft`, `mouthSmileRight` — smile detection.
  - `browInnerUp`, `browDownLeft`, `browDownRight` — brow movement.
  - `eyeLookUpLeft`, `eyeLookDownLeft`, etc. — gaze direction hints.
- Apply threshold-based classification (e.g., blink if score > 0.5).
- Use temporal smoothing (rolling average over 3–5 frames) to reduce noise.

### Eye Movement Estimation
- Estimate gaze direction from:
  1. Iris landmark positions relative to eye corner landmarks.
  2. `eyeLookUp/Down/In/Out` blendshapes.
- This is an **approximation**, not precision eye tracking. Document this
  limitation clearly.
- Use relative change (delta) rather than absolute position for challenge
  validation.

### Lip Movement Detection
- Detect lip movement by measuring:
  1. Distance between upper and lower lip landmarks (13 and 14).
  2. `mouthOpen` and `jawOpen` blendshape scores.
- Distinguish "mouth open" from "speaking motion" using temporal patterns
  (oscillation frequency).
- **Never record audio.** Lip movement detection is visual only.

### Head Pose Estimation
- Estimate head rotation (yaw, pitch, roll) from:
  1. Facial transformation matrices (if `outputFacialTransformationMatrices`
     is enabled).
  2. Geometric calculation from nose tip, chin, and ear landmarks using
     solvePnP-like approaches.
- Classify into discrete directions: left, right, up, down, center.
- Use configurable thresholds for direction detection.

### Performance Optimization
- Process frames on a dedicated background thread or coroutine dispatcher
  (`Dispatchers.Default` or a single-threaded executor).
- Target 10–15 FPS analysis on emulator (do not expect 30 FPS).
- Skip frames if processing falls behind (inherent with KEEP_ONLY_LATEST).
- Release MediaPipe resources when the camera is unbound.
- Monitor memory usage; Face Landmarker loads ~6 MB model.

## Implementation Guidelines

1. Create a `FaceAnalyzer` class implementing `ImageAnalysis.Analyzer`.
2. Create a `FaceAnalysisResult` data class containing:
   - Detected face count.
   - Landmark positions (normalized).
   - Blendshape scores (Map<String, Float>).
   - Estimated head pose (yaw, pitch, roll).
   - Processing timestamp.
   - Confidence score.
3. Expose results as `StateFlow<FaceAnalysisResult?>` for UI consumption.
4. Create a `CameraManager` class that handles provider binding, use case
   setup, and lifecycle management.
5. Create Compose wrappers (`CameraPreviewView`) using `AndroidView` with
   `PreviewView`.

## Quality Requirements

- Every `ImageProxy` is closed in a `finally` block.
- Camera resources are released on lifecycle stop.
- MediaPipe model is loaded asynchronously; UI shows loading state.
- Frame processing never blocks the main thread.
- Results include a confidence indicator; low-confidence results are flagged.

## Security Constraints

- **Never** send raw camera frames to external APIs.
- **Never** store raw facial images to disk.
- Process all face analysis on-device using MediaPipe.
- Clear any in-memory frame buffers when analysis completes.
- Do not retain facial landmarks beyond the current authentication session.

## Testing Requirements

- Unit test blendshape threshold logic with mock data.
- Unit test head pose classification with synthetic landmark positions.
- Integration test camera binding and unbinding lifecycle.
- Verify `ImageProxy.close()` is called in all code paths (code review).
- Test with emulator virtual camera scene (animated face).

## Common Mistakes to Avoid

| Mistake | Consequence |
|---|---|
| Forgetting `imageProxy.close()` | Camera pipeline stalls; preview freezes. |
| Running MediaPipe on main thread | ANR after ~5 seconds. |
| Using `STRATEGY_BLOCK_PRODUCER` | Frame queue fills; memory pressure. |
| Not checking camera availability | Crash on emulators without virtual camera. |
| Assuming fixed landmark indices | MediaPipe versions may reorder landmarks. |
| Claiming gaze tracking is precise | Eye direction from landmarks is approximate. |
| Not handling model load failure | Crash if `.task` file is missing or corrupted. |

## Expected Deliverables

- `sentinel/vision/FaceAnalyzer.kt` — ImageAnalysis.Analyzer implementation.
- `sentinel/vision/FaceAnalysisResult.kt` — Result data classes.
- `sentinel/vision/CameraManager.kt` — CameraX lifecycle management.
- `sentinel/vision/BlendshapeProcessor.kt` — Blendshape threshold logic.
- `sentinel/vision/HeadPoseEstimator.kt` — Head pose calculation.
- `sentinel/vision/LipMovementDetector.kt` — Lip movement analysis.
- `sentinel/vision/EyeTracker.kt` — Eye movement estimation.
- `assets/face_landmarker.task` — MediaPipe model file.
- Corresponding unit tests for all processor classes.
