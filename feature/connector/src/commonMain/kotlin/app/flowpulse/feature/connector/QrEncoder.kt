package app.flowpulse.feature.connector

/**
 * Compact ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level L, Mask 0, Versions 2..10).
 * Pure Kotlin with zero external dependencies; supports pairing URLs up to 271 bytes.
 */
internal object QrEncoder {
    private data class VersionSpec(
        val version: Int,
        val totalDataCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val blocksGroup1: Int,
        val dataPerBlockGroup1: Int,
        val blocksGroup2: Int = 0,
        val dataPerBlockGroup2: Int = 0,
        val alignment: IntArray,
    )

    private val SPECS = listOf(
        VersionSpec(2, 34, 10, 1, 34, alignment = intArrayOf(6, 18)),
        VersionSpec(4, 80, 20, 1, 80, alignment = intArrayOf(6, 26)),
        VersionSpec(6, 136, 18, 2, 68, alignment = intArrayOf(6, 34)),
        VersionSpec(8, 194, 24, 2, 97, alignment = intArrayOf(6, 24, 42)),
        VersionSpec(10, 274, 18, 2, 68, 2, 69, alignment = intArrayOf(6, 28, 50)),
    )

    const val MAX_UTF8_BYTES: Int = 271

    fun encode(text: String): Array<BooleanArray> =
        requireNotNull(encodeOrNull(text)) { "QR payload exceeds $MAX_UTF8_BYTES UTF-8 bytes" }

    fun encodeOrNull(text: String): Array<BooleanArray>? {
        val utf8 = text.encodeToByteArray()
        val spec = SPECS.firstOrNull { spec ->
            val countBits = if (spec.version <= 9) 8 else 16
            4 + countBits + utf8.size * 8 <= spec.totalDataCodewords * 8
        } ?: return null

        val dataCodewords = buildDataCodewords(utf8, spec)
        val finalBytes = interleaveWithEcc(dataCodewords, spec)

        val size = spec.version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFunctionPatterns(modules, isFunction, spec, size)
        drawCodewords(modules, isFunction, finalBytes, size)
        applyMask0(modules, isFunction, size)
        drawFormatBits(modules, size) // ECC Level L (01) + Mask 0 (000) -> 0x77C4
        return modules
    }

