package com.mote.app.features.glass

/**
 * A QR code generator written for Mote (ISO/IEC 18004, byte mode, versions 1-40, all four error
 * correction levels). Pure Kotlin: no Android classes and no library, so it can be run and checked
 * on a plain JVM. The test in tools/verify decodes the generated symbols with an independent QR
 * reader to prove that they are real, scannable codes.
 */
enum class QrEcc(val formatBits: Int) {
    LOW(1), MEDIUM(0), QUARTILE(3), HIGH(2);

    val label: String get() = when (this) {
        LOW -> "Low (7%)"
        MEDIUM -> "Medium (15%)"
        QUARTILE -> "Quartile (25%)"
        HIGH -> "High (30%)"
    }
}

class QrCode private constructor(
    val version: Int,
    val ecc: QrEcc,
    val mask: Int,
    private val dark: BooleanArray
) {
    val size: Int = version * 4 + 17

    /** True for a dark module. Outside the symbol everything is light. */
    fun get(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size && dark[y * size + x]

    companion object {
        const val MIN_VERSION = 1
        const val MAX_VERSION = 40

        private val ECC_PER_BLOCK = arrayOf(
            // LOW
            intArrayOf(-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            // MEDIUM
            intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
            // QUARTILE
            intArrayOf(-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            // HIGH
            intArrayOf(-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30)
        )
        private val BLOCKS = arrayOf(
            intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
            intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
            intArrayOf(-1, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
            intArrayOf(-1, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81)
        )

        /** Modules available for data and error correction (everything except function patterns). */
        private fun rawModules(ver: Int): Int {
            var r = (16 * ver + 128) * ver + 64
            if (ver >= 2) {
                val n = ver / 7 + 2
                r -= (25 * n - 10) * n - 55
                if (ver >= 7) r -= 36
            }
            return r
        }

        private fun dataCodewords(ver: Int, ecc: QrEcc): Int =
            rawModules(ver) / 8 - ECC_PER_BLOCK[ecc.ordinal][ver] * BLOCKS[ecc.ordinal][ver]

        private fun countBits(ver: Int): Int = if (ver <= 9) 8 else 16

        /** Largest number of UTF-8 bytes that fits in [version] at [ecc]. */
        fun capacityBytes(version: Int, ecc: QrEcc): Int =
            ((dataCodewords(version, ecc) * 8 - 4 - countBits(version)) / 8).coerceAtLeast(0)

        /** Smallest version that holds [byteCount] bytes, or null when even version [maxVersion] is too small. */
        fun versionFor(byteCount: Int, ecc: QrEcc, maxVersion: Int = MAX_VERSION): Int? {
            for (v in MIN_VERSION..maxVersion.coerceAtMost(MAX_VERSION)) {
                if (capacityBytes(v, ecc) >= byteCount) return v
            }
            return null
        }

        /**
         * Encodes [text] (as UTF-8) and returns the symbol, or null when the text is empty or does
         * not fit in version [maxVersion].
         */
        fun encode(text: String, ecc: QrEcc = QrEcc.MEDIUM, maxVersion: Int = MAX_VERSION): QrCode? {
            val bytes = text.toByteArray(Charsets.UTF_8)
            if (bytes.isEmpty()) return null
            val ver = versionFor(bytes.size, ecc, maxVersion) ?: return null

            // ---- data bits: mode 0100 (bytes), character count, data, terminator, padding ----
            val bits = BitBuf()
            bits.put(0b0100, 4)
            bits.put(bytes.size, countBits(ver))
            for (b in bytes) bits.put(b.toInt() and 0xFF, 8)
            val capBits = dataCodewords(ver, ecc) * 8
            bits.put(0, minOf(4, capBits - bits.len))
            bits.put(0, (8 - bits.len % 8) % 8)
            var pad = 0xEC
            while (bits.len < capBits) {
                bits.put(pad, 8)
                pad = pad xor (0xEC xor 0x11)
            }
            val data = ByteArray(bits.len / 8) { i ->
                var v = 0
                for (k in 0 until 8) v = (v shl 1) or (if (bits.get(i * 8 + k)) 1 else 0)
                v.toByte()
            }
            return build(ver, ecc, addEccAndInterleave(data, ver, ecc))
        }

        // ---- Reed-Solomon over GF(256), polynomial 0x11D ----

        private fun gfMul(a: Int, b: Int): Int {
            var x = a
            var y = b
            var z = 0
            while (y != 0) {
                if (y and 1 != 0) z = z xor x
                x = x shl 1
                if (x and 0x100 != 0) x = x xor 0x11D
                y = y shr 1
            }
            return z
        }

        private fun generator(degree: Int): IntArray {
            val g = IntArray(degree)
            g[degree - 1] = 1
            var root = 1
            for (i in 0 until degree) {
                for (j in 0 until degree) {
                    g[j] = gfMul(g[j], root)
                    if (j + 1 < degree) g[j] = g[j] xor g[j + 1]
                }
                root = gfMul(root, 2)
            }
            return g
        }

        private fun remainder(block: ByteArray, gen: IntArray): IntArray {
            val r = IntArray(gen.size)
            for (b in block) {
                val f = (b.toInt() and 0xFF) xor r[0]
                for (i in 0 until r.size - 1) r[i] = r[i + 1]
                r[r.size - 1] = 0
                for (i in r.indices) r[i] = r[i] xor gfMul(gen[i], f)
            }
            return r
        }

        private fun addEccAndInterleave(data: ByteArray, ver: Int, ecc: QrEcc): ByteArray {
            val nBlocks = BLOCKS[ecc.ordinal][ver]
            val eccLen = ECC_PER_BLOCK[ecc.ordinal][ver]
            val raw = rawModules(ver) / 8
            val nShort = nBlocks - raw % nBlocks
            val shortLen = raw / nBlocks            // codewords per short block, data + ecc
            val gen = generator(eccLen)
            val dataBlocks = ArrayList<ByteArray>()
            val eccBlocks = ArrayList<IntArray>()
            var pos = 0
            for (i in 0 until nBlocks) {
                val len = shortLen - eccLen + (if (i < nShort) 0 else 1)
                val blk = data.copyOfRange(pos, pos + len)
                pos += len
                dataBlocks.add(blk)
                eccBlocks.add(remainder(blk, gen))
            }
            check(pos == data.size) { "data length mismatch" }
            val out = ArrayList<Byte>(raw)
            for (i in 0..(shortLen - eccLen)) {
                for (b in dataBlocks) if (i < b.size) out.add(b[i])
            }
            for (i in 0 until eccLen) for (e in eccBlocks) out.add(e[i].toByte())
            check(out.size == raw) { "codeword count mismatch" }
            return out.toByteArray()
        }

        // ---- matrix construction ----

        private fun build(ver: Int, ecc: QrEcc, codewords: ByteArray): QrCode {
            val size = ver * 4 + 17
            val m = BooleanArray(size * size)
            val fn = BooleanArray(size * size)
            fun setFn(x: Int, y: Int, d: Boolean) {
                m[y * size + x] = d
                fn[y * size + x] = true
            }

            // timing patterns
            for (i in 0 until size) {
                setFn(6, i, i % 2 == 0)
                setFn(i, 6, i % 2 == 0)
            }
            // finder patterns with separators
            fun finder(cx: Int, cy: Int) {
                for (dy in -4..4) for (dx in -4..4) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dist = maxOf(Math.abs(dx), Math.abs(dy))
                    setFn(x, y, dist != 2 && dist != 4)
                }
            }
            finder(3, 3); finder(size - 4, 3); finder(3, size - 4)
            // alignment patterns
            val pos = alignmentPositions(ver, size)
            for (i in pos.indices) for (j in pos.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == pos.size - 1) || (i == pos.size - 1 && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) {
                    setFn(pos[i] + dx, pos[j] + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
                }
            }
            // reserve format and version areas (real values are written below)
            drawFormat(::setFn, size, ecc, 0)
            drawVersion(::setFn, size, ver)

            // zig-zag placement of the codewords
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) {
                    for (j in 0..1) {
                        val x = right - j
                        val upward = ((right + 1) and 2) == 0
                        val y = if (upward) size - 1 - vert else vert
                        if (!fn[y * size + x] && i < codewords.size * 8) {
                            m[y * size + x] = ((codewords[i ushr 3].toInt() ushr (7 - (i and 7))) and 1) != 0
                            i++
                        }
                    }
                }
                right -= 2
            }
            check(i == codewords.size * 8) { "not all bits placed" }

            // pick the mask with the lowest penalty
            var bestMask = 0
            var bestPenalty = Int.MAX_VALUE
            for (mask in 0 until 8) {
                applyMask(m, fn, size, mask)
                drawFormat(::setFn, size, ecc, mask)
                val p = penalty(m, size)
                if (p < bestPenalty) { bestPenalty = p; bestMask = mask }
                applyMask(m, fn, size, mask) // XOR again = undo
            }
            applyMask(m, fn, size, bestMask)
            drawFormat(::setFn, size, ecc, bestMask)
            return QrCode(ver, ecc, bestMask, m)
        }

        private fun alignmentPositions(ver: Int, size: Int): IntArray {
            if (ver == 1) return IntArray(0)
            val n = ver / 7 + 2
            val step = if (ver == 32) 26 else (ver * 4 + n * 2 + 1) / (n * 2 - 2) * 2
            val r = IntArray(n)
            r[0] = 6
            var p = size - 7
            for (k in n - 1 downTo 1) {
                r[k] = p
                p -= step
            }
            return r
        }

        private fun drawFormat(setFn: (Int, Int, Boolean) -> Unit, size: Int, ecc: QrEcc, mask: Int) {
            val data = (ecc.formatBits shl 3) or mask
            var rem = data
            for (i in 0 until 10) rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
            val bits = ((data shl 10) or rem) xor 0x5412
            fun bit(i: Int) = ((bits ushr i) and 1) != 0
            for (i in 0..5) setFn(8, i, bit(i))
            setFn(8, 7, bit(6)); setFn(8, 8, bit(7)); setFn(7, 8, bit(8))
            for (i in 9..14) setFn(14 - i, 8, bit(i))
            for (i in 0..7) setFn(size - 1 - i, 8, bit(i))
            for (i in 8..14) setFn(8, size - 15 + i, bit(i))
            setFn(8, size - 8, true) // the always-dark module
        }

        private fun drawVersion(setFn: (Int, Int, Boolean) -> Unit, size: Int, ver: Int) {
            if (ver < 7) return
            var rem = ver
            for (i in 0 until 12) rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
            val bits = (ver shl 12) or rem
            for (i in 0 until 18) {
                val d = ((bits ushr i) and 1) != 0
                val a = size - 11 + i % 3
                val b = i / 3
                setFn(a, b, d)
                setFn(b, a, d)
            }
        }

        private fun applyMask(m: BooleanArray, fn: BooleanArray, size: Int, mask: Int) {
            for (y in 0 until size) for (x in 0 until size) {
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                val k = y * size + x
                if (invert && !fn[k]) m[k] = !m[k]
            }
        }

        private fun penalty(m: BooleanArray, size: Int): Int {
            var total = 0
            // rule 1 (runs) and rule 3 (finder-like), rows then columns
            for (pass in 0..1) {
                for (a in 0 until size) {
                    var run = 1
                    val sb = StringBuilder(size)
                    for (b in 0 until size) {
                        val cur = if (pass == 0) m[a * size + b] else m[b * size + a]
                        sb.append(if (cur) '1' else '0')
                        if (b > 0) {
                            val prev = if (pass == 0) m[a * size + b - 1] else m[(b - 1) * size + a]
                            if (cur == prev) {
                                run++
                                if (run == 5) total += 3 else if (run > 5) total += 1
                            } else run = 1
                        }
                    }
                    total += 40 * (countOccurrences(sb, "10111010000") + countOccurrences(sb, "00001011101"))
                }
            }
            // rule 2 (2x2 blocks)
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = m[y * size + x]
                if (c == m[y * size + x + 1] && c == m[(y + 1) * size + x] && c == m[(y + 1) * size + x + 1]) total += 3
            }
            // rule 4 (balance)
            var dark = 0
            for (v in m) if (v) dark++
            val all = size * size
            val k = (Math.abs(dark * 20 - all * 10) + all - 1) / all - 1
            total += k.coerceAtLeast(0) * 10
            return total
        }

        private fun countOccurrences(s: CharSequence, pat: String): Int {
            var n = 0
            var i = 0
            while (i + pat.length <= s.length) {
                var ok = true
                for (k in pat.indices) if (s[i + k] != pat[k]) { ok = false; break }
                if (ok) n++
                i++
            }
            return n
        }
    }

    private class BitBuf {
        private var bytes = ByteArray(64)
        var len = 0
            private set

        fun put(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                if (len / 8 >= bytes.size) bytes = bytes.copyOf(bytes.size * 2)
                if (((value ushr i) and 1) != 0) bytes[len / 8] = (bytes[len / 8].toInt() or (0x80 ushr (len % 8))).toByte()
                len++
            }
        }

        fun get(i: Int): Boolean = (bytes[i / 8].toInt() and (0x80 ushr (i % 8))) != 0
    }
}
