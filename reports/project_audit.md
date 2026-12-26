# Mote: Phase 1 project audit

Status: **audit only. No source file has been changed.** Implementation starts after you approve the plan in section 9.

Evidence base: the actual project in this workspace (30 Kotlin files, 10 widget providers), the 23 reference screenshots (see `WIDGET_ANALYSIS.md`), and these sources checked in this session: Android's implicit-broadcast exceptions page, the Android widget "advanced" guide, the Glance user-interaction guide, and the Android Developers blog FAQ on lock-screen widgets.

**Correction to my earlier analysis.** I wrote that the existing Calendar widget shows the date only. That was wrong: it already draws a month grid with today highlighted (Compact = big date, Standard/Detailed = month grid). The comparison below uses the code, not my earlier summary.

---

## 1. Existing architecture

| Layer | Where | Notes |
|---|---|---|
| App shell | `MainActivity.kt` | Compose, 3 themes switch live, simple navigation |
| Settings | `core/preferences/MotePrefs.kt`, `Models.kt` | One DataStore, JSON values. `WidgetConfig` per `appWidgetId` (opacity, text colour, font size, corner radius, light/dark, preset) |
| Design | `core/design/*` | Theme, dot-matrix text, shared components (used by the app, not by widgets) |
| Widgets | `features/widgets/` | `WidgetCore.kt` (`WidgetType` enum, `MoteWidget<T>` base class, `WidgetLook`, `GText`, `GBar`, `WidgetRefresher`, actions, receivers), `WidgetsImpl.kt` (10 widgets), `WidgetConfigActivity.kt` (one shared config screen), `WidgetStudioScreen.kt` |
| Data | `features/monitoring`, `weather`, `music` | `SystemReader`, `WeatherRepository` (Open-Meteo), `MusicMonitor` (MediaSession) |
| Services | `services/floating`, `services/wallpaper` | Unrelated to widgets, left alone |

How a widget works today: `MoteWidget<T>` loads data off the main thread, reads that widget's `WidgetConfig`, then draws one `Box` (background, corner radius, padding, tap action) around `Content(...)`. Each type has its own `GlanceAppWidgetReceiver`, its own `res/xml/widget_info_*.xml`, a manifest `<receiver>`, and an entry in the `WidgetType` enum. Glance 1.1.1, `SizeMode.Single`.

Reusable as-is: the base class, the config activity pattern, `WidgetRefresher`, `RefreshAction`, the pattern of embedding a real `RemoteViews` (used by the clock) when Glance can't do something.

Not reusable as-is: `WidgetLook` is monochrome (black/white), has no accent concept and no glass look; `SizeMode.Single` gives one layout regardless of size, so resizing doesn't change the layout.

## 2. Existing 10 widgets (must stay working)

| Widget | What it does | How it updates |
|---|---|---|
| Digital Clock | Big time, optional day/date. Uses `TextClock` inside `RemoteViews` | System ticks it; Mote does no work |
| Battery | Level, charging state, temperature | Tap, app open, 30 min |
| CPU | Model, cores, ABI, frequency, usage N/A when blocked | Same |
| RAM | Used / total | Same |
| Storage | Internal usage | Same |
| Network | Type, link estimate, traffic since boot | Same |
| Music | Now playing, prev/play/next. Needs notification access | Music events |
| Weather | Current temperature, condition, humidity, feels-like, cached. Needs weather enabled in Mote | WorkManager every 3 h, widget never uses network |
| Calendar | Month grid, today highlighted. No permission. Opens calendar app | Tap, app open, 30 min |
| System Monitor | Battery, RAM, storage, network together | Same |

I will not delete or restyle these. New designs get **new providers**; the existing providers keep their current look as the default. Where a reference design overlaps an existing widget (clock, calendar, weather), the new designs are separate widgets in the picker, so nobody's current home screen changes.

## 3. Screenshot-to-feature mapping and provider plan

Building about 117 designs as 117 separate home-screen widgets would flood the widget picker and the manifest. Plan: **one provider per layout shape**, with the exact design (and, for toggles/sliders, the function) chosen in the config screen. Sizes are estimates from the screenshots.

