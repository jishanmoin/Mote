# Implementation Status

"Written" = source exists. Nothing here has been run on a device or built by Gradle (see BUILD_REPORT.md).

| Feature | Status |
|---|---|
| Three themes, live switch, light/dark | Written |
| Dashboard, navigation, Theme Manager, Settings | Written |
| Static wallpaper (home/lock/both) | Written |
| Live wallpaper: image, GIF, video (MP4/WebM) | Written |
| Playlist and rotation | Written |
| Experimental wallpapers: dust, grid | Written (labelled experimental) |
| Lock Studio | Lock wallpaper real; clock/date/weather/battery are PREVIEW ONLY, labelled |
| 10 Glance widgets + config | Written |
| Floating widgets | Written |
| System monitor | Written; CPU/GPU show N/A when unreadable |
| Music (MediaSession) | Written |
| Weather (Open-Meteo, optional) | Written |
| Adaptive icon (original) | Done |
| Workflow | Written, YAML-validated, never run |


## Glass widgets (Phase 2A/2B: shared design system, Calendar, Clock)

Package `features/glass`, independent of the original ten widgets (untouched).

| Widget provider | Designs | Status |
|---|---|---|
| Calendar - square | 8 (big day, compact month, arrow month, text art, header tab, rings, month %, year %) | Written, **not built or device-tested** |
| Calendar - wide | year dots + live time, big month, time + analog clock | Written, not built or tested |
| Calendar - strip | week strip, weekday + week dots | Written, not built or tested |
| Clock - wide | 5 font styles (dot, block, bubble, geometric approximation, thin) | Written, not built or tested |
| Clock - tall | 2 condensed styles | Written, not built or tested |

Real behaviour: dates come from the device clock; clocks use the system `TextClock`/`AnalogClock` (no Mote background work); month arrows change a per-widget offset; one inexact alarm per day refreshes at midnight. No calendar events are read (no permission).

Deviations from the screenshots: the geometric clock is a font approximation (no orange dots); month dot designs show the real number of days in the month instead of a fixed 35 cells.



## Glass widgets, Phase 2C: Weather

Four providers, 18 designs, all drawn from cached real Open-Meteo data (no demo values).

| Provider | Designs | Status |
|---|---|---|
| Weather - wide | forecast 6 (temp, humidity, wind, AQI, UV, place, date, live time), forecast 2 (4 days), forecast 3 (hourly), forecast 4 (6 days), weather 3 | Written, **not built or device-tested**; rendered through a stand-in |
| Weather - bar | bar (temperature, condition, low/high) | same |
| Weather - square | UV 3, air quality 3, weather 5, weather 1, city + 4-day list, big picture, air quality 2, UV 2 | same |
| Weather - compact | air quality, UV, sunrise, sunset | same |

Data: current temperature, feels-like, condition, humidity, wind speed and direction, precipitation, hourly forecast (3-hour steps), daily high/low and condition, sunrise/sunset, UV index, US AQI. Location: a searched city, or "My location" (approximate, foreground only). Cache per place; one download every 3 hours (network + battery-not-low), plus one on tap. Widgets never use the network. Last update time is drawn on every design except the four compact ones, which show it once the data is old or the last refresh failed.

Choices to know about: the weather-1 progress bar shows where the temperature sits between today's low and high (the reference screenshot does not say what its bar means); the hourly designs step three hours; the 4-day designs start tomorrow, the 6-day design starts today; units are Celsius + km/h or Fahrenheit + mph per widget.

Incomplete / not started at the end of Phase 2C: Personalise, Productivity (done in Phase 2D below), Health, Quick Settings, Social, Bluetooth, Games.

## Glass widgets, Phase 2D: Personalise and Productivity

Nine providers, 11 designs. All data is typed in by the person and stored on the phone; no network access, no new permission. Written, **not built or device-tested**; designs rendered through a stand-in and the logic run on a JVM.

| Provider | Designs | What is real |
|---|---|---|
| Personal card (4x1) | card 1 | Name, description, optional photo (system photo picker, shrunk and rounded, kept in app storage), up to 3 round buttons that open a web page, email composer or dialler. Edited and saved in the editor; reopened by tapping the card background. |
| Countdown (2x2) | birthday, anniversary (with bar) | Custom event name and date; days remaining from the device date; yearly or one-time; moves on at midnight; "today" and "days ago" states. |
| Event countdown (2x2) | vertical-bar design | Same events; the bar fills as the date approaches. |
| Text plate - wide / square | one each | Your own text (up to 3 lines of 20 characters, shown in capitals); the text scales when the widget is resized; edit by tapping. |
| Habit streak (4x2) | week row | Habits are created, renamed and deleted in the editor; the round check button on the widget ticks today off (tap again to undo); the last 14 days can be corrected in the editor. Streak = consecutive days ending today (or yesterday while today is still open). History survives restarts. |
| Year progress (4x1) | bar | Day of year / 365 or 366, percentage to one decimal, leap years handled; tap opens the calendar app. |
| QR code (2x2) | dark (as in the reference), standard (dark on white) | A real QR code made by Mote's own encoder from text, web link, email, phone number or Wi-Fi details; invalid or too-long input is refused; save the PNG (system file picker) or share it. No static image. |
| Bookmarks (2x2) | list | Add, edit, delete, reorder and open bookmarks; only http/https links are accepted; first four shown; empty state. |

