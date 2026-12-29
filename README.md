# Maihar City 3D

A small native Android 3D city-exploration game prototype, built with Kotlin and
OpenGL ES 2.0. Explore a stylized scene inspired by Maihar, with the Sharda
temple landmark and a miniature city street.

> This is an artistic prototype, not a geographically accurate map of Maihar.

## Play

- Drag anywhere to orbit the camera around the city.
- Build and install the debug APK, or download it from the **Android APK**
  workflow after a push or pull request.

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
