# Build Report

## Result: NO REAL GRADLE BUILD WAS RUN, NO APK WAS PRODUCED. (Re-confirmed in the pre-build validation below.)
The authoring environment had no Android SDK, and Maven Central, Google Maven and the Gradle portal were blocked.

## Checks that did run
| Check | Result |
|---|---|
| Kotlin syntax (tree-sitter), 30 files | Pass |
| XML well-formedness, resources + manifest | Pass |
| Resource references (R.* and @refs) | Pass, 0 missing |
| Manifest component classes exist | Pass |
| kotlinc 2.0.21 against android-35 `android.jar`, 14 framework/service files with small stubs for androidx/media3 | Pass, 180 classes, 0 errors |
| Workflow YAML parse | Pass |
| Gradle wrapper generated and files present | Done (jar from Gradle 8.14.3, pointing at 8.10.2) |

## Not verified
- 16 files using Compose, Glance and the Media3 UI were only syntax-checked, not compiled: `core/design/*`, `MainActivity`, Dashboard, Settings, Monitor, Weather, Music, Wallpaper, Floating, Lock Studio and all widget files.
- Dependency resolution, R8/shrinking, lint, runtime behavior, APK size.
- The workflow itself has never executed.

Update this file after the first GitHub run.


## Glass widgets update (Phase 2A/2B)

Checks actually run in this environment:
- `CalendarMath` executed on the JVM: 20 checks passed (month grids, leap year, offsets, day-of-year, percentages).
- Kotlin syntax parse of all 36 source files: 0 problems.
- All XML parses; resource references (including fonts) resolve: 0 missing; manifest classes all exist.
- Partial compile (kotlinc against android.jar with stubs) of CalendarMath, GlassStore, GlassPaint, GlassDesigns, MoteLog: 0 errors. This caught and fixed one real bug.

NOT done: the Compose/Glance files (`GlassWidget.kt`, `GlassConfigActivity.kt`) are only syntax-checked. No Gradle build, no emulator, no device test. Treat compilation and rendering as unverified until the GitHub Actions build succeeds and the widgets are checked on a phone.


## Weather update (Phase 2C): what was actually run

| Check | Result |
|---|---|
| Kotlin syntax parse, 41 files | 0 problems |
| XML parse, resource references incl. fonts | 0 missing |
| Manifest classes | 0 missing |
| Widget config checks (9 glass providers: provider XML, configure activity, reconfigurable, update period, strings, labels, manifest receivers; only coarse location, no background/fine; network code only in WxData.kt; 11 fonts are TrueType and present) | 0 problems |
| Weather JVM tests (87 checks, real org.json): models, JSON cache round trip, parsing, null/missing/implausible values, error bodies, weather-code mapping for all 28 documented codes, C/F/mph/inch conversion, compass, UV categories, US AQI categories, AQI carry-over rule, freshness states, hourly/daily slicing, sun times, polar case, 12/24 h text | 87 passed |
| Calendar JVM tests | 20 passed |
| Partial compile against android.jar (framework-only files incl. WxData, WxDesigns, WxArt, WxRefreshActivity; Glance parts replaced by a one-class stand-in) | 0 errors, 143 classes |
| Design rendering through a Java2D stand-in for android.graphics, real fonts, 8 data scenarios (ok, no air data, stale+offline, no data, expired, all values missing, night rain, very long place name) | 156 images produced and inspected |

The inspection found and fixed three real defects: arrows missing from the bundled fonts (now drawn as shapes), a sun/moon icon contradicting stale data, and a text overlap in the Phase 2B "big day" calendar design.

**Not done:** no Gradle build, no emulator, no phone. `GlassWidget.kt` and `GlassConfigActivity.kt` (Compose/Glance) are syntax-checked only. The renders come from a stand-in, not Android's renderer. **No real Open-Meteo response could be fetched here (network blocked)**, so the parser was tested with fixtures written to the documented schema; the first real download on a phone is the true test of the request URLs and response fields. Location permission flow, geocoding, WorkManager scheduling and the tap actions are unexercised.