| Family | Providers (new) | Designs covered | Real data source |
|---|---|---|---|
| Quick toggle | Wide, Square, Pill | QS Types 1, 2, 4 (Type 3 never shown, see 5) x 13 functions | Section 5 |
| Slider controls | Horizontal, Vertical | Volume 1/2, Brightness 1/2 | AudioManager, Settings.System |
| Alert slider | Wide, Square, Vertical | Alert Slider 1-4 | AudioManager ringer mode |
| Weather | Forecast (wide), Compact bar, Square, Air/UV, Sun times | WX-01..18 | Open-Meteo forecast + air quality |
| Calendar designs | Square, Wide | CAL-01..13 | Local date; optional calendar events |
| Clock designs | Wide, Half | DC-20..32, Calendar12 clock | `TextClock`, `AnalogClock` |
| Health | Pedometer, Water (each square + pill) | HL-01..09 | Step sensor, manual log |
| Personalise | Personal card, Countdown, Text plate | PR-01..07 | User input |
| Productivity | Habit streak, Year progress, Event countdown, QR, Bookmarks | PD-01..06 | User input, local date |
| Games | Tic-tac-toe, Dice, Sliding puzzle, Snake, Breakout, Dino | GM x 6 | Local game state |
| Social | Folder, Bubbles, Bar | SC-01..04 | Installed apps' own icons |
| Bluetooth | Compact, Gauge | BT-01..06 | Bluetooth profiles / GATT |

Roughly 35 new providers. Existing 10 untouched.

Not in any screenshot, so **not built**: Launcher, Battery, Calculator, Camera, Clock Analog, Clock Hybrid, Device, Folder Apps, Google, Music, Notes/ToDo, Photo, Quotes, Religious. Two items in your brief are not visible in the screenshots: calendar events and lock-screen features. I handle them as described in sections 6 and 8, and flag them as outside the screenshots.

## 4. Gaps in the existing implementation

1. No accent colour, glass panel or hairline-border look in `WidgetLook` (only black/white).
2. No layout change on resize (`SizeMode.Single`). Reference widgets need size-aware layouts.
3. No bitmap renderer for rings, dot grids, gauges and custom shapes. Glance cannot draw those.
4. No custom fonts. Glance `Text` cannot use bundled fonts. Plan: a `TextClock`/`TextView` inside `RemoteViews` (same technique the clock already uses) with bundled OFL fonts.
5. Weather fetches only the current block. Missing: wind, precipitation, hourly, daily high/low, UV, air quality, sunrise/sunset.
6. Config screen only handles look settings. Missing: choose design/function, city, text, photo, goal, date, apps, permission prompts.
7. No runtime-permission flow for widgets (activity recognition, Bluetooth connect, calendar, notification policy, write settings).
8. No game state store.
9. No midnight refresh. Date widgets can show yesterday for up to 30 minutes after midnight.

## 5. Quick Settings: what Android actually allows

Rule applied to every control: read the real state with a public API; toggle directly only if a public API allows it; otherwise open the right system panel or settings page and say so on the widget. No reflection, no hidden APIs, no root.

| Control | Read real state | Direct toggle? | Behaviour in Mote |
|---|---|---|---|
| Torch | `CameraManager.TorchCallback` (no getter exists; a callback fires on registration, so Mote registers briefly on refresh) | **Yes**, `setTorchMode`, no permission | Toggles. Others turning it on/off is picked up at the next refresh |
| Volume (media) | `AudioManager.getStreamVolume` | **Yes**, `setStreamVolume` | +/- steps. Android widgets can't be dragged, so the pill is split into a "-" zone and a "+" zone |
| Ringer: sound / vibrate | `AudioManager.ringerMode` | **Yes** | Toggles |
| Ringer: silent | same | **Needs Do Not Disturb access** (notification policy) | Prompts to grant; without it, vibrate/sound only |
| Do Not Disturb | `NotificationManager.currentInterruptionFilter` | **Needs DND access** | Prompts; otherwise opens DND settings |
| Brightness | `Settings.System.SCREEN_BRIGHTNESS` | **Needs "Modify system settings"** (special access) | Prompts via system settings page; steps in 10% increments |
| Auto-rotate | `Settings.System.ACCELEROMETER_ROTATION` | Same special access | Same |
| Wi-Fi | `WifiManager.isWifiEnabled` | **No.** `setWifiEnabled` is a no-op for apps targeting Android 10+ | Opens the internet-connectivity panel (`Settings.Panel`, Android 10+) or Wi-Fi settings |
| Bluetooth | `BluetoothAdapter.isEnabled` | **No** for apps targeting Android 13+ | Opens Bluetooth settings |
| Airplane mode | `Settings.Global.AIRPLANE_MODE_ON` | **No** (blocked since Android 4.2) | Opens airplane-mode settings |
| Mobile data | No public "enabled" read without READ_PHONE_STATE. Mote shows "cellular connected" from `ConnectivityManager`, and labels it that way | **No** | Opens data/network settings |
| Hotspot | **No public state API** | **No** | Shows "tap to open", no on/off. Never a guessed state |
| Location | `LocationManager.isLocationEnabled` | **No** | Opens location settings |
| Dark mode | Reads current UI mode | **No** (privileged) | Opens display settings |
| Alarm | `AlarmManager.getNextAlarmClock()` | n/a | Shows next alarm time; opens the clock app |

