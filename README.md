# MOTIONWALL

Turns a photo into a tilt-reactive **2.5D depth-parallax live wallpaper** for Android 8.0+ (API 26+).
Package `com.motionwall.app` · Kotlin · Jetpack Compose · OpenGL ES 3.0 · ONNX Runtime Mobile.

> **Status: source complete, NOT yet compiled or run.** It was written in an environment with no network, so
> no Gradle build, test run or device test was possible. Expect to fix a few compile errors on the first CI
> run (see `docs/BUILD_AND_FEATURE_REPORT.md`). No APK exists yet.

## English: build the APK from your phone (no PC)

1. Create a GitHub account and a new **private** repository (github.com in your phone browser).
2. **Add file → Create new file**, name it `.github/workflows/build.yml`, paste the contents of `build.yml` from this ZIP, commit.
3. **Add file → Upload files** and upload the single file `motionwall-project.zip` (this project's ZIP) to the repo root. Commit.
4. Open the **Actions** tab → **Build MOTIONWALL** → **Run workflow** (keep *bundle_model* on). The first run unpacks the ZIP, commits the sources, downloads the AI model, and builds.
5. When it finishes, open the run → **Artifacts** → download `motionwall-apk`, unzip, install `app-debug.apk` (allow "install unknown apps" for your browser/file manager).
6. Optional hash pinning: the run summary prints the model's SHA-256. Save it as a repository **variable** named `MODEL_SHA256` (Settings → Secrets and variables → Actions → Variables). Later runs then reject any different file.
7. Optional signed release: add secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Without them only the debug APK is built.

If the build fails, open the failed step's log; the compile error names the file and line.

## বাংলা: ফোন থেকে APK বানানোর নিয়ম (পিসি ছাড়া)

1. ফোনের ব্রাউজারে github.com-এ অ্যাকাউন্ট খুলুন এবং একটি নতুন **private repository** বানান।
2. **Add file → Create new file** চাপুন। ফাইলের নাম দিন `.github/workflows/build.yml`। ZIP-এর ভেতরের `build.yml` ফাইলের লেখা কপি করে পেস্ট করুন এবং Commit করুন।
3. **Add file → Upload files** চাপুন এবং শুধু `motionwall-project.zip` ফাইলটি আপলোড করে Commit করুন।
4. **Actions** ট্যাবে যান → **Build MOTIONWALL** → **Run workflow** চাপুন (*bundle_model* চালু রাখুন)। প্রথমবার এটি ZIP খুলবে, সোর্স কোড সেভ করবে, AI মডেল নামাবে এবং APK বানাবে।
5. শেষ হলে ওই run খুলুন → **Artifacts** থেকে `motionwall-apk` ডাউনলোড করুন, unzip করে `app-debug.apk` ইনস্টল করুন (ব্রাউজার/ফাইল ম্যানেজারের জন্য "unknown apps" অনুমতি দিন)।
6. (ঐচ্ছিক) run summary-তে মডেলের SHA-256 দেখাবে। সেটি `MODEL_SHA256` নামে repository **variable** হিসেবে সেভ করলে পরে ভিন্ন ফাইল আর গ্রহণ হবে না।
7. (ঐচ্ছিক) signed release APK-র জন্য `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` secret যোগ করুন। না দিলে শুধু debug APK তৈরি হবে।

বিল্ড ব্যর্থ হলে ব্যর্থ ধাপের log খুলুন; error-এ ফাইল ও লাইন নম্বর থাকবে। অ্যাপ ইনস্টলের পর: **Create → ছবি বাছুন → ক্রপ → Generate depth → Preview → Set as live wallpaper**।

## How it works

* **Depth**: Depth Anything V2 Small (ONNX, Apache-2.0) at 518×518, run by ONNX Runtime Mobile on CPU (NNAPI optional, falls back to CPU). Output is robust-normalised, lightly blurred, resized to the photo and cached by photo hash.
* **Render**: a 96×96 mesh displaced in the vertex shader by the depth texture (OpenGL ES 3.0), zoomed just enough that edges never show. Vignette and glow are in the fragment shader.
* **Motion**: rotation-vector sensor (fused gyroscope) with accelerometer fallback; slow auto-recentering; touch offset; optional cinematic sway.
* **Wallpaper**: `WallpaperService` with its own EGL thread, paused and sensors unregistered when hidden, 30/60 FPS, battery saver, idle-frame skipping, static-image fallback if ES 3.0 fails.
* **Online mode**: off unless you enter an HTTPS endpoint in Settings. Protocol: POST `image/jpeg`, response is a grayscale image (bright = near). Nothing is hardcoded.

## Limitations (honest)

* 2.5D parallax from one photo, **not** volumetric 3D. Hidden background behind subjects is not reconstructed.
* Monocular depth is relative and can be wrong on glass, mirrors, sky and thin structures.
* Lock-screen behaviour depends on the phone maker; some launchers do not forward touch to wallpapers.
* APK size: with the model bundled expect roughly 120-160 MB (≈100 MB model stored uncompressed + ≈20-35 MB native runtime for arm64-v8a and armeabi-v7a). Installed size is similar plus the ≈100 MB copy the app unpacks to private storage on first use. Exact size is only known after a real build.

See `THIRD_PARTY_NOTICES.md` for licenses.
