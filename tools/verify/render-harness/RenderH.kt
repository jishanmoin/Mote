import android.content.Context
import com.mote.app.features.glass.*
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import javax.imageio.ImageIO

// Renders the Phase 2E-1 designs with the REAL design code through the Java2D stand-in.
// Step counts, water amounts, device names and battery levels below are made-up preview values; they exist only in these test images.
fun main(args: Array<String>) {
    val out = File(args[0]); out.mkdirs()
    val ctx = Context()
    val today = LocalDate.of(2026, 12, 24)
    class Case(val name: String, val design: GlassDesign, val h: HealthView?, val b: BtView?, val w: Int, val ht: Int)
    val cases = ArrayList<Case>()
    val stepsViews = listOf(
        "mid" to HealthView(steps = 4321, stepGoal = 10000),
        "zero" to HealthView(steps = 0, stepGoal = 10000),
        "done" to HealthView(steps = 12840, stepGoal = 10000),
        "big" to HealthView(steps = 98765, stepGoal = 100000),
        "perm" to HealthView(stepsProblem = StepsProblem.NEEDS_PERMISSION),
        "nosensor" to HealthView(stepsProblem = StepsProblem.NO_SENSOR),
        "noreading" to HealthView(stepsProblem = StepsProblem.NO_READING)
    )
    for ((k, v) in stepsViews) {
        for (d in HealthDesigns.stepsPill) cases.add(Case("${d.id}_$k", d, v, null, 600, 276))
        for (d in HealthDesigns.stepsSquare) cases.add(Case("${d.id}_$k", d, v, null, 440, 440))
    }
    val waterViews = listOf(
        "half" to HealthView(waterMl = 1000, waterGoal = 2000),
        "zero" to HealthView(waterMl = 0, waterGoal = 2000),
        "done" to HealthView(waterMl = 2250, waterGoal = 2000),
        "odd" to HealthView(waterMl = 1250, waterGoal = 3000)
    )
    for ((k, v) in waterViews) {
        for (d in HealthDesigns.waterSquare) cases.add(Case("${d.id}_$k", d, v, null, 440, 440))
        for (d in HealthDesigns.waterPill) cases.add(Case("${d.id}_$k", d, v, null, 600, 276))
    }
    val btViews = listOf(
        "conn_batt" to BtView(true, "Pixel Buds Pro", true, 82, 0.6f),
        "conn_na" to BtView(true, "Headphones X", true, null, 0.3f),
        "conn_low" to BtView(true, "Pixel Buds Pro", true, 7, 1.0f),
        "conn_nameless" to BtView(true, null, true, null, 0f),
        "conn_long" to BtView(true, "A Very Long Bluetooth Speaker Name 2000", true, 55, 0.5f),
        "disc" to BtView(true, null, false, null, 0.5f),
        "off" to BtView(false, null, false, null, 0.5f),
        "nobt" to BtView(null, null, false, null, null)
    )
    for ((k, v) in btViews) for (d in BtDesigns.buds) cases.add(Case("${d.id}_$k", d, null, v, 440, 440))

    var n = 0
    for (c in cases) {
        val d = c.design as BitmapDesign
        val data = DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, d.defaultColor, null, null, c.h, c.b)
        val bmp = GlassRender.render(ctx, c.w, c.ht, 2.75f, d.vw, d.vh) { sc -> d.draw(sc, data) }!!
        ImageIO.write(bmp.img, "png", File(out, "${c.name}.png")); n++
        d.zones?.invoke(data)?.forEach { z -> check(z.rect.left >= 0 && z.rect.top >= 0 && z.rect.right <= d.vw && z.rect.bottom <= d.vh && z.rect.width() > 4 && z.rect.height() > 4) { "bad zone in ${c.name}" } }
    }
    println("rendered $n health/bluetooth designs")
}
