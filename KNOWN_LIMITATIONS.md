# Known Limitations

- **Unbuilt**: first Gradle build happens on GitHub; compile errors in Compose/Glance/Media3 code are possible.
- Lock screen: customised only through the lock wallpaper. Lock clock/widgets are previews. Live wallpaper on the lock screen depends on the device maker.
- CPU and GPU usage: shown as N/A when Android blocks the data (normal on recent versions). RAM, storage, battery, network are real.
- GIF animation needs Android 9+; on Android 8 only the first frame shows.
- Glance rounded-corner radius is exact only on Android 12+.
- Calendar widget shows date only, no events (avoids READ_CALENDAR).
- Widget refresh is about every 30 min plus on tap/app open (battery choice).
- Music needs Notification access; on Android 13+ sideloaded installs need "Allow restricted settings" first.
- Weather depends on Open-Meteo availability.
- Release APK is unsigned unless signing secrets are set; unsigned APKs cannot be installed.
- APK size target (<15 MB) not measured.
- Single module instead of many, to reduce build risk.
- Versions chosen for stability (AGP 8.7.3, compileSdk 35), not the newest.


## Glass widgets (Phase 2A/2B)
- Unbuilt: see BUILD_REPORT.md. Widget bitmap rendering is not verified on a device.
- Dates can be stale until the midnight refresh (inexact alarm) or the 30-minute system update.
- Geometric clock is a font approximation. No animated orange dots.
- Month dots reflect the real month length, not the catalog's fixed grid.
- No calendar event markers (declined by design, no READ_CALENDAR).
- Bundled fonts are SIL OFL; licence text in `assets/licenses/OFL-fonts.txt`.


