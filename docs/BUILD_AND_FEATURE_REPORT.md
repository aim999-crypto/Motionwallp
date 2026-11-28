# Build and feature report

## Build / test status
| Item | Status |
|---|---|
| Gradle build (`assembleDebug`) | **Not run.** Sandbox had no network and no Gradle/Kotlin toolchain. |
| Unit tests (`CoreTest`: depth normalisation, crop geometry) | Written, **not run**. |
| YAML syntax of workflow | Parsed OK locally; never executed on GitHub. |
| APK produced | **No.** No APK size is known. |
| Model tensor shapes | Written for Depth Anything V2 Small ONNX (input `[1,3,518,518]` float32 NCHW; output `[1,H,W]` relative inverse depth). **Not validated against the real file**; the code reads the input name from the model and throws a clear error if the output size is unexpected. |
| Device testing (picker, preview, sensors, wallpaper lifecycle) | **Not done.** |

Known risks to check on the first CI run: Kotlin/Compose API typos (code was never compiled), ONNX model URL/filename on Hugging Face, ONNX op support, Android Gradle Plugin/Compose compiler version pairing (AGP 8.5.2, Kotlin 1.9.24, Compose compiler 1.5.14, Gradle 8.9).

## Implemented (in source, unverified)
* Photo picker (system Photo Picker), EXIF-aware downsampling, pinch/drag crop to screen aspect
* On-device depth via ONNX Runtime Mobile, optional NNAPI with CPU fallback, progress, errors, depth cache
* Model install: bundled asset (CI) or HTTPS download **only with pinned SHA-256**
* Optional online provider (HTTPS only, retries, network check), disabled without endpoint
* OpenGL ES 3.0 depth-displaced mesh renderer, vignette, glow, original/depth-map views
* Rotation-vector / accelerometer motion, smoothing, sensitivity, invert axes, touch, cinematic sway
* Live wallpaper service: visibility pause, sensor lifecycle, 30/60 FPS, battery saver, idle skipping, static fallback
* Gallery of multiple wallpapers, delete to trash and restore, active selection persisted
* Compose UI: home, create+crop, processing, preview with before/after, gallery, settings, about
* GitHub Actions: debug build, unit tests, model download + SHA-256 check, optional signed release, artifacts, reports
* Procedural original sample scene

## Not implemented / partial
* Gyroscope is used through the fused rotation-vector sensor, not the raw gyroscope.
* "Depth-edge refinement" is only percentile normalisation plus a 5×5 box blur; no edge-aware filtering or inpainting.
* No GPU/LiteRT delegate; NNAPI only (may not help for this model).
* No home-screen scroll parallax, no display-rotation handling (portrait assumed).
* Online endpoint token is stored in plain SharedPreferences (not encrypted).
* Release minification off; no instrumented/UI tests; UI text is English only (README has Bangla).
* `gradle-wrapper.jar` binary not included; CI uses `setup-gradle`. Run `gradle wrapper` locally if you want `./gradlew`.
* Actions are pinned to major tags (`@v4`), not commit SHAs, because SHAs could not be looked up offline.