**State freshness (important).** A widget cannot watch the system continuously without a background service, which the battery rules forbid. Live updates are possible for: Bluetooth connect/disconnect, ACL events, next-alarm changes (manifest-declared receivers are exempt from the Android 8 broadcast limits), and network changes via a `PendingIntent` network callback (Android 8+). Everything else refreshes after Mote's own tap, when the app opens, and on the 30-minute system interval. So if you toggle Wi-Fi from the notification shade, the widget can be out of date for up to about 30 minutes. I will document this and show nothing like "on" that I did not read recently.

Quick-settings **Type 3** layouts were never visible in the screenshots, so I will build Types 1, 2 and 4 only.

## 6. Other API findings

**Weather** (`WeatherRepository` extended, same Open-Meteo, no key). Forecast endpoint: current (temperature, feels-like, humidity, wind speed/direction, precipitation, weather code), hourly (temperature, code), daily (code, max/min, sunrise, sunset). Air-quality endpoint: US AQI and UV index. Cached; widgets never use the network. Real UV is about 0-11, so the "49 UV" in the reference was demo data and the real widget will show a true value with its true scale.

**Calendar**
- Month grids, week strip, day displays, dot progress: pure local date maths, no permission.
- Date text uses `TextClock`, so it flips at midnight by itself. For grids I add one inexact midnight alarm per day (no permission, negligible battery) so "today" moves on time.
- Events and event dots: need the runtime `READ_CALENDAR` permission. The screenshots show no event UI, so this is added as an **opt-in per widget, off by default**, only on month-grid designs, with an empty state when there are none.

**Clock**: only `TextClock` and `AnalogClock` tick without Mote doing any work. Display fonts therefore come from bundled font files on a `TextClock` (minute-accurate, zero background cost). Designs that rely on a custom picture per minute (the orange-dot geometric clock) can't tick safely, so DC-32 will be an approximation (see section 10).

**Health**
- Steps: `TYPE_STEP_COUNTER` + `ACTIVITY_RECOGNITION` permission. The sensor counts since boot, so "steps today" needs a baseline Mote records. Accurate from the first full day; on day one it shows "since HH:MM", not a made-up total. Health Connect would give true totals but adds a dependency and needs the Health Connect app on older Android.
- Water: user-logged amounts (tap +), goal in settings.

