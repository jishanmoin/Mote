# Mote

An Android customization app: live/static wallpapers, ten home-screen widgets, floating overlay widgets, a system monitor and three switchable UI themes (Nothing-inspired, Liquid Glass, Material You).

Package `com.mote.app` · Kotlin · Jetpack Compose · Glance · Media3 · DataStore · minSdk 26 · target/compile SDK 35.

> **Build status: NOT VERIFIED BY A REAL GRADLE BUILD.** The environment this was written in could not reach Maven/Google repositories, so no APK was produced there. See `BUILD_REPORT.md` for exactly what was and wasn't checked. The GitHub Actions workflow is the first real build.

## What works
- **Wallpaper**: images (JPG/PNG/WebP), GIF, MP4/WebM video via a live wallpaper service; playlists and timed rotation; paused when the screen is off.
- **Lock screen**: only the *lock wallpaper* is actually applied (through `WallpaperManager`). Clock/date/weather/battery on the Lock Studio are **previews, labelled as such**. Mote never touches PIN, fingerprint or the secure lock screen.
- **Widgets (10, Glance)**: clock, battery, CPU, RAM, storage, network, music, weather, calendar, system.
- **Floating widgets**: optional overlay (needs "display over other apps").
- **System monitor**: real values from public APIs; unreadable values are shown as N/A, never invented.
- **Music**: via MediaSession (needs notification access; Mote never reads notifications).
- **Weather**: optional, Open-Meteo, no API key, off by default.
- **Themes**: switch instantly, no restart.

Known gaps are listed in `KNOWN_LIMITATIONS.md`.

## Build
See `BUILD_GUIDE.md` (phone-only, no Android Studio needed). Locally: JDK 17 and `./gradlew assembleDebug`.

## Docs
`BUILD_GUIDE.md` · `PRIVACY.md` · `ARCHITECTURE.md` · `IMPLEMENTATION_STATUS.md` · `BUILD_REPORT.md` · `KNOWN_LIMITATIONS.md`
