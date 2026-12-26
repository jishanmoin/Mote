import com.mote.app.features.glass.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Writes every test symbol as JSON lines; qr_decode.py decodes them with OpenCV (an independent reader). */
fun main(args: Array<String>) {
    val out = File(args[0]).printWriter()
    var n = 0
    fun emit(name: String, text: String, ecc: QrEcc, expectVersion: Int? = null) {
        val q = QrCode.encode(text, ecc) ?: error("no code for $name")
        if (expectVersion != null) check(q.version == expectVersion) { "$name: version ${q.version} != $expectVersion" }
        val rows = JSONArray()
        for (y in 0 until q.size) rows.put(buildString { for (x in 0 until q.size) append(if (q.get(x, y)) '1' else '0') })
        out.println(JSONObject().put("name", name).put("text", text).put("version", q.version).put("ecc", ecc.name).put("mask", q.mask).put("rows", rows).toString())
        n++
    }
    val rnd = java.util.Random(12345)
    fun ascii(len: Int) = String(CharArray(len) { (33 + rnd.nextInt(94)).toChar() })
    // every version at every ECC level, filled to the exact byte capacity (checks the tables, block layout, alignment, version info)
    for (ecc in QrEcc.values()) for (v in 1..40) {
        emit("full_v${v}_${ecc.name}", ascii(QrCode.capacityBytes(v, ecc)), ecc, v)
    }
    // typical payloads
    for (ecc in QrEcc.values()) {
        emit("url_$ecc", "https://example.com/path?query=1&b=two#frag", ecc)
        emit("short_$ecc", "A", ecc)
        emit("unicode_$ecc", "Caf\u00E9 \u00FCber \u65E5\u672C\u8A9E \uD83D\uDE00", ecc)
        emit("wifi_$ecc", "WIFI:T:WPA;S:My\\;Net;P:pass\\:word123;H:true;;", ecc)
        emit("mail_$ecc", "mailto:someone@example.com?subject=Hello%20there", ecc)
        emit("tel_$ecc", "tel:+911234567890", ecc)
    }
    // many random payloads of random length
    for (i in 0 until 60) emit("rand_$i", ascii(1 + rnd.nextInt(400)), QrEcc.values()[rnd.nextInt(4)])
    out.close()
    println("wrote $n symbols")
}
