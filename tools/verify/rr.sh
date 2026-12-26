export JAVA_TOOL_OPTIONS=""
cd /home/claude/gen/render
G=/home/claude/Mote/app/src/main/java/com/mote/app/features/glass
CP=/tmp/shim:/tmp/orgjson/classes:/tmp/tools/android35.jar:/tmp/tools/kotlinc/lib/kotlinx-coroutines-core-jvm.jar
DS=$(grep -l "package androidx.datastore" /home/claude/gen/stubs/*.kt | tr '\n' ' ')
rm -rf /tmp/shim; mkdir /tmp/shim; javac -d /tmp/shim $(find shim -name "*.java") 2>&1 | grep -v "^Note\|Picked"
rm -rf /tmp/rend /tmp/rimg; mkdir /tmp/rend
/tmp/tools/kotlinc/bin/kotlinc $G/CalendarMath.kt $G/GlassStore.kt $G/GlassPaint.kt $G/GlassDesigns.kt $G/WxModels.kt $G/WxArt.kt $G/WxDesigns.kt $G/QrCode.kt $G/PersonalModels.kt $G/PersonalDesigns.kt $G/HealthModels.kt $G/HealthDesigns.kt $G/BtDesigns.kt $G/QsModels.kt $G/QsDesigns.kt /home/claude/gen/stubs_wx_only/GlassKindStub.kt stubs/*.kt $DS Render.kt -classpath $CP -d /tmp/rend 2>&1 | grep -v "^warning\|Picked up"
java -Djava.awt.headless=true -cp /tmp/rend:/tmp/shim:/tmp/orgjson/classes:/tmp/tools/kotlinc/lib/kotlin-stdlib.jar:/tmp/tools/kotlinc/lib/kotlinx-coroutines-core-jvm.jar RenderKt /tmp/rimg 2>&1 | grep -v "^Picked"
for s in ok stale none expired nulls night_rain longname ok_noair; do python3 -I /tmp/mksheet.py $s; done
