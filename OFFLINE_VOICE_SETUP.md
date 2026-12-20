# JARVIS AI — Offline Neural Voice Setup Guide

JARVIS AI keeps its initial APK small by separating the **large Piper/VITS neural voice model** from the app binary. Online chat and voice setup are explicitly separated:

- **AI Chat**: Uses **Firebase AI Logic (Gemini)** over the internet. Offline LLM chat is not claimed.
- **Offline Neural Voice**: Uses **Sherpa-ONNX** (`com.k2fsa.sherpa.onnx.OfflineTts`) + a separately installed **Piper/VITS** male English model stored inside private app storage (`filesDir/voice_models/`). **Zero fallback** to Google, Samsung, or Android system TTS.

## Official Verified Voice Models
1. **Alan (British Male • Medium)** *(recommended original composed voice character)*
   - URL: `https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_GB-alan-medium.tar.bz2`
   - Size: ~67.2 MB compressed (`en_GB-alan-medium.onnx`, `tokens.txt`, `espeak-ng-data/`)
2. **Ryan (US Male • Medium)**
   - URL: `https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-ryan-medium.tar.bz2`
   - Size: ~61 MB compressed (`en_US-ryan-medium.onnx`, `tokens.txt`, `espeak-ng-data/`)

## Adding the Official Sherpa-ONNX ARM64 Runtime AAR
To enable on-device native CPU neural inference in your release APK:
1. Download the official prebuilt Android `.aar` from [k2-fsa/sherpa-onnx Releases](https://github.com/k2-fsa/sherpa-onnx/releases).
2. Place the `.aar` file inside `app/libs/` (do **not** commit large voice models to Git).
3. `app/build.gradle.kts` already includes:
   - `implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))`
   - `ndk { abiFilters += listOf("arm64-v8a") }`
   - `commons-compress:1.27.1` for `.tar.bz2` / `.tar` / `.zip` extraction.

> **Important Honesty Note:** Successful Kotlin/Compose compilation alone does **not** verify native speech synthesis. Test actual model initialization and airplane-mode playback on an ARM64 Android device (e.g., Samsung Galaxy Tab A9, 4 GB RAM) after placing the official Sherpa-ONNX AAR in `app/libs/` and importing/downloading a voice model inside **Voice Model Center**.

## Device Verification Checklist
1. Fresh install with no model -> verify chat opens immediately, voice status is `Not Installed`.
2. Import `.tar.bz2` / `.zip` via **Import Voice Model** (Android SAF, airplane mode on).
3. Download model via **Download Voice Model** -> verify size prompt, mobile-data dialog, progress %, speed, ETA, pause/resume, cancel.
4. Interrupted download -> resume safely using HTTP `Range`.
5. Invalid/corrupt file -> clear validation error, never reports success.
6. Low storage check -> blocks cleanly without crashing.
7. Model initialization & airplane-mode speech playback.
8. Repeated speech requests & instant **Stop Speaking** cancellation.
9. App restart -> installed model remains `Ready` in private storage.
10. Delete & reinstall -> original imported file on user storage is never deleted.
