# ReVocal — Android vocal remover

**English** | [Русский](README_RU.md)

![CI](https://github.com/freetushkan/DeVocal/actions/workflows/ci.yml/badge.svg)
![Release](https://github.com/freetushkan/DeVocal/actions/workflows/release.yml/badge.svg)

ReVocal is an Android app built with Kotlin and Jetpack Compose for creating instrumental tracks and listening to audio.

## Features

- 🎤 **Three playback modes**:
  - **Original** — untouched source audio.
  - **Fast** — live stereo center cancellation (L − R).
  - **AI** — UVR-MDX-Net (Voc_FT) neural source separation; both stems are saved, mixed with independent level sliders, and can be exported as one track.
- 🧠 **On-demand AI model download** — about 67 MB on first AI use. The model stays in private app storage and is checked against its size and SHA-256 digest.
- 📂 **Local audio files** — choose audio through Android's Storage Access Framework (SAF), including cloud-storage providers.
- 🕘 **Recent files** — keep up to 20 recently selected original tracks.
- ▶️ **Audio player** — play/pause, ±10-second seeking, a position slider, and mode switching.
- 🎚 **Pitch control** — half-semitone steps across a ±1-octave range, with playback speed preserved.
- 💾 **Export and share** — save or share a single processed audio file. The quick mode's vocal-reduction slider is applied to exports; AI exports mix both stems using their current level sliders.
- 🌐 **English and Russian interfaces** with a saved language preference.

## AI processing and limitations

AI mode supports 64-bit ARM (arm64-v8a) and 32-bit ARM (armeabi-v7a with NEON) devices running Android 8.1 (API 27) or later. On 32-bit ARM, the processing window defaults to 20 seconds and is capped at 30 seconds. On both architectures, AI starts with one intra-op thread per processor available to Android and reduces the count when free RAM is constrained. It runs locally through Sherpa-ONNX and UVR-MDX-Net; audio is not uploaded to a server. The first use downloads a model of about 67 MB, retained in app storage. Selecting AI mode does not start processing: press Start to run it, or press the same button again to cancel. A five-position quality/speed control adjusts overlap between app windows; the model's own window remains unchanged. Progress is reported after internal model windows, with a smoothed remaining-time estimate. Both synchronized outputs (music and vocals) are cached separately as M4A files. Two players share seeking and pitch; periodic drift correction keeps their timelines aligned, while independent sliders control their playback levels. Save and Share produce one mixed file using those levels. Inference prefers NNAPI when available and falls back to CPU. It can use substantial processing power and battery, and long tracks may take several minutes.

AI separation is generally more precise than simple phase cancellation, but it cannot guarantee a perfect result: residual vocals and artifacts depend on the source mix. It is an offline step, not a live effect. The track is processed before playback; the original file and history entry remain unchanged.

Fast mode does not recognize vocals. It removes the centered part of the stereo mix, so centered bass, kick drums, keys, or other instruments may also be weakened. Mono files cannot use this mode.

## Build locally

Requirements: Android Studio Ladybug (2024.2)+ or JDK 17+ with Android SDK, NDK 27.0.12077973, and CMake 3.22.1. The setup script builds one ABI per invocation. Build both supported native variants before assembling the APK.

~~~bash
./scripts/build_sherpa_android.sh arm64-v8a
./scripts/build_sherpa_android.sh armeabi-v7a
./gradlew assembleDebug
./gradlew assembleRelease
~~~

The minimum supported Android version is Android 8.0 (API 26).

## Third-party runtime and model

The app uses Sherpa-ONNX (Apache-2.0). The UVR-MDX-NET-Voc_FT weights are downloaded directly from the official Sherpa-ONNX model release and are not bundled in the APK or source repository. Source, SHA-256, and model notes: [AI_MODEL_NOTICES.md](AI_MODEL_NOTICES.md).

## App license

MIT
