# MITORA AirStrings Studio R19 — Performance video capture
v0.8.5, versionCode 25. Native Kotlin runtime. Java only for host tests.
- Studio primary button: Record video. MP4 records actual composed camera/Canvas stage with hands, strings and effects; note-event soundtrack generated from app's own isolated note samples. No microphone, external screen or other-app audio. 24 FPS target, stage-aspect output max 540 x 960, up to 90 seconds. Temporary compatible camera mode and separate bounded H.264 encoding worker. Audio-only take still in Controls.
- Library > Video: watch, seek, share, save MP4 via file picker, delete. Private local storage; explicit recording only; no background capture.
- R18 all 27 chromatic pitches (standard C4–D6), length mapping, original R17 gesture engine and GPU-first local hand tracking retained.
- Same R18 debug QA certificate/App ID for update; original R15 distinct. Debug-only, not production signing.
- Standard clean build: SDK 35, AGP 8.7.3, JDK 17+, Kotlin 1.9.24, Gradle 8.10.2; ./gradlew :app:assembleDebug. This APK rebuilt with Kotlin/D8 against exact R18 APK dependencies/assets/resources. See qa/build-0.8.5-internal and qa/R19_VIDEO_QA.md. Real Android camera/video/audio sync and experience gate HOLD until physical test.