    private fun buildDataCodewords(utf8: ByteArray, spec: VersionSpec): IntArray {
        val capacityBits = spec.totalDataCodewords * 8
        val bits = ArrayList<Int>(capacityBits)
        fun appendBits(value: Int, len: Int) {
            for (i in len - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        appendBits(0b0100, 4) // Byte mode
        appendBits(utf8.size, if (spec.version <= 9) 8 else 16)
        for (b in utf8) appendBits(b.toInt() and 0xff, 8)
        repeat(minOf(4, capacityBits - bits.size)) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val out = IntArray(spec.totalDataCodewords)
        val byteCount = bits.size / 8
        for (i in 0 until byteCount) {
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[i * 8 + b]
            out[i] = v
        }
        val pads = intArrayOf(0xEC, 0x11)
        for (i in byteCount until out.size) out[i] = pads[(i - byteCount) and 1]
        return out
    }

    private fun interleaveWithEcc(data: IntArray, spec: VersionSpec): IntArray {
        val gen = rsGeneratorPoly(spec.ecCodewordsPerBlock)
        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var offset = 0
        repeat(spec.blocksGroup1) {
            val block = data.copyOfRange(offset, offset + spec.dataPerBlockGroup1)
            offset += spec.dataPerBlockGroup1
            dataBlocks += block
            ecBlocks += rsRemainder(block, gen)
        }
        repeat(spec.blocksGroup2) {
            val block = data.copyOfRange(offset, offset + spec.dataPerBlockGroup2)
            offset += spec.dataPerBlockGroup2
            dataBlocks += block
            ecBlocks += rsRemainder(block, gen)
        }

        val maxDataLen = maxOf(spec.dataPerBlockGroup1, spec.dataPerBlockGroup2)
        val result = ArrayList<Int>(spec.totalDataCodewords + dataBlocks.size * spec.ecCodewordsPerBlock)
        for (i in 0 until maxDataLen) {
            for (b in dataBlocks) if (i < b.size) result += b[i]
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (b in ecBlocks) result += b[i]
        }
        return result.toIntArray()
    }

    private fun drawFunctionPatterns(
        m: Array<BooleanArray>,
        fn: Array<BooleanArray>,
        spec: VersionSpec,
        size: Int,
    ) {
        fun setFn(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                m[y][x] = dark
                fn[y][x] = true
            }
        }
        // Timing patterns
        for (i in 0 until size) {
            setFn(6, i, i % 2 == 0)
            setFn(i, 6, i % 2 == 0)
        }
        // 3 Finder patterns + separators
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setFn(cx + dx, cy + dy, dist != 2 && dist != 4)
            }
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Alignment patterns
        val align = spec.alignment
        for (ay in align.indices) for (ax in align.indices) {
            if ((ax == 0 && ay == 0) || (ax == align.lastIndex && ay == 0) || (ax == 0 && ay == align.lastIndex)) continue
            val cx = align[ax]; val cy = align[ay]
            for (dy in -2..2) for (dx in -2..2) {
                setFn(cx + dx, cy + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
            }
        }

        // Reserve format info areas + dark module
        for (i in 0..8) {
            if (i != 6) { setFn(8, i, false); setFn(i, 8, false) }
        }
        for (i in 0..7) {
            setFn(size - 1 - i, 8, false)
            setFn(8, size - 1 - i, false)
        }
        setFn(8, size - 8, true)

        // Version info for version >= 7
        if (spec.version >= 7) {
            var rem = spec.version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = (spec.version shl 12) or rem
            for (i in 0 until 18) {
                val bit = ((bits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFn(a, b, bit)
                setFn(b, a, bit)
            }
        }
    }

    private fun drawCodewords(m: Array<BooleanArray>, fn: Array<BooleanArray>, data: IntArray, size: Int) {
        var bitIdx = 0
        val totalBits = data.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                val upward = ((right + 1) and 2) == 0
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!fn[y][x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((data[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else false
                        m[y][x] = dark
                        bitIdx++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask0(m: Array<BooleanArray>, fn: Array<BooleanArray>, size: Int) {
        for (y in 0 until size) for (x in 0 until size) {
            if (!fn[y][x] && (x + y) % 2 == 0) m[y][x] = !m[y][x]
        }
    }

    private fun drawFormatBits(m: Array<BooleanArray>, size: Int) {
        val bits = 0x77C4 // Level L (01) + Mask 0 (000) BCH-encoded and XORed with 0x5412
        fun bit(i: Int) = ((bits ushr i) and 1) != 0
        for (i in 0..5) m[i][8] = bit(i)
        m[7][8] = bit(6)
        m[8][8] = bit(7)
        m[8][7] = bit(8)
        for (i in 9..14) m[8][14 - i] = bit(i)

        for (i in 0..7) m[8][size - 1 - i] = bit(i)
        for (i in 8..14) m[size - 15 + i][8] = bit(i)
        m[size - 8][8] = true
    }

    // GF(256) with primitive polynomial 0x11D
    private fun gfMul(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        var root = 1
        repeat(degree) {
            val next = IntArray(poly.size + 1)
            for (i in poly.indices) {
                next[i] = next[i] xor poly[i]
                next[i + 1] = next[i + 1] xor gfMul(poly[i], root)
            }
            poly = next
            root = gfMul(root, 0x02)
        }
        return poly // monic: poly[0] == 1, length == degree + 1
    }

    private fun rsRemainder(data: IntArray, gen: IntArray): IntArray {
        val degree = gen.size - 1
        val rem = IntArray(degree)
        for (b in data) {
            val factor = b xor rem[0]
            for (i in 0 until degree - 1) rem[i] = rem[i + 1] xor gfMul(gen[i + 1], factor)
            rem[degree - 1] = gfMul(gen[degree], factor)
        }
        return rem
    }
}
