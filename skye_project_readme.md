# Skye (`com.kanishk.skye`)

A lightweight, ad-free Android weather application and landing showcase built with Kotlin, featuring home-screen widget support, background sync workers, local state persistence, and a liquid-glass web presentation page.

## Overview

Skye is designed to deliver clean weather updates and home-screen widgets without ads, bloatware, or heavy third-party SDKs. The repository includes both the native Android project (`Skye/`) and the web release assets (`index.html`, `video_1.mp4`, and `Skye.apk`) for direct distribution.

## Project Structure

```text
Skye/
├── Skye/                   # Android source project and modules
│   ├── MainActivity.kt     # Main app entry point and Compose UI host
│   ├── Widget.kt           # Home-screen Jetpack Glance app widget
│   ├── sky_widget_info.xml # AppWidgetProviderInfo metadata and sizing config
│   ├── Work.kt             # Background refresh / WorkManager scheduling
│   ├── Store.kt            # Local Jetpack DataStore persistence
│   ├── Sky.kt              # Weather fetch / meteorological domain logic
│   └── Models.kt           # Data models for weather, forecast, and UI state
├── index.html              # Liquid-glass landing page with interactive weather preview
├── video_1.mp4             # Promotional preview video embedded on the landing page
├── Skye.apk                # Signed Android APK for direct installation
└── README.md               # Project documentation
```

## Core Modules

* **`MainActivity.kt`**: Initializes the main edge-to-edge application screen, observes weather/UI state, and handles user interactions.
* **`Sky.kt` & `Models.kt`**: Define immutable data structures and core weather retrieval/formatting logic.
* **`Store.kt`**: Manages cached weather data and user/app preferences locally via Jetpack DataStore for instant startup.
* **`Work.kt`**: Handles battery-friendly background tasks and periodic weather updates via WorkManager.
* **`Widget.kt` & `sky_widget_info.xml`**: Implement and configure the home-screen widget so current weather remains accessible outside the app.
* **`index.html` & `video_1.mp4`**: Provide a responsive liquid-glass landing page with condition switching (**Clear Sky**, **Cloudy**, **Rain**, **Night**), embedded promo playback, and direct APK download support.

## Building & Running in Android Studio

1. Open the `Skye/` subfolder in **Android Studio**.
2. Let Gradle sync and index the project dependencies.
3. Connect a physical Android device or start an emulator (Android 8.0 / API 26+).
4. Click **Run** (`Shift + F10`) to build, install, and launch `com.kanishk.skye`.

## Local Web Preview & Deployment

To preview the landing page, promo video, and APK download locally from the project root:

```powershell
python -m http.server 8080
```

Open `http://localhost:8080` in a browser to verify that `index.html`, `video_1.mp4`, and `Skye.apk` load properly before publishing to GitHub Pages, Vercel, or Netlify (publish root `./`).

## Author

Built by **Kanishk Tomar** ([Kanishk442](https://github.com/Kanishk442)) with Kotlin & Jetpack Compose.