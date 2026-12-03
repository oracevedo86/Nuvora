<div align="center">

# Nuvora

### Your photography, your style.

**An Android photo gallery with viewing and editing tools, designed to adapt to phones and tablets.**

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Platform](https://img.shields.io/badge/Platform-Android-black?logo=android)

</div>

---

## ✨ About Nuvora

Nuvora is an Android photo gallery app. It brings together image browsing, full-screen viewing, and photo editing tools in a dark interface with violet accents.

The project is designed to provide an adaptive experience: the interface rearranges its elements to make the most of both a phone's display and a tablet's larger screen.

## 📱 App Preview

> The images below are **presentation mockups** based on screenshots of the app. They showcase how Nuvora looks across different screen sizes.

### Phone

<p align="center">
  <img src="docs/screenshots/phone-gallery.jpg" alt="Nuvora on a phone: photo gallery" width="32%">
  <img src="docs/screenshots/phone-crop.jpg" alt="Nuvora on a phone: cropping tool" width="32%">
  <img src="docs/screenshots/phone-editor.jpg" alt="Nuvora on a phone: photo editor" width="32%">
</p>

### Tablet

<p align="center">
  <img src="docs/screenshots/tablet-viewer.jpg" alt="Nuvora on a tablet: photo viewer" width="80%">
</p>
<p align="center">
  <img src="docs/screenshots/tablet-crop.jpg" alt="Nuvora on a tablet: cropping tool" width="49%">
  <img src="docs/screenshots/tablet-editor.jpg" alt="Nuvora on a tablet: photo editor" width="49%">
</p>

## 🧩 Features

- **Photo library:** browse images organized into folders.
- **Flexible views:** switch between grid and list layouts.
- **Photo viewer:** paged image viewing, including date and position within the collection.
- **Multi-selection:** select multiple images to share or delete them.
- **Cropping:** freeform cropping and predefined aspect ratios.
- **Transformations:** rotate and flip images horizontally.
- **Image adjustments:** brightness, shadows, contrast, saturation, and color temperature.
- **JPEG export quality:** choose the quality level when saving edited copies.
- **Effects:** sepia, black and white, and vignette.
- **Recipe presets:** apply ready-made looks such as Warm Light, Vivid, Soft Portrait, Analog, Cinematic, and Food.
- **Automatic enhancement:** automatically adjust an image.
- **Wallpaper Studio:** preview, position, and apply photos as home-screen or lock-screen wallpapers.
- **Language support:** interface available in English and Spanish, following the device language.
- **Adaptive layout:** dedicated layouts for phones and tablets.
- **Non-destructive saving:** edited images are exported at full resolution as copies to `Pictures/Nuvora` (Android 8.0 and later), keeping photo metadata except location, and leaving the original photo untouched.

## 🛠️ Tech Stack

| Technology | Purpose |
|---|---|
| Kotlin | Main programming language |
| Jetpack Compose | Declarative UI |
| Material 3 | UI components and visual system |
| Coil | Image loading |
| DataStore Preferences | App preferences |
| AndroidX | Android components and compatibility |
| Gradle | Project build system |

## 📋 Requirements

- Android 8.0 (API 26) or later.
- JDK 17 to build the project.
- Android SDK with Android 14 / API 34 to build this project version.

## 🚀 Build from Source

1. Clone the repository:

   ```bash
   git clone <REPOSITORY_URL>
   cd Nuvora
   ```

2. Open the project in Android Studio and wait for Gradle synchronization to finish.

3. Run the app from Android Studio or build a debug APK with the Gradle wrapper:

   ```bash
   ./gradlew assembleDebug
   ./gradlew testDebugUnitTest   # unit and regression tests
   ```

The APK will be generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## ⚙️ Continuous Integration

- `Tests` (`.github/workflows/tests.yml`): JVM and Robolectric tests, instrumented tests on Android 9 and Android 14 emulators, and a per-commit compilation check.
- `Build APK` (`.github/workflows/build.yml`): runs the tests and builds a debug APK (manual trigger).
- `Build signed Release APK` (`.github/workflows/release.yml`): signed builds for the development branch.

Technical documentation (Spanish): `docs/ARQUITECTURA.md`, `docs/PRUEBAS.md`, `docs/RECETAS.md`, `docs/EXPORTACION.md`, `docs/RIESGOS.md`.

## 🗺️ Project Status

Nuvora is under active development. The features listed above reflect the implementation in this version of the source code; the interface and capabilities may evolve.

## 📄 License

Unless otherwise stated, Nuvora's original source code is licensed under the **GNU General Public License v3.0 only (GPL-3.0-only)**. See [LICENSE](LICENSE) for the complete license text.

Copyright (C) 2026 oracevedo86.

Third-party dependencies and components remain subject to their respective licenses and terms.

## 🤝 Credits

Nuvora is an independent project. Its design, direction, and implementation continue to evolve through iterative development, device testing, and AI-assisted collaboration.

---

<div align="center">

**Nuvora — Your photography, your style.**

</div>
