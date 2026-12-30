# Maihar City 3D

A native Android 3D driving game, built with Kotlin and OpenGL ES 2.0. Drive a
stylized SUV through Maihar, from Ghanta Ghar and Maihar Junction to Maa Sharda
Devi Temple on Trikuta Hill.

> This is an artistic prototype, not a geographically accurate map of Maihar.

## Play

- Hold the on-screen accelerator, brake, reverse, handbrake, or steering
  controls; the steering wheel and left/right buttons both work.
- Tap **CAM** to switch between chase, cockpit, and cinematic cameras.
- Use **LIGHTS** and **HORN** as needed. The engine sound follows the throttle.
- The live mini-map marks the temple, Ghanta Ghar, the station, and your SUV.
- The clock and automatic day/night cycle run while you drive. The ropeway,
  traffic, and pedestrians keep moving.
- Build and install the debug APK, or download it from the **Android APK**
  workflow after a push or pull request. The downloadable artifact is named
  `app-debug.apk`.

## Build locally

Install JDK 17, Android SDK Platform 35, and Android Build Tools 35.0.0, then
run from the project root:

```bash
gradle assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Project

- `app/` — native Android app and OpenGL ES scene
- `.github/workflows/android.yml` — builds the debug APK and uploads it as an
  artifact
