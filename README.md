# NanoAssist — Offline On-Device Android Assistant

An Android (Kotlin + Jetpack Compose) assistant similar to Gemini Nano that runs **100% offline** using **Google AI Edge LiteRT-LM** (Gemma 4 E2B / Qwen 3 0.6B `.litertlm` models) paired with an instant hardware & local search router.

## Features

- **Real On-Device Offline LLM (`com.google.ai.edge.litertlm:litertlm-android:0.21.0`)**
  - Streams replies token-by-token on a dedicated background thread (`CPU` or `GPU/OpenCL` with automatic CPU fallback).
  - Supports tool calling via `DeviceToolSet` (`@Tool` / `ToolSet`).
  - One-tap model download (`Qwen 3 0.6B` ~585 MB or `Gemma 4 E2B` ~2.3 GB from Hugging Face `litert-community`), local `.litertlm` file import, or `adb push` auto-detection.
- **Offline Voice (0 MB Extra APK Size)**
  - **Voice Input**: Tap the mic button next to Send — uses Android's on-device `SpeechRecognizer` (`createOnDeviceSpeechRecognizer` on Android 12+, `EXTRA_PREFER_OFFLINE` fallback on older versions).
  - **Spoken Replies**: Uses Android's built-in offline `TextToSpeech` with streaming sentence playback and a mute/unmute speaker toggle in the top bar.
  - *Tip:* Make sure your language's offline speech pack is downloaded in **Android Settings → Languages → On-device speech recognition**.
- **Instant Hardware Control (Works Offline, 0 MB Model Required)**
  - **Flashlight / Torch**: ON, OFF, toggle, external Quick Settings sync (`TorchCallback`), and Morse **SOS strobe** mode.
  - **System Status**: Battery level/charging, free storage, available RAM, and offline/online network state.
  - **System Shortcuts**: Wi-Fi, Bluetooth, Display, Sound, Battery, Storage, Airplane Mode, Apps.
  - **Offline Timers & Alarms** via Clock intents.
- **On-Device & Web Search**
  - **Installed Apps** search & direct launch.
  - **Contacts** search (runtime `READ_CONTACTS` permission) with one-tap Call / SMS.
  - **Local Files & Media** search via `MediaStore` (photos, audio, video, files).
  - **Web Search** browser launcher when online (graceful offline notice otherwise).

## Open & Run

1. Open `/home/antigravity/NanoAssist` in **Android Studio**.
2. Sync Gradle and run on a physical Android device (recommended for flashlight & on-device LLM) or emulator (`minSdk 24`, `compileSdk 36`).
3. Tap the top status pill in the app to download a model once (or import a `.litertlm` file). Once stored on the device, turn on Airplane Mode and use NanoAssist completely offline!

### Developer Quick-Push (skip in-app download)

```bash
adb push /path/to/Qwen3-0.6B.litertlm /data/local/tmp/model.litertlm
adb shell run-as com.nanoassist.app mkdir -p files
adb shell run-as com.nanoassist.app cp /data/local/tmp/model.litertlm files/
adb shell rm /data/local/tmp/model.litertlm
```

## Project Structure

- `app/src/main/java/com/nanoassist/app/hardware/` — `FlashlightController`, `DeviceSearchController`, `DeviceStatusProvider`
- `app/src/main/java/com/nanoassist/app/router/` — `DeviceActionRouter` (pure Kotlin, unit-tested)
- `app/src/main/java/com/nanoassist/app/llm/` — `ModelCatalog`, `ModelManager`, `DeviceToolSet`, `LiteRtEngineManager`
- `app/src/main/java/com/nanoassist/app/ui/` — `AssistantViewModel`, Material 3 theme, chat bubbles, interactive action cards, `ModelManagerSheet`
- `app/src/test/java/com/nanoassist/app/router/DeviceActionRouterTest.kt` — unit tests
