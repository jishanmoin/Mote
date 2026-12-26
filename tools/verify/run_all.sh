#!/bin/bash
# Runs every check that is possible without an Android SDK. See BUILD_REPORT.md for what each covers.
export JAVA_TOOL_OPTIONS=""
K=/tmp/tools/kotlinc; M=/home/claude/Mote/app/src/main/java/com/mote/app; G=$M/features/glass
export JAVA_TOOL_OPTIONS=""
echo "== 1. static checks (syntax, XML, resources, manifest, glass/weather config)"; python3 -I /home/claude/gen/verify.py | tail -24
echo "== 2. JVM unit tests: weather models/parser/mapping/units/UV/AQI"
rm -rf /tmp/wxout; mkdir /tmp/wxout
$K/bin/kotlinc $G/WxModels.kt /home/claude/gen/tests/WxTest.kt -classpath /tmp/orgjson/classes -d /tmp/wxout 2>&1 | grep -v "^warning\|Picked up"
java -cp /tmp/wxout:/tmp/orgjson/classes:$K/lib/kotlin-stdlib.jar WxTestKt 2>&1 | grep -v "^Picked\|^ok" | tail -3
echo "== 3. JVM unit tests: calendar math"
rm -rf /tmp/calout; mkdir /tmp/calout
$K/bin/kotlinc $G/CalendarMath.kt /home/claude/gen/tests/CalTest.kt -d /tmp/calout 2>&1 | grep -v "^warning\|Picked up"
java -cp /tmp/calout:$K/lib/kotlin-stdlib.jar CalTestKt 2>&1 | grep -v "^Picked\|^ok" | tail -3
echo "== 3b. JVM unit tests: Phase 2D logic (QR payloads, countdown, leap years, streaks, year progress, URL validation, persistence)"
rm -rf /tmp/pout; mkdir /tmp/pout
$K/bin/kotlinc $G/QrCode.kt $G/PersonalModels.kt $G/CalendarMath.kt /home/claude/gen/tests/PersonalTest.kt -classpath /tmp/orgjson/classes -d /tmp/pout 2>&1 | grep -v "warning\|Picked up\|\^\|Locale(\"tr\")"
java -cp /tmp/pout:/tmp/orgjson/classes:$K/lib/kotlin-stdlib.jar PersonalTestKt 2>&1 | grep -v "^Picked\|^ok" | tail -3
echo "== 3d. JVM unit tests: Phase 2E-1 logic (steps, water, Bluetooth battery parsing and cache, formatting, persistence)"
rm -rf /tmp/hout; mkdir /tmp/hout
$K/bin/kotlinc $G/HealthModels.kt /home/claude/gen/tests/HealthTest.kt -classpath /tmp/orgjson/classes -d /tmp/hout 2>&1 | grep -v "warning\|Picked up"
java -cp /tmp/hout:/tmp/orgjson/classes:$K/lib/kotlin-stdlib.jar HealthTestKt 2>&1 | grep -v "^Picked\|^ok" | tail -3
echo "== 3c. QR encoder vs independent decoders (every version x every ECC level, plus typical payloads)"
rm -rf /tmp/qrout; mkdir /tmp/qrout
$K/bin/kotlinc $G/QrCode.kt /home/claude/gen/tests/QrDump.kt -classpath /tmp/orgjson/classes -d /tmp/qrout 2>&1 | grep -v "warning\|Picked up"
java -cp /tmp/qrout:/tmp/orgjson/classes:$K/lib/kotlin-stdlib.jar QrDumpKt /tmp/qr_cases.jsonl 2>&1 | grep -v Picked
python3 -I /home/claude/gen/tests/qr_decode.py /tmp/qr_cases.jsonl
echo "== 4. partial compile against android.jar (non-Compose/Glance files)"
rm -rf /tmp/gout; mkdir /tmp/gout
cd $M && $K/bin/kotlinc core/common/Common.kt features/glass/CalendarMath.kt features/glass/GlassStore.kt features/glass/GlassPaint.kt features/glass/GlassDesigns.kt features/glass/WxModels.kt features/glass/WxData.kt features/glass/WxArt.kt features/glass/WxDesigns.kt features/glass/WxRefreshActivity.kt features/glass/QrCode.kt features/glass/PersonalModels.kt features/glass/PersonalStore.kt features/glass/PersonalDesigns.kt features/glass/QrExport.kt features/glass/HealthModels.kt features/glass/HealthData.kt features/glass/HealthDesigns.kt features/glass/BtData.kt features/glass/BtDesigns.kt features/glass/QsModels.kt features/glass/QsData.kt features/glass/QsWorker.kt features/glass/QsDesigns.kt /home/claude/gen/stubs/*.kt /home/claude/gen/stubs_wx_only/GlassKindStub.kt -classpath /tmp/tools/android35.jar:$K/lib/kotlinx-coroutines-core-jvm.jar -d /tmp/gout 2>&1 | grep -v "^warning\|Picked up"
echo "classes: $(find /tmp/gout -name '*.class' | wc -l)"
echo "== 5. design rendering through a Java2D stand-in (156 images)"
bash /tmp/rr.sh 2>&1 | tail -2
echo "== 6. Phase 2D designs rendered through the stand-in (40 images) and the QR widget pictures decoded"
bash /tmp/rp.sh 2>&1 | tail -2
python3 -I /home/claude/gen/tests/qr_render_check.py /tmp/pimg
echo "== 7. Phase 2E-1 designs (steps, water, Bluetooth in every state) rendered through the stand-in (99 images)"
bash /tmp/rh.sh 2>&1 | tail -2
echo "== 7b. Phase 2E-2 designs (Quick Settings in every state) rendered through the stand-in (198 images)"
bash /tmp/rq.sh 2>&1 | tail -2
echo "== 8. JVM unit tests: Phase 2E-2 logic (Quick Settings planner, math, catalog, designs/zones, SDK matrix)"
rm -rf /tmp/qout; mkdir /tmp/qout
KC=/tmp/gout:/tmp/shim:/tmp/orgjson/classes:/tmp/tools/android35.jar:$K/lib/kotlinx-coroutines-core-jvm.jar
$K/bin/kotlinc /home/claude/gen/tests/QsTest.kt -classpath $KC -d /tmp/qout 2>&1 | grep -v "warning\|Picked up\|\^"
java -cp /tmp/qout:$KC:$K/lib/kotlin-stdlib.jar QsTestKt 2>&1 | grep -v "^Picked\|^ok" | tail -3