## Personalise and Productivity update (Phase 2D): what was actually run

| Check | Result |
|---|---|
| Kotlin syntax parse, 47 files | 0 problems |
| XML parse, resource references incl. fonts, manifest classes | 0 missing |
| Config checks for all 18 glass providers (9 new: PersonalConfigActivity, update period 0, strings, labels), editor and FileProvider manifest entries (exported flags, cache-only paths), no storage / camera / contacts / exact-alarm permission added, no network or background work in the personal files, habit action wired, midnight refresh covers every kind | 0 problems |
| Phase 2D JVM tests (150 checks, real org.json): URL rules, QR payloads and capacity, countdown and leap-year maths, year progress, habit streaks (month, year and leap-day boundaries, restarts), text plates, card and bookmark validation, JSON persistence incl. file round trip, damaged data and limits | 150 passed |
| QR encoder against independent readers: every version 1-40 at every error-correction level filled to capacity, plus URL, Unicode, Wi-Fi, mail, phone and 60 random payloads (244 symbols) | **ZXing-C++ read 244/244**. OpenCV read 184/244; it is known to miss dense symbols, so this is informational only |
| The QR widget pictures as rendered (dark and standard looks, URL and Wi-Fi) read by ZXing-C++ | 4/4 |
| Weather tests / calendar tests (regression) | 87 passed / 20 passed |
| Partial compile against android.jar incl. the new store, designs, models, QR and export files | 0 errors, 210 classes |
| Design rendering through the Java2D stand-in (40 Phase 2D images incl. empty, long-text, today/past and done/not-done states; 156 weather/calendar images re-rendered) | produced and inspected |

The inspection found and fixed two defects: the "+N more" label overlapped the Bookmarks title, and the QR modules showed hairline seams (now one path).

**Not done:** no Gradle build, no APK, no emulator, no phone. Persistence was tested through the JSON layer and a file write/read, not through Android's DataStore. The Compose editor, Glance wiring, photo picker, save/share flows and FileProvider are unexercised. The preview images use made-up names and events and a stand-in renderer, not Android's text engine.

## Health and Bluetooth update (Phase 2E-1): what was actually run

| Check | Result |
|---|---|
| Kotlin syntax parse, 53 files | 0 problems |
| XML parse, resource references, manifest classes | 0 missing |
| Config checks, 23 glass providers (new: SensorConfigActivity as configure activity, update period 0 or 30 min, water never polls); permissions limited to ACTIVITY_RECOGNITION, BLUETOOTH_CONNECT, BLUETOOTH (maxSdk 30); no scan / fine-location / admin permission; uses-feature required=false; Bluetooth receiver filters; no network, reflection, hidden API, foreground service, wake lock or periodic work in the new files; step reader one-shot with timeout and unregister; only the public Battery Service (0x180F / 0x2A19), `TRANSPORT_LE`, GATT closed; exactly one worker; midnight refresh covers every kind | 0 problems |
| Phase 2E-1 JVM tests (76 checks): step baseline, day change and reboot, water add / undo / clamp / rollover, percent / remaining / formatting, dot counts, persistence incl. damaged data, battery byte parsing (0-100 only), cache age and 15-minute throttle | 76 passed |
| Regression: weather / calendar / Phase 2D | 87 / 20 / 150 passed; QR ZXing 244/244; QR widget pictures 4/4 |
| Partial compile against android.jar incl. the new health / Bluetooth data and design files (sensor, Bluetooth, GATT calls checked against the Android 35 API) | 0 errors, 256 classes (one deprecation warning for the pre-Android-13 characteristic read) |
| Design rendering through the Java2D stand-in: 99 new images (steps 7 states, water 4, Bluetooth 8 states x 6 designs) plus 196 regression images | produced and inspected |