## Weather widgets (Phase 2C)
- Unbuilt and untested on a device (see BUILD_REPORT.md). The request URLs and parsing follow the Open-Meteo documentation but have not met a real response.
- "My location" is read only while Mote is on screen (settings, or the see-through screen after tapping the widget). Between taps the widget keeps its last position, so it can show the old city after travelling. Mote does not request background location.
- The reverse-geocoding name comes from the phone's own Geocoder; if the phone has none, the place is labelled "Current location" (no name is guessed).
- Refresh: every 3 hours with a network and battery not low, and once per tap (at most one attempt per 2 minutes). Android may delay background work further (Doze, battery saver).
- Data older than 6 hours is shown but marked with its update time (and "offline?" if the last attempt failed); older than 24 hours it is replaced by "Weather out of date". Air quality is hidden ("N/A") when older than 6 hours.
- UV: the hour's forecast UV index; if absent, the air-quality service's current value; else "N/A". AQI: US AQI from Open-Meteo's air-quality service; not available everywhere, then "N/A".
- Hourly designs show every 3rd hour; day/night icons follow the place's sunrise and sunset.
- The two time-of-day displays in the weather designs are the update time and, on forecast 6, a live system clock; the date line changes at midnight (daily alarm) or at the next 30-minute system update.
- Compact designs (air quality, UV, sunrise, sunset) show the update time only when the data is old or the last refresh failed; there is no room for it otherwise.
- The reference screenshots show sample values (for example a UV of 49) that cannot occur; Mote shows real values on the real scales (UV 0 to 11+, US AQI 0 to 500).
- Weather 1's bar is Mote's own meaning (temperature between today's low and high); the screenshot gives none.
- Rain probability and daily precipitation sums are downloaded but no reference design shows them, so they are not displayed yet.

## Personalise and Productivity widgets (Phase 2D)
- Unbuilt and untested on a device (see BUILD_REPORT.md). The editor (Compose), the Glance widgets and tap actions, DataStore itself, the photo picker, the save-image file picker, the share sheet and the FileProvider are syntax-checked only.
- **Reference designs only partly visible:** the Bookmarks card shows only its title and a row fragment, so its rows (round initial, title, host) are Mote's own layout. Personal card 2 and 4 appear as labels without a picture, so only card 1 is built. Mote does not copy brand logos: the card's three buttons use plain original symbols (globe = web link, envelope = email, phone = phone number) instead of the Instagram, Snapchat and Pinterest marks in the screenshot; the buttons open whatever address you enter.
- **Deliberate differences from the screenshots:** the habit widget shows all seven weekdays of the current week (the screenshot shows six letters); "DAYS LEFT" / "Day Remains" use correct singular and plural; the plate and event names are shown in capitals as in the reference.
- **Meaning of bars (the references do not say):** the anniversary and event bars show elapsed time from the start date to the event. One-time events start counting on the day they are created (editable); yearly events use the time since the last occurrence.
- **Leap day:** a yearly event on 29 February is observed on 28 February in years that are not leap years.
- **Past events:** a one-time event whose date has passed shows "N days ago" instead of a negative number; it is not deleted.
- **Daily change:** days remaining, the streak's "today" and year progress move on at midnight through one inexact alarm. Doze or battery saver can delay it, so a widget may show yesterday for a while after midnight; opening the editor or ticking a habit redraws immediately.
- **Habits:** only today can be ticked from the widget; the editor can correct the last 14 days; the future cannot be ticked. Up to 20 habits; check-ins older than 3,660 days are dropped.
- **Limits:** 50 events, 50 bookmarks, 30 QR codes; card name 40 characters, description 60; a very long name shrinks to fit instead of wrapping.
- **QR:** payload up to 600 bytes (bigger symbols are too dense to scan from a home screen); byte mode only; error-correction level chosen per code. The "dark" look (light modules on dark) is the reference design; ZXing reads it, but a few older scanners only read dark-on-light, hence the standard look. Mote cannot scan codes (no camera). A Wi-Fi password is stored on the phone and is readable by anyone who scans the widget.
- **Links:** web addresses must have a normal host name (ASCII; international names must be entered in their punycode form); user names in addresses and every scheme other than http/https are refused. Bookmarks open in whatever app handles the link.
- **Photo:** the rounded 256 px copy lives in app storage; it is deleted by "Remove photo" and by "Delete all my personal data" in the card editor. Android's automatic backup is off, so it is not copied to the cloud.
- **Not displayed anywhere:** no favicons (that would need the network).

## Health and Bluetooth widgets (Phase 2E-1)

- **Nothing here has run on a phone.** Step reads, permission prompts, GATT reads, broadcasts, WorkManager, DataStore and the Glance tap actions are untested. Compiled only partly (BUILD_REPORT.md).
- **Steps before the first reading of a day are not counted.** The step counter reports a total since boot; Mote takes the day's baseline at its first reading (widget added, 30-minute refresh, tap, or the shortly-after-midnight refresh). If the phone has been walked around before that, those steps are missing. After a reboot the counter restarts and Mote continues from the last known count. Launchers or battery savers that suppress widget updates make the number stale until the next tap.
- No step sensor, permission denied or no first reading: the widget shows N/A with a hint. Some phones need "Physical activity" allowed in app settings.
- **Water is manual.** A stray tap logs a serving (Undo is in the editor, reached via the launcher's Reconfigure). No reminder notifications.
- **Bluetooth battery works only for devices that expose the standard BLE Battery Service.** Many earbuds report battery over vendor-specific protocols; for those the widget shows N/A. Per-earbud and charging-case levels are not available through any public Android API and are not shown, so the "left / right / case" detail is not reproduced. If a device reports several values the lowest is shown. A cached reading is used for at most 3 hours and only for the same device; a failed read is retried after at least 15 minutes. Not tested with any real device.
- **Device name:** read from Android's audio-device list. Whether Android 12+ hides the name without the Nearby-devices permission is unverified; the widget falls back to "Bluetooth audio".
- **Connection broadcasts:** the receiver redraws on connect/disconnect. Whether Android 12+ delivers them to a widget receiver without the Nearby-devices permission is unconfirmed; the 30-minute refresh and tapping the widget are the fallback, so the display can lag.
- Steps and Bluetooth refresh only as often as the system allows for `updatePeriodMillis` (30 minutes at best).
- Designs: sample numbers in the reference screenshots are inconsistent (for example a count with a mismatched "remains" text); Mote always shows real values with the real goal. Earbud and case artwork is original, not a copy. Dots and segments never show full before the goal is reached. Long device names shrink to fit.

## Quick Settings widgets (Phase 2E-2)

- **Nothing here has run on a phone.** State reads, permission pages, settings screens, ringer/DND behaviour, torch callbacks, WorkManager refreshes, DataStore and Glance actions are untested. Only partly compiled (BUILD_REPORT.md). The behaviour below is what the public Android documentation says, not what was observed.
- **Public APIs only.** No hidden APIs, reflection, root, accessibility automation or `WRITE_SECURE_SETTINGS`.

| Control | What Android permits an ordinary app | Permission | Direct control? | What a tap opens / does | OEM notes |
|---|---|---|---|---|---|
| Torch | `CameraManager.setTorchMode` | none | Yes | toggles | State is read once with a short callback; it can be stale if another app changed it. Missing on phones without a flash (shows N/A). |
| Auto-rotate | `Settings.System.ACCELEROMETER_ROTATION` is writable | `WRITE_SETTINGS` (special, user grants on a system page) | Yes, once allowed | toggles; if not allowed, opens that app's "Modify system settings" page | Some OEMs override rotation per app. |
| Do Not Disturb | `NotificationManager.setInterruptionFilter` | notification-policy access (user grants on a system page) | Yes, once allowed | toggles; otherwise opens the policy-access page | DND modes and names differ by OEM; Mote switches between "all" and "priority only". |
| Sound / Vibrate / Silent | `AudioManager.setRingerMode` | Silent on Android 7+ needs policy access | Sound and Vibrate yes; Silent only with policy access | otherwise opens the policy-access page. Mote re-reads the mode afterwards and says so if it did not change | Some OEMs link the ringer to DND or add their own modes. |
| Volume | `AudioManager.setStreamVolume` (music stream) | none | Yes | sets the level | Only the media stream; some OEMs show their own volume panel. |
| Brightness | `Settings.System.SCREEN_BRIGHTNESS` is writable | `WRITE_SETTINGS` | Yes, once allowed | -/+ 10 points (never below a minimum so the screen cannot go black); otherwise opens the permission page | Adaptive brightness can override a manual change. Raw range differs by device. |
| Wi-Fi | Apps cannot switch Wi-Fi on or off since Android 10 | none to read state (`ACCESS_WIFI_STATE`) | No | Android 10+: the Internet Connectivity panel; older: Wi-Fi settings | Panel may be missing on some OEM builds; Mote falls back to the main Settings screen. |
| Mobile data | Cannot be switched or reliably read without phone-state permission | none (Mote deliberately does not request `READ_PHONE_STATE`) | No | Android 10+: Internet Connectivity panel; older: wireless settings | Shown as ON only when the active network is cellular, otherwise "settings". |
| Bluetooth | Apps cannot enable or disable it since Android 13 (and the older call is deprecated) | `BLUETOOTH_CONNECT` not needed to read the adapter state | No | opens Bluetooth settings | |
| Airplane mode | Read-only for apps since Android 4.2 | none | No | opens wireless / airplane settings | |
| Location | Cannot be switched by apps | none | No | opens Location settings | State read with `LocationManager.isLocationEnabled` (Android 9+) or the legacy setting. |
| Hotspot | No public API to read or switch it | none | No | opens wireless / tethering settings | Always shown as "settings". |
| Dark theme | Cannot be switched by an app | none | No | opens Display settings | State is Mote's own current UI mode, which follows the system unless Mote overrides it. |
| Alarm | Apps cannot read or toggle other apps' alarms | none | No | opens the clock app's alarm list (`ACTION_SHOW_ALARMS`) | Shows the clock icon only; no "next alarm" time. |

- **Refresh delay:** widgets redraw on tap, shortly after a tile opens a system screen (20 s and 120 s), at midnight and about every 30 minutes at best. A change made from the notification shade can therefore take a while to appear; tapping the widget refreshes it. A launcher or battery saver can delay updates.
- **Missing screens:** if a phone has no settings screen for a tile, Mote shows a short message instead of crashing.
- **Deliberate differences from the screenshots:** Volume 1 gets a "-" like Brightness 1; square and pill tiles show a small state line ("on", "off", "settings", "N/A") so a tile never pretends to know a state; Brightness shows "Tap to allow changes" until permission is granted. "Type 3" tiles are not in the screenshots and are not built. The icons are Mote's own drawings.
- **Dark theme, hotspot and mobile data** are the least reliable states; see the table.
- A deprecation warning for `Context.VIBRATOR_SERVICE` is kept for Android 8-11 compatibility.

## Clear glass panels (2026-12-26)
Widget panels are now see-through, like the original app on a real home screen. White text on a light or busy wallpaper can be hard to read. There is no per-widget choice of a dark panel yet.

## System font
Calendar, Quick Settings label and weather subtitle text use the phone's own system font, so the look (for example a slab serif) follows the device's font setting and differs between phones. Poppins is bundled for numbers and titles only.
## Fixed typography
Text stops growing beyond the default 4-cell launcher size; on very large widgets text looks smaller relative to the panel by design.