Refresh: no polling (`updatePeriodMillis` 0). Widgets redraw at midnight (the existing single inexact daily alarm), after boot / time / time-zone change, on every edit, and on a habit tick.

Choices to know about are listed in KNOWN_LIMITATIONS.md (Phase 2D section): the habit row shows all seven weekdays, the event-bar meaning, bookmarks and personal card 2/4 being only partly visible in the references, and the leap-day convention.

Incomplete / not started: see the Phase 2E-1 section below (Quick Settings, Social, Games).

## Glass widgets, Phase 2E-1: Health and Bluetooth

Five providers, 15 designs. Written, **not built or device-tested**. Logic run on a JVM, designs rendered through a stand-in, the sensor / Bluetooth / permission / Glance code compiled only in part (see BUILD_REPORT.md).

| Provider | Designs | What is real |
|---|---|---|
| Steps (compact, 4x1) | Pedometer 2 (runner icon + bar) | Today's steps from the phone's step counter (`TYPE_STEP_COUNTER`), read once per refresh; progress bar to your goal (default 10,000, editable). |
| Steps (square) | segmented, block, dots (30), goal ("N remains") | Same data. |
| Water (square) | Water 1, Water Reminder 2, dots | A log you keep yourself: tapping the widget adds one serving (default 250 ml). Undo, exact total, goal and serving size are in the editor. Nothing is measured. |
| Water (compact) | Water Reminder 3 | Same log. |
| Bluetooth buds (square) | Buds 2, Buds 7 with volume, Buds 5 (ring), Buds 4 (arc), battery bar, case | Real connection state, adapter off / absent states, name of the connected audio device. Battery only when the device exposes the standard BLE Battery Service; otherwise **N/A**. The volume design really changes media volume (top half up, bottom half down). Tap: refresh, or open Bluetooth settings when nothing is connected. |

Unavailable data is drawn as unavailable (no sensor, permission missing, no first reading yet, Bluetooth off or absent), never as a number.

Permissions: `ACTIVITY_RECOGNITION` (steps, asked in the editor), `BLUETOOTH_CONNECT` (Android 12+, device name and battery, asked in the editor), legacy `BLUETOOTH` with `maxSdkVersion=30`. No scan, location, foreground service or wake lock.

Refresh: steps and Bluetooth providers 30 minutes (`updatePeriodMillis`, system-throttled), water 0; midnight alarm (existing); tap; Bluetooth connect/disconnect broadcasts as a redraw trigger; one one-shot WorkManager job for a Bluetooth battery read (throttled to once per 15 minutes).

Not implemented: per-earbud and charging-case battery (no public Android API; vendor protocols are undocumented), water reminders / notifications (not shown in the references).

Incomplete / not started at the end of 2E-1: Quick Settings (now Phase 2E-2 below), Social, Games.

## Glass widgets, Phase 2E-2: Quick Settings

Six providers, 47 designs (8 slider/alert designs plus 13 functions in each of three tile shapes). Written, **not built or device-tested**. Pure logic run on a JVM (5,408 checks), designs rendered through a stand-in (198 images), framework code compiled only in part.

| Provider | Designs | What a tap does |
|---|---|---|
| Slider wide | Alert Slider 1, Volume Control 1, Brightness Control 1 | Alert: sets ringer mode. Volume: music volume -/+ (no permission). Brightness: -/+ 10 points (needs "Modify system settings"). |
| Slider tall | Alert Slider 2, Volume 2, Brightness 2 | Same. |
| Alert square | Alert Slider 3, Alert Slider 4 | Cycles / sets sound, vibrate, silent. |
| Tile wide / square / pill | Wi-Fi, Airplane, Alarm, Bluetooth, Dark, Data, Do Not Disturb, Hotspot, Location, Rotate, Sound, Torch, Vibrate | See the per-control table in KNOWN_LIMITATIONS.md. |

