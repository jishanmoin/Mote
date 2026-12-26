# Verification tools (not part of the app build)

These scripts run the checks that are possible without an Android SDK. They were written for the
sandbox the project was generated in: paths inside them (`/home/claude/...`, `/tmp/tools/...`) must be
adjusted to run elsewhere. They need `kotlinc`, a JDK, the real `org.json` sources (stleary/JSON-java)
and an `android.jar`.

- `verify.py`: Kotlin syntax parse, XML parse, resource references (including fonts), manifest classes, widget provider XML / manifest / strings / update intervals, permission rules, network access only in `WxData.kt`.
- `WxTest.kt`: weather models, API response parsing, null/missing values, weather codes, unit conversions, UV and AQI, freshness, sun times (fixtures follow the documented Open-Meteo schema; they are not captured responses).
- `CalTest.kt`: calendar maths.
- `render-harness/`: a Java2D stand-in for `android.graphics` that lets the real design code draw PNGs. It is a stand-in, so it shows layout and content but not exact Android text metrics.
- `PersonalTest.kt` (150 checks): Phase 2D logic: URL validation, QR payloads, countdown and leap-year maths, year progress, habit streaks, text plates, card and bookmark validation, JSON persistence (including a simulated restart and damaged data).
- `QrDump.kt` + `qr_decode.py`: writes QR symbols from Mote's own encoder (every version 1-40 at every error-correction level, plus typical payloads) and decodes them with ZXing-C++ (needs `pip install zxing-cpp opencv-python-headless numpy`). `qr_render_check.py` decodes the QR widget designs as rendered.
- `RenderP.kt`, `rp.sh`, `mksheetp.py`: render the Phase 2D designs through the stand-in and build contact sheets.
- `run_all.sh`: runs everything.

None of this replaces a Gradle build or a test on a phone.

Phase 2E-1 adds `HealthTest.kt` (76 checks, compile with `HealthModels.kt`), `RenderH.kt` + `rh.sh` (99 health / Bluetooth renders) and `mksheeth.py` (contact sheets). `run_all.sh` runs them as steps 3d and 7.

## Phase 2E-2 (Quick Settings) additions
- `QsTest.kt` (5408 JVM checks: planner, math, catalog, every design's zones, SDK 26/28/29/33/35 matrix), run as step 8 of `run_all.sh`.
- `render-harness/RenderQ.kt` + `rq.sh` render 198 Quick Settings pictures through the Java2D stand-in; `mksheetq.py` makes the contact sheets.
- `verify.py` has a Quick Settings section (kinds, manifest, permissions, no reflection/network/service/wake lock/PendingIntent, one non-periodic worker, guarded API-29 panels).
- `GlassKindStub.kt` and `stubs_wx.kt` are the compile stubs used by the partial compile.
