import android.content.Context
import com.mote.app.features.glass.*
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import javax.imageio.ImageIO

// Renders the Phase 2E-2 designs with the real design code through the Java2D stand-in.
// The states below are made-up preview values; they exist only in these test images.
fun main(args: Array<String>) {
    val out = File(args[0]); out.mkdirs()
    val ctx = Context()
    val today = LocalDate.of(2026, 12, 25)
    var n = 0
    fun draw(name: String, d: GlassDesign, v: QsView, w: Int, h: Int) {
        val bd = d as BitmapDesign
        val data = DesignData(today, 0, DayOfWeek.MONDAY, Locale.ENGLISH, bd.defaultColor, null, null, null, null, v)
        val bmp = GlassRender.render(ctx, w, h, 2.75f, bd.vw, bd.vh) { sc -> bd.draw(sc, data) }!!
        ImageIO.write(bmp.img, "png", File(out, "$name.png")); n++
    }
    fun st(s: QsState) = QsFn.values().associateWith { s }
    val base = QsView(st(QsState.ON), Ringer.NORMAL, 68, 68, false, true, true)
    for ((state, label) in listOf(QsState.ON to "on", QsState.OFF to "off", QsState.UNKNOWN to "unk", QsState.UNAVAILABLE to "na")) {
        val v = base.copy(states = st(state))
        for (d in QsDesigns.tilesWide) draw("${d.id}_$label", d, v, 600, 272)
        for (d in QsDesigns.tilesSquare) draw("${d.id}_$label", d, v, 440, 440)
        for (d in QsDesigns.tilesPill) draw("${d.id}_$label", d, v, 600, 272)
    }
    for (r in Ringer.values()) {
        val v = base.copy(ringer = r)
        draw("alert_1_${r.name}", QsDesigns.slidersWide[0], v, 600, 274)
        draw("alert_2_${r.name}", QsDesigns.slidersTall[0], v, 264, 576)
        draw("alert_3_${r.name}", QsDesigns.alertSquare[0], v, 440, 440)
        draw("alert_4_${r.name}", QsDesigns.alertSquare[1], v, 440, 440)
    }
    val none = base.copy(ringer = null)
    draw("alert_1_null", QsDesigns.slidersWide[0], none, 600, 274); draw("alert_2_null", QsDesigns.slidersTall[0], none, 264, 576)
    draw("alert_3_null", QsDesigns.alertSquare[0], none, 440, 440); draw("alert_4_null", QsDesigns.alertSquare[1], none, 440, 440)
    for ((lbl, pct) in listOf("0" to 0, "6" to 6, "30" to 30, "68" to 68, "100" to 100)) {
        val v = base.copy(volume = pct, brightness = pct)
        draw("volume_1_$lbl", QsDesigns.slidersWide[1], v, 600, 274); draw("volume_2_$lbl", QsDesigns.slidersTall[1], v, 264, 576)
        draw("brightness_1_$lbl", QsDesigns.slidersWide[2], v, 600, 274); draw("brightness_2_$lbl", QsDesigns.slidersTall[2], v, 264, 576)
    }
    val nul = base.copy(volume = null, brightness = null)
    draw("volume_1_null", QsDesigns.slidersWide[1], nul, 600, 274); draw("volume_2_null", QsDesigns.slidersTall[1], nul, 264, 576)
    draw("brightness_1_null", QsDesigns.slidersWide[2], nul, 600, 274); draw("brightness_2_null", QsDesigns.slidersTall[2], nul, 264, 576)
    val noperm = base.copy(canWriteSettings = false)
    draw("brightness_1_noperm", QsDesigns.slidersWide[2], noperm, 600, 274); draw("brightness_2_noperm", QsDesigns.slidersTall[2], noperm, 264, 576)
    println("rendered $n quick-settings designs")
}