State is read from the phone each time a widget redraws. A state Android does not let Mote read is shown as "settings" (tap opens the screen) or "N/A" (not on this phone), never as on/off. Direct control: torch, auto-rotate, Do Not Disturb, ringer mode, volume, brightness (the last three with the stated permission). Everything else opens the matching system screen.

Permissions added: `ACCESS_WIFI_STATE` (normal), `WRITE_SETTINGS` and `ACCESS_NOTIFICATION_POLICY` (both granted by the user on a system page, requested only when a tile needs them). Not requested: phone state, location, Wi-Fi/Bluetooth control, accessibility.

Refresh: on tap; after a tile opens a system screen, two one-shot refreshes (20 s and 120 s); midnight alarm; 30-minute `updatePeriodMillis` (system-throttled). No service, no periodic work, no polling.

Not implemented: "Type 3" tiles (not in the screenshots). Deliberate additions: a "-" on Volume 1; a state line on square and pill tiles; a "Tap to allow changes" hint on Brightness.

Incomplete / not started: Social, Games.

## Build status (pre-build validation after Phase 2E-2)

- **Gradle build: not run. APK: not produced. Device test: not done.** The environment has no Android SDK and blocks Gradle and Maven hosts; the GitHub Actions workflow is prepared to do the full build but has not been run.
- Validated by inspection and scripts: ZIP completeness, original 10 widgets, 29 glass kinds, wrapper and Gradle configuration, no duplicates, resources and manifest consistent.
- One compile defect was found and fixed in `QsConfigActivity.kt` (wrong class label). Compose/Glance files remain uncompiled, so further compile errors are possible.
- Nothing was removed or weakened to make a build pass.
- Incomplete / not started: Social, Games (waiting for the build to be confirmed).

## Build status update (2026-12-26)
- **GitHub Actions Gradle build succeeded** (debug and release, run 51917856359): a debug APK was produced. Details in BUILD_REPORT.md.
- **Device testing has not been done.** Behaviour on real phones (Android 15 and older, different makers) is unverified.
- Incomplete / not started: Social, Games.

## FEATURE FREEZE (2026-12-26)
- Baseline: commit with the successful Actions run 51917856359 (code identical at 73056d5; later commits are docs only). (A git tag could not be pushed from this session; use commit 73056d5.)
- Frozen: no new features. Social and Games are not started. Existing widgets and designs must not change except to fix a reported bug.
- Next step: device testing by the owner of the debug APK. Bug fixes will be limited to the affected functionality, re-checked with the existing tests and a fresh Actions build.

## Step C fix after reference home-screen screenshots (2026-12-26)
Your three screenshots of the original app's widgets running on your home screen showed two differences from Mote:
- **Panel:** the real glass panel is almost see-through. Measured against the plain wallpaper, the panel adds only about 3-6 brightness levels (roughly a 5% white veil) plus a thin light border. Mote drew a solid dark card. Every Mote glass widget now uses clear glass (white 12% at the top fading to 5% at the bottom, same border).
- **ON toggle tiles:** the real ON tile (Dark, Data) is filled solid lime with black icon and text. Mote drew a dark card with lime icon and text. All three tile layouts now fill the whole tile lime when ON, with dark icon and text; the sub-text stays readable. OFF, unknown and N/A tiles are unchanged.
Not changed: the sliders, other widgets' content and layout. **Not checked on a device:** the new look is verified only through the stand-in renderer. Because the panel is clear, text on a busy wallpaper can be hard to read, as it is in the original.

## Visual corrections after the reference home-screen comparison (Step C2)
- **Fixed typography:** text is capped at about 0.87 dp per design unit (`GlassRender.TEXT_DP_PER_UNIT`). Geometry still scales with the widget; text no longer grows when a widget is enlarged and shrinks only when space is short (no clipping).
- **Weather bar:** condition is now uppercase, regular system font, smaller; the low/high line is smaller and dim; icon smaller; the "Updated hh:mm" line is removed from this bar only (other weather designs keep it; stale/offline state is still shown by the existing fallbacks).
- **Steps pill:** modest semibold number with thousands separator, small light dim "steps" label, thin progress bar, smaller runner icon.
- **Calendar:** Compact month and Month with arrows have `panel = false`: no glass fill and no border, the bitmap is transparent behind the grid.
- **Fonts:** new `GlassFonts.system` / `systemBold` (the phone's own system font) for calendar weekday labels and date numerals, Quick Settings tile labels and state lines, weather condition and low/high lines. Poppins stays for hero numbers and titles.
- Kept: clear glass panels, solid lime ON tiles. No functionality, permission or interaction changed.
- Not device-tested. Renders are Java2D stand-ins (the stand-in draws the system font as a generic sans).
