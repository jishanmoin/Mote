package com.mote.app.features.glass

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import com.mote.app.core.common.MoteLog
import java.io.ByteArrayOutputStream
import java.io.File

/** Turns a [QrCode] into a standard (dark on white, 4-module quiet zone) PNG for saving and sharing. */
object QrExport {
    fun bitmap(code: QrCode, targetPx: Int = 1024, quiet: Int = 4): Bitmap {
        val cells = code.size + 2 * quiet
        val cell = (targetPx / cells).coerceAtLeast(4)
        val side = cell * cells
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }
        for (y in 0 until code.size) for (x in 0 until code.size) {
            if (code.get(x, y)) {
                val l = ((x + quiet) * cell).toFloat()
                val t = ((y + quiet) * cell).toFloat()
                c.drawRect(l, t, l + cell, t + cell, p)
            }
        }
        return bmp
    }

    fun png(code: QrCode): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap(code).compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    /** A share-sheet intent for the image, or null if it could not be written. The file lives in the app's cache. */
    fun shareIntent(context: Context, code: QrCode): Intent? = try {
        val dir = File(context.cacheDir, "qr").apply { mkdirs() }
        val f = File(dir, "mote-qr.png")
        f.writeBytes(png(code))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "Share QR code"
        )
    } catch (e: Exception) {
        MoteLog.w("Could not prepare the QR image", e)
        null
    }
}
