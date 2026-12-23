package com.example.util

import com.example.model.WifiSecurityMode

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code encoder for Wi-Fi sharing payloads.
 * Supports Byte mode, Error Correction Level M, Versions 1..8 (up to 152 UTF-8 bytes).
 */
object WifiQrEncoder {

    data class QrMatrix(
        val size: Int,
        val modules: BooleanArray
    ) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is QrMatrix) return false
            return size == other.size && modules.contentEquals(other.modules)
        }

        override fun hashCode(): Int = 31 * size + modules.contentHashCode()
    }

    private data class VersionSpec(
        val version: Int,
        val totalDataCodewords: Int,
        val ecPerBlock: Int,
        val group1Blocks: Int,
        val group1Data: Int,
        val group2Blocks: Int,
        val group2Data: Int,
        val alignmentCenters: IntArray
    )

    // ISO/IEC 18004 Error Correction Level M specifications (Versions 1..8)
    private val VERSION_SPECS = listOf(
        VersionSpec(1, 16, 10, 1, 16, 0, 0, intArrayOf()),
        VersionSpec(2, 28, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 44, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 64, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 86, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 108, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 124, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 154, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42))
    )

    fun buildWifiPayload(
        ssid: String,
        password: String,
        security: WifiSecurityMode,
        hidden: Boolean
    ): String {
        val typeCode = when (security) {
            WifiSecurityMode.OPEN -> "nopass"
            WifiSecurityMode.WPA3_PSK -> "SAE"
            WifiSecurityMode.WPA2_PSK, WifiSecurityMode.WPA2_WPA3 -> "WPA"
        }
        val escapedSsid = escapeWifiField(ssid)
        val escapedPwd = if (security == WifiSecurityMode.OPEN) "" else escapeWifiField(password)
        return buildString {
            append("WIFI:T:").append(typeCode)
            append(";S:").append(escapedSsid)
            if (security != WifiSecurityMode.OPEN) {
                append(";P:").append(escapedPwd)
            }
            if (hidden) append(";H:true")
            append(";;")
        }
    }

    private fun escapeWifiField(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '\\', ';', ',', ':', '"' -> sb.append('\\').append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun encode(text: String): QrMatrix {
        val dataBytes = text.toByteArray(Charsets.UTF_8)
        val spec = VERSION_SPECS.firstOrNull { dataBytes.size <= it.totalDataCodewords - 2 }
            ?: throw IllegalArgumentException("Payload muito longo para QR Code (máx. 152 bytes).")

        val dataCodewords = buildDataCodewords(dataBytes, spec)
        val interleaved = interleaveWithEc(dataCodewords, spec)

        val size = spec.version * 4 + 17
        val baseModules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        drawFunctionPatterns(size, spec, baseModules, isFunction)
        placeDataBits(size, interleaved, baseModules, isFunction)

        // Pick best mask among 0..7 using standard penalty rules
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestModules = baseModules

        for (mask in 0..7) {
            val candidate = baseModules.copyOf()
            applyMask(size, mask, candidate, isFunction)
            drawFormatInfo(size, mask, candidate)
            if (spec.version >= 7) {
                drawVersionInfo(size, spec.version, candidate)
            }
            val penalty = computePenalty(size, candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestModules = candidate
            }
        }
        // Keep bestMask referenced cleanly
        check(bestMask in 0..7)
        return QrMatrix(size, bestModules)
    }

    private fun buildDataCodewords(data: ByteArray, spec: VersionSpec): ByteArray {
        val bitList = ArrayList<Int>(spec.totalDataCodewords * 8)

        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bitList.add((value ushr i) and 1)
            }
        }

        // Byte mode indicator (0100) + 8-bit character count (Versions 1..9)
        appendBits(0b0100, 4)
        appendBits(data.size, 8)
        for (b in data) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        val capacityBits = spec.totalDataCodewords * 8
        val terminatorLen = minOf(4, capacityBits - bitList.size)
        repeat(terminatorLen) { bitList.add(0) }

        while (bitList.size % 8 != 0) {
            bitList.add(0)
        }

        val out = ByteArray(spec.totalDataCodewords)
        val byteCount = bitList.size / 8
        for (i in 0 until byteCount) {
            var v = 0
            for (bit in 0 until 8) {
                v = (v shl 1) or bitList[i * 8 + bit]
            }
            out[i] = v.toByte()
        }

        var padToggle = true
        for (i in byteCount until spec.totalDataCodewords) {
            out[i] = if (padToggle) 0xEC.toByte() else 0x11.toByte()
            padToggle = !padToggle
        }
        return out
    }

    private fun interleaveWithEc(data: ByteArray, spec: VersionSpec): ByteArray {
        val numBlocks = spec.group1Blocks + spec.group2Blocks
        val dataBlocks = ArrayList<ByteArray>(numBlocks)
        val ecBlocks = ArrayList<ByteArray>(numBlocks)

        val generator = reedSolomonGenerator(spec.ecPerBlock)
        var offset = 0

        repeat(spec.group1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.group1Data)
            offset += spec.group1Data
            dataBlocks.add(block)
            ecBlocks.add(reedSolomonRemainder(block, generator))
        }
        repeat(spec.group2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.group2Data)
            offset += spec.group2Data
            dataBlocks.add(block)
            ecBlocks.add(reedSolomonRemainder(block, generator))
        }

        val maxDataLen = maxOf(spec.group1Data, spec.group2Data)
        val result = ArrayList<Byte>(data.size + numBlocks * spec.ecPerBlock)
        for (i in 0 until maxDataLen) {
            for (block in dataBlocks) {
                if (i < block.size) result.add(block[i])
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (block in ecBlocks) {
                result.add(block[i])
            }
        }
        return result.toByteArray()
    }

    // GF(256) with primitive polynomial 0x11D
    private fun gfMultiply(x: Int, y: Int): Int {
        var a = x
        var b = y
        var res = 0
        while (b > 0) {
            if ((b and 1) != 0) res = res xor a
            a = a shl 1
            if ((a and 0x100) != 0) a = a xor 0x11D
            b = b ushr 1
        }
        return res
    }

    private fun reedSolomonGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        var root = 1
        repeat(degree) {
            val next = IntArray(poly.size + 1)
            for (i in poly.indices) {
                next[i] = next[i] xor poly[i]
                next[i + 1] = next[i + 1] xor gfMultiply(poly[i], root)
            }
            poly = next
            root = gfMultiply(root, 2)
        }
        return poly
    }

    private fun reedSolomonRemainder(data: ByteArray, generator: IntArray): ByteArray {
        val rem = IntArray(generator.size - 1)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, rem.size - 1)
            rem[rem.size - 1] = 0
            for (i in rem.indices) {
                rem[i] = rem[i] xor gfMultiply(generator[i + 1], factor)
            }
        }
        return ByteArray(rem.size) { rem[it].toByte() }
    }

    private fun drawFunctionPatterns(
        size: Int,
        spec: VersionSpec,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                val idx = y * size + x
                modules[idx] = dark
                isFunction[idx] = true
            }
        }

        // Timing patterns
        for (i in 0 until size) {
            setFunc(6, i, i % 2 == 0)
            setFunc(i, 6, i % 2 == 0)
        }

        // Finder patterns + separators
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunc(cx + dx, cy + dy, dist != 2 && dist != 4)
                }
            }
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (i in centers.indices) {
            for (j in centers.indices) {
                if ((i == 0 && j == 0) ||
                    (i == 0 && j == centers.lastIndex) ||
                    (i == centers.lastIndex && j == 0)
                ) continue
                val cx = centers[i]
                val cy = centers[j]
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }

        // Reserve format info strips
        for (i in 0..8) {
            if (!isFunction[8 * size + i]) setFunc(i, 8, false)
            if (!isFunction[i * size + 8]) setFunc(8, i, false)
        }
        for (i in 0 until 8) {
            setFunc(size - 1 - i, 8, false)
            setFunc(8, size - 1 - i, false)
        }
        // Dark module
        setFunc(8, size - 8, true)

        // Reserve version info strips for v >= 7
        if (spec.version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    setFunc(size - 11 + j, i, false)
                    setFunc(i, size - 11 + j, false)
                }
            }
        }
    }

    private fun placeDataBits(
        size: Int,
        codewords: ByteArray,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        val totalBits = codewords.size * 8
        var bitIndex = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0 until 2) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    val idx = y * size + x
                    if (!isFunction[idx] && bitIndex < totalBits) {
                        val dark = ((codewords[bitIndex ushr 3].toInt() ushr (7 - (bitIndex and 7))) and 1) != 0
                        modules[idx] = dark
                        bitIndex++
                    }
                }
            }
            right -= 2
        }
    }

    private fun applyMask(
        size: Int,
        mask: Int,
        modules: BooleanArray,
        isFunction: BooleanArray
    ) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunction[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                    else -> false
                }
                if (invert) modules[idx] = !modules[idx]
            }
        }
    }

    private fun drawFormatInfo(size: Int, mask: Int, modules: BooleanArray) {
        // EC Level M = 00
        val data = (0b00 shl 3) or mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        fun bit(i: Int): Boolean = ((bits ushr i) and 1) != 0

        // Copy 1 (around top-left finder)
        for (i in 0..5) modules[i * size + 8] = bit(i)
        modules[7 * size + 8] = bit(6)
        modules[8 * size + 8] = bit(7)
        modules[8 * size + 7] = bit(8)
        for (i in 9..14) modules[8 * size + (14 - i)] = bit(i)

        // Copy 2 (split between bottom-left and top-right)
        for (i in 0..7) modules[8 * size + (size - 1 - i)] = bit(i)
        for (i in 8..14) modules[(size - 15 + i) * size + 8] = bit(i)
        modules[(size - 8) * size + 8] = true
    }

    private fun drawVersionInfo(size: Int, version: Int, modules: BooleanArray) {
        var rem = version
        repeat(12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + i % 3
            val b = i / 3
            modules[a * size + b] = dark
            modules[b * size + a] = dark
        }
    }

    private fun computePenalty(size: Int, m: BooleanArray): Int {
        var penalty = 0

        // Rule 1: Runs of >= 5 same-color modules
        for (y in 0 until size) {
            var runColor = m[y * size]
            var runLen = 1
            for (x in 1 until size) {
                val c = m[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = m[x]
            var runLen = 1
            for (y in 1 until size) {
                val c = m[y * size + x]
                if (c == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }

        // Rule 2: 2x2 blocks of same color
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y * size + x]
                if (c == m[y * size + x + 1] &&
                    c == m[(y + 1) * size + x] &&
                    c == m[(y + 1) * size + x + 1]
                ) {
                    penalty += 3
                }
            }
        }

        // Rule 4: Dark/light balance
        var darkCount = 0
        for (v in m) if (v) darkCount++
        val total = size * size
        val k = kotlin.math.abs(darkCount * 20 - total * 10) / total
        penalty += k * 10

        return penalty
    }
}
