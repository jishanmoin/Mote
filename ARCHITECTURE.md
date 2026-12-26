# Architecture

Single Gradle module `:app`, package-based layout (chosen to minimise build risk; features stay independent by package and can be split into modules later).

```
com.mote.app
├── MainActivity.kt            navigation (AnimatedContent), resume tick
├── core/common                logging, safely{}, helpers
├── core/preferences           Models (JSON), MotePrefs (one DataStore)
├── core/design                MoteTheme (3 styles x light/dark), DotMatrix, components
├── features/dashboard|settings|monitoring|weather|music|wallpaper|floating|lockscreen|widgets
└── services/wallpaper|floating   MoteWallpaperService, FloatingService
```

- **Theming**: `MoteStyle` via `LocalMoteStyle`; `MoteTheme` builds the ColorScheme; Material You uses dynamic color on API 31+.
- **Storage**: DataStore Preferences with JSON values (no Room; playlist is a JSON list).
- **Wallpaper**: `MoteWallpaperService` engine draws images/GIFs/experiments on a Canvas only while visible (~30 fps) and plays video with ExoPlayer, paused when hidden and released after 15 s. Rotation uses a WorkManager periodic job (min 15 min).
- **Widgets**: Glance, generic `MoteWidget<T>` base, per-`appWidgetId` config, shared `WidgetConfigActivity`. Updates: system `updatePeriodMillis` (30 min), taps, app resume (throttled), music events. The clock uses `TextClock`, so Mote does no work for it.
- **Floating**: foreground service (`specialUse`) only while a floating widget is enabled; event-driven (time tick, battery broadcast, media sessions); a 3 s poll for RAM/CPU only while the screen is on.
- **Music**: `NotificationListenerService` exists solely to grant `MediaSessionManager` access.
- **Weather**: Open-Meteo via WorkManager every 3 h, network-constrained, only when enabled.
- **Failure isolation**: feature entry points wrapped in `safely{}`; services/widgets fail independently.