The inspection found and fixed: dot grid cut off at the bottom and its label overlapping five-digit counts, a clipped drop in Water 2, earbud stems overlapping the text, overlapping buds in the volume and arc designs, and the "no Bluetooth" text running into the volume bar.

**Not done:** no Gradle build, no APK, no emulator, no phone. The Compose editor (`SensorConfigActivity`), the Glance wiring, `GlassDoAction`, the receiver and permission flows are only syntax-checked. Sensor, GATT, WorkManager and DataStore behaviour is untested. Preview images use made-up values and a stand-in renderer.

## Quick Settings update (Phase 2E-2): what was actually run

**Still no Gradle build, no APK, no emulator, no phone.** Nothing here proves any Quick Settings control works on a device.

| Check | Result |
|---|---|
| Static checks (`verify.py`: Kotlin syntax, XML, resources, manifest, Quick Settings rules) | 58 Kotlin files, 0 syntax problems, 0 config problems in every section |
| JVM tests: weather / calendar / personal / health | 87 / all / 150 / 76 passed (regression) |
| JVM test: Quick Settings (planner, math, catalog, zones for every design, SDK 26-35 matrix, permission on/off) | 5,408 checks, 0 failed |
| QR encoder vs ZXing-C++ | 244 / 244 |
| Partial compile against `android.jar` with stubs (non-Compose files incl. Qs*) | 297 classes, 0 errors; deprecation warnings only |
| Design renders through a Java2D stand-in | 156 + 40 + 99 + 198 images; contact sheets inspected, overlap and clipping defects found and fixed this phase (Data icon, Volume 100% label, N/A text) |
| Compose / Glance code (`QsConfigActivity`, `GlassWidget.kt`) | syntax-checked only, not compiled |

A parser false positive in the syntax checker made me move the refresh worker into its own file (`QsWorker.kt`); behaviour is unchanged.

**Not verified:** real state reads, permission flows, settings screens and panels, ringer/DND behaviour, torch callback timing, delayed refresh, widget updates, config persistence on a phone, and anything about different OEMs. `QsConfigActivity` preview uses made-up numbers drawn by a stand-in renderer, not Android.

## Pre-build validation (after Phase 2E-2): what was actually done

**Build result: not built. No Gradle run, no APK, no device test.** This session has no Android SDK, and services.gradle.org, dl.google.com and Maven Central are blocked by the network policy, so Gradle cannot even download itself or the Android Gradle Plugin. The complete build is therefore delegated to the GitHub Actions workflow, which has not been run either. Whether it succeeds is **unknown**.

| Item | Result |
|---|---|
| ZIP review | All 58 Kotlin files, 41 provider/config XML files, resources, fonts, manifest, `QsWorker.kt`, workflow, wrapper, all docs, `reports/` and `tools/verify/` are present. |
| Original 10 widgets | Clock, Battery, CPU, RAM, Storage, Network, Music, Weather, Calendar, System Monitor receivers and provider XMLs unchanged and registered in the manifest. |
| Earlier phases | 29 glass kinds registered (calendar/clock, weather, personal, health, Bluetooth, Quick Settings). All earlier JVM suites re-run and unchanged: weather 87, calendar, personal 150, health 76, QR 244/244. |
| Gradle config | Gradle 8.10.2 wrapper, AGP 8.7.3, Kotlin 2.0.21 + compose plugin, JDK 17, compileSdk/targetSdk 35, minSdk 26. Version catalog, repositories (google, mavenCentral) and 12 dependencies read and consistent. **Version compatibility is from my knowledge of those releases, not from a resolved build.** |
| Wrapper jar | The jar was generated by Gradle itself (`gradle wrapper`, reproduced byte-for-byte here: SHA-256 `7d3a4ac4...e99f66902da64df296172`, not hand-made). I could not check it against Gradle's published list because those hosts are blocked. If the workflow's wrapper validation rejects it, the workflow now falls back to Gradle 8.10.2 installed by `setup-gradle`. |
| Duplicates | No duplicate top-level classes or functions, no duplicate permissions, manifest components or resource names. |
| Imports / references | Every `com.mote.app` import resolves (BuildConfig is generated); every R reference in the static check resolves; 0 missing resource references. |
| **Defect found and fixed** | `QsConfigActivity.kt` used `this@SensorConfigActivity` in five places (copy-paste), which would have failed compilation. The earlier syntax-only check could not see it. A new `this@label` check was added to `verify.py` and finds no more. |
| Still not compiled | Compose and Glance code (all `*ConfigActivity.kt`, `GlassWidget.kt`, `core/design`, the older feature screens) needs the real androidx libraries. I read `QsConfigActivity` against the real signatures in `core/design`; other uncompiled files may still hide errors of this kind. |

