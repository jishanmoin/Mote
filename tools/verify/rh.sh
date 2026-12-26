export JAVA_TOOL_OPTIONS=""
cd /home/claude/gen/render
G=/home/claude/Mote/app/src/main/java/com/mote/app/features/glass
rm -rf /tmp/shim; mkdir /tmp/shim; javac -d /tmp/shim $(find shim -name '*.java') 2>&1 | grep -v "^Note\|Picked"
CP=/tmp/shim:/tmp/orgjson/classes:/tmp/tools/android35.jar:/tmp/tools/kotlinc/lib/kotlinx-coroutines-core-jvm.jar
DS=$(grep -l "package androidx.datastore" /home/claude/gen/stubs/*.kt | tr '\n' ' ')
rm -rf /tmp/rendh /tmp/himg; mkdir /tmp/rendh
/tmp/tools/kotlinc/bin/kotlinc $G/CalendarMath.kt $G/GlassStore.kt $G/GlassPaint.kt $G/GlassDesigns.kt $G/WxModels.kt $G/WxArt.kt $G/WxDesigns.kt $G/QrCode.kt $G/PersonalModels.kt $G/PersonalDesigns.kt $G/HealthModels.kt $G/HealthDesigns.kt $G/BtDesigns.kt $G/QsModels.kt $G/QsDesigns.kt /home/claude/gen/stubs_wx_only/GlassKindStub.kt stubs/*.kt $DS RenderH.kt -classpath $CP -d /tmp/rendh 2>&1 | grep -v "^warning\|Picked up"
java -Djava.awt.headless=true -cp /tmp/rendh:/tmp/shim:/tmp/orgjson/classes:/tmp/tools/kotlinc/lib/kotlin-stdlib.jar:/tmp/tools/kotlinc/lib/kotlinx-coroutines-core-jvm.jar RenderHKt /tmp/himg 2>&1 | grep -v "^Picked"
