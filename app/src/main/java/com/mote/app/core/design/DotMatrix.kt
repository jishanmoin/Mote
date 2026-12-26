package com.mote.app.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/** 5x7 dot-matrix glyph table. Rows are separated by '/', '1' is a lit dot. */
object DotFont {
    const val ROWS = 7

    private val raw: Map<Char, String> = mapOf(
        'A' to "01110/10001/10001/11111/10001/10001/10001",
        'B' to "11110/10001/10001/11110/10001/10001/11110",
        'C' to "01110/10001/10000/10000/10000/10001/01110",
        'D' to "11110/10001/10001/10001/10001/10001/11110",
        'E' to "11111/10000/10000/11110/10000/10000/11111",
        'F' to "11111/10000/10000/11110/10000/10000/10000",
        'G' to "01110/10001/10000/10111/10001/10001/01111",
        'H' to "10001/10001/10001/11111/10001/10001/10001",
        'I' to "01110/00100/00100/00100/00100/00100/01110",
        'J' to "00111/00010/00010/00010/00010/10010/01100",
        'K' to "10001/10010/10100/11000/10100/10010/10001",
        'L' to "10000/10000/10000/10000/10000/10000/11111",
        'M' to "10001/11011/10101/10101/10001/10001/10001",
        'N' to "10001/11001/10101/10011/10001/10001/10001",
        'O' to "01110/10001/10001/10001/10001/10001/01110",
        'P' to "11110/10001/10001/11110/10000/10000/10000",
        'Q' to "01110/10001/10001/10001/10101/10010/01101",
        'R' to "11110/10001/10001/11110/10100/10010/10001",
        'S' to "01111/10000/10000/01110/00001/00001/11110",
        'T' to "11111/00100/00100/00100/00100/00100/00100",
        'U' to "10001/10001/10001/10001/10001/10001/01110",
        'V' to "10001/10001/10001/10001/10001/01010/00100",
        'W' to "10001/10001/10001/10101/10101/11011/10001",
        'X' to "10001/10001/01010/00100/01010/10001/10001",
        'Y' to "10001/10001/01010/00100/00100/00100/00100",
        'Z' to "11111/00001/00010/00100/01000/10000/11111",
        '0' to "01110/10001/10011/10101/11001/10001/01110",
        '1' to "00100/01100/00100/00100/00100/00100/01110",
        '2' to "01110/10001/00001/00010/00100/01000/11111",
        '3' to "11110/00001/00001/01110/00001/00001/11110",
        '4' to "00010/00110/01010/10010/11111/00010/00010",
        '5' to "11111/10000/11110/00001/00001/10001/01110",
        '6' to "00110/01000/10000/11110/10001/10001/01110",
        '7' to "11111/00001/00010/00100/01000/01000/01000",
        '8' to "01110/10001/10001/01110/10001/10001/01110",
        '9' to "01110/10001/10001/01111/00001/00010/01100",
        ':' to "0/0/1/0/1/0/0",
        '.' to "0/0/0/0/0/0/1",
        ',' to "0/0/0/0/0/1/1",
        '-' to "00000/00000/00000/11111/00000/00000/00000",
        '+' to "00000/00100/00100/11111/00100/00100/00000",
        '%' to "11001/11010/00010/00100/01000/01011/10011",
        '/' to "00001/00010/00010/00100/01000/01000/10000",
        '\u00B0' to "01100/10010/10010/01100/00000/00000/00000",
        ' ' to "000/000/000/000/000/000/000",
        '?' to "01110/10001/00010/00100/00100/00000/00100"
    )

    private val cache = HashMap<Char, Array<BooleanArray>>()

    /** Returns [ROWS] rows; every row has the same width. */
    @Synchronized
    fun glyph(c: Char): Array<BooleanArray> {
        val key = if (raw.containsKey(c)) c else '?'
        return cache.getOrPut(key) {
            val rows = (raw[key] ?: raw.getValue('?')).split('/')
            Array(rows.size) { r -> BooleanArray(rows[r].length) { col -> rows[r][col] == '1' } }
        }
    }
}

/**
 * Text drawn as a grid of dots, in the spirit of dot-matrix displays. Unlit dots are drawn very
 * faintly so the grid stays visible. [dot] is the pitch of one grid cell.
 */
@Composable
fun DotMatrixText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalMoteStyle.current.onSurface,
    dot: Dp = 4.dp,
    showOff: Boolean = true
) {
    val upper = text.uppercase(Locale.ROOT)
    val glyphs = remember(upper) { upper.map { DotFont.glyph(it) } }
    val cols = glyphs.sumOf { it[0].size } + (glyphs.size - 1).coerceAtLeast(0)
    Canvas(modifier.size(dot * cols, dot * DotFont.ROWS)) {
        val cell = dot.toPx()
        val radius = cell * 0.36f
        val off = color.copy(alpha = 0.10f)
        var x0 = 0
        for ((index, g) in glyphs.withIndex()) {
            val width = g[0].size
            for (row in 0 until DotFont.ROWS) {
                for (col in 0 until width) {
                    val on = g[row][col]
                    if (on || showOff) {
                        drawCircle(
                            color = if (on) color else off,
                            radius = radius,
                            center = Offset((x0 + col + 0.5f) * cell, (row + 0.5f) * cell)
                        )
                    }
                }
                if (showOff && index < glyphs.size - 1) {
                    drawCircle(
                        color = off,
                        radius = radius,
                        center = Offset((x0 + width + 0.5f) * cell, (row + 0.5f) * cell)
                    )
                }
            }
            x0 += width + 1
        }
    }
}
