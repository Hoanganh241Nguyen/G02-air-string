# MITORA AirStrings Studio

Native Android app written in Kotlin. Version 0.8.5 (R19), versionCode 25.

## Features

- Create virtual strings with two hands; preview pitch based on string length.
- Play by moving fingers across strings, with chromatic notes and local hand tracking.
- Local MediaPipe hand inference with a GPU-first implementation.
- Record a performance video (camera, strings and effects) with the app-generated instrument soundtrack; view, share, export and delete recordings.

## Build

Requires JDK 17+, Android SDK 35 and an internet connection for Gradle dependencies and the official MediaPipe Hand Landmarker model.

```sh
./gradlew :app:assembleDebug
```

The `downloadHandModel` Gradle task downloads the official model when missing. Once packaged in the APK, tracking runs locally without a network connection. Original instrument note samples are included in the source tree.

The project includes host-side regression test sources. Real-device camera, GPU, gesture latency and video/audio sync still require device validation.

Debug builds use the Android debug signing configuration. Signing keys and local machine settings are not checked in.