### Workflow changes
`.github/workflows/build-apk.yml`: wrapper validation no longer blocks the build (falls back to Gradle 8.10.2); Gradle version and toolchain are printed; the build log is saved and the first Kotlin / resource errors are written to the job summary; logs are uploaded as `build-reports` on failure. The debug APK step still fails if no APK file is found, so an APK is never reported without existing. Triggers, JDK 17, Android SDK setup, artifacts and optional signing are unchanged.

### What I need from you
Run the workflow and send me the failing step's text if it is red. Expect that a first build of this much uncompiled Compose/Glance code may fail; I will fix errors without removing features.

## Real GitHub Actions build (2026-12-26) — Gradle build SUCCEEDED, APK produced

Repository `jishanmoin/Mote`, branch `main`, workflow "Build Mote APK", run 51917856359 (commit 73056d5).

- `./gradlew`-equivalent build **assembleDebug: BUILD SUCCESSFUL (2m 45s)** and **assembleRelease: BUILD SUCCESSFUL (2m 59s)**, including Kotlin compilation of all Compose/Glance code, resource linking, manifest merge and R8 for the release build.
- Artifacts actually produced: `Mote-debug-apk` (Mote-debug.apk, 14.9 MB) and `Mote-release-apk` (unsigned release, not installable until signed).
- The only compiler messages seen were deprecation warnings (e.g. `VIBRATOR_SERVICE`). The `this@SensorConfigActivity` fix from the pre-build review was in this build.
- Earlier runs failed only in "Set up Android SDK": run 1 (licenses not accepted by the setup-android action) and run 2 (the action asked sdkmanager for the retired `tools` package). The workflow now uses the runner's preinstalled SDK, writes the license files and installs platform 35, build-tools 35.0.0 and platform-tools. No app code was changed for those two failures.

**Still not done:** no device or emulator test. The APK being built does not show that any widget, permission flow or settings screen works on a phone. The 5,408 JVM checks and the renders remain the only behavioural evidence, and none of it ran on Android.

## Step C change (clear glass, solid lime ON tiles), 2026-12-26
Static checks 0 problems; weather 87, personal 150, health 76 and Quick Settings 5,408 JVM checks pass; QR 244/244; partial compile 297 classes; 493 stand-in renders produced. The GitHub Actions result for this change is recorded below once the run finishes. Device behaviour is not verified.

**GitHub Actions for the clear-glass / lime-tile change:** run 51981786310 (commit db8b64e) completed with **success**. Gradle debug and release builds finished and the debug APK artifact was produced. Still no device test.

## Step C2 (visual corrections) pre-build validation
Static checks 0 problems; weather 87; calendar all passed; personal 150; health 76; QR 244/244 (ZXing); partial compile 297 classes; stand-in renders 156 + 40 + 99 + 198 and multi-size renders; Quick Settings 5408/5408. These are not a Gradle build; the GitHub Actions result is recorded below once the run finishes.
Step C2 real GitHub Actions result: commit 9d9cbdd, run 52051879780 = success (assembleDebug and assembleRelease, artifacts uploaded). Still not device-tested.