**Bluetooth** (investigated, as you asked)
- Connection state and device name: public (`BluetoothProfile` proxies, `BLUETOOTH_CONNECT` runtime permission on Android 12+). Connect/disconnect events can be received by a manifest receiver.
- Battery: `BluetoothDevice.getBatteryLevel()` and `ACTION_BATTERY_LEVEL_CHANGED` exist in the framework but are `@hide`, which is why Settings can show them and apps cannot. I will not use them. Legitimate routes: (1) GATT Battery Service for devices that expose it over BLE while connected (some do; most earbuds don't), including multiple instances for left/right/case where a device supports Battery Service v1.1; (2) HFP battery events from headsets that send them. Everything else shows **N/A**. Expect N/A for many earbuds, including some Samsung and Apple models.

**Games** (section 7).

**Lock screen** (investigated)
- Universal: lock-screen **wallpaper** via `WallpaperManager` (already in Mote).
- Widgets on the lock screen: Android's own FAQ says all widgets are eligible on **Pixel Tablet** now, with phones and tablets following in AOSP after Android 16 QPR1, and each OEM decides if and when to turn it on. So Mote's widgets can appear there **if the device offers the feature**; nothing in Mote enables it, and apps can opt out with the `not_keyguard` category. A widget that launches an activity from the lock screen requires authentication unless that activity declares `showWhenLocked`.
- Shortcuts, notification styling, always-on-display: no public third-party API. Samsung and other OEM features exist but are manufacturer-specific and not reachable through normal APIs; I will not promise them.
- Plan: keep the existing Lock Studio (previews labelled as previews), keep Mote's widgets lock-screen-eligible where the system allows it, and document the rest. No new lock-screen code beyond that.

## 7. Games inside widgets: what is genuinely possible

A widget is a set of views owned by the launcher. Mote can only change them by sending a new `RemoteViews`. A tap runs a callback, the callback changes the game state, and Mote sends the next frame. There is no animation loop and no frame callback; the Android guide describes full updates as the most expensive kind, and a callback is only guaranteed a short window to finish. Continuous real-time rendering is not available and would break the battery rule.

| Game | Widget-compatible version | Honest limit |
|---|---|---|
| Tic-tac-toe | Tap a cell, computer replies immediately, restart tap | None |
| Dice | Tap to roll (real random), restart | None |
| Sliding puzzle | Tap a tile next to the gap to slide, shuffled start, solved detection, restart | None |
| Snake | **Tap-stepped**: the board is 4 tap zones (up/down/left/right); each tap moves one step; food, growth, collision, score, restart | Not real-time: the snake doesn't move by itself |
| Breakout | **Tap-stepped**: tap left/right half to move the paddle one step and advance the ball one step; bricks, lives, score, restart | Same |
| Dino | **Tap-stepped**: each tap advances one frame; tap = jump timing; score, restart | Same |

State is stored in DataStore per widget, so it survives refreshes, resizing and reboots. Optional later experiment: short "auto-step" bursts while a callback is alive. I will not promise it, and it needs on-device measurement, which I cannot do here. None of these opens a full-screen activity.

## 8. Permissions (all runtime/special ones requested only when the user uses the matching widget)

| Permission | Used for | Type |
|---|---|---|
| `ACCESS_WIFI_STATE` | Wi-Fi state | Normal |
| `BLUETOOTH_CONNECT` | Bluetooth state/name/battery | Runtime (Android 12+) |
| `ACTIVITY_RECOGNITION` | Step counter | Runtime |
| `READ_CALENDAR` | Optional event dots | Runtime |
| Do Not Disturb access | Silent ringer, DND toggle | Special (system settings page) |
| `WRITE_SETTINGS` | Brightness, auto-rotate | Special (system settings page) |
| `<queries>` for launcher apps | Social icons | Manifest |
| `RECEIVE_BOOT_COMPLETED` | Re-arm the midnight alarm | Normal |
| Already present | `INTERNET`, `ACCESS_NETWORK_STATE` | Weather |

No `QUERY_ALL_PACKAGES`, no location permission, no exact-alarm permission, no foreground service for widgets.

## 9. Implementation plan

| Phase | Scope | Checks I can run here |
|---|---|---|
| 2A Foundation | Accent/glass look layer (new, existing widgets untouched), size-aware layouts, bitmap renderer, bundled OFL fonts, richer config screen, midnight refresh | Syntax, XML, resource refs, partial compile |
| 2B Calendar + Clock | Designs on `TextClock`/`AnalogClock`, grids, dot progress, opt-in event dots | Same |
| 2C Weather | Extended repository, 18 layouts | Same |
| 2D Personalise + Productivity | Config for text/photo/date/apps, countdowns, habit, QR (user-picked image), bookmarks | Same |
| 3A Health | Steps and water | Same |
| 3B Quick settings | Controls from section 5 with permission flows | Same |
| 3C Social + Bluetooth | App icons, state, battery tiers, N/A | Same |
| 3D Games | Six tap-driven games, state store, restart | Game logic can be unit-checked by compiling and running it as plain Kotlin here |
| 4 Testing | Everything above, plus regression check that the original 10 are unchanged | **No Gradle, no emulator, no device here.** Compose/Glance code is syntax-checked only. Nothing will be described as device-tested |
| 5 Final report | `reports/final_implementation_report.md`, updated status docs | n/a |

Each phase ends with updated `IMPLEMENTATION_STATUS.md`, `BUILD_REPORT.md`, `KNOWN_LIMITATIONS.md`, and a new ZIP. The first real compile still happens on GitHub; with this much new Glance code, expect build errors to fix.

## 10. Risks and open decisions

1. **Orange-dot geometric clock (DC-32)**: needs a different picture every minute. Safe options: a font-based approximation without the orange dots, or leave it out. Recommendation: approximation, clearly labelled.
2. **Steps**: sensor with a baseline (day one is partial) vs Health Connect (full-day totals, extra dependency). Recommendation: sensor first.
3. **Games**: tap-stepped versions, labelled as such in the app. Is this acceptable for Snake, Breakout and Dino?
4. **Event dots**: opt-in addition outside the screenshots. OK?
5. **Social icons**: real installed-app icons, original icons only for the "stay connected" art. If an app isn't installed, its slot is empty, not a fake logo.
6. **Fonts**: candidates are OFL families (a dot-matrix face, a pixel face, a condensed face, a thin face, a rounded "bubble" face, one geometric sans for UI). Final picks depend on what I can download and verify the licence for; each adds tens of KB.
7. **Size**: about 35 providers and 6+ fonts. I will measure and report the APK size only after a real build.
