package org.btcmap.ui

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.abs
import kotlin.math.max

internal const val QR_QUIET_ZONE_MODULES = 1

/**
 * Encodes [text] as a QR code in an [ImageBitmap] of [size] pixels, black on
 * white with a one-module quiet zone.
 *
 * The encoding is pure Kotlin in commonMain; each host only draws the resulting
 * module matrix.
 */
expect fun qrBitmap(text: String, size: Int): ImageBitmap

// Error correction level L: codewords per block and number of blocks for
// versions 1..40 (index 0 is unused). Both tables are from the QR spec.
private val ECC_CODEWORDS_PER_BLOCK_L = intArrayOf(
    -1,
    7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30,
    28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30,
    30, 30, 30, 30,
)

private val NUM_ERROR_CORRECTION_BLOCKS_L = intArrayOf(
    -1,
    1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7,
    8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22,
    24, 25,
)

/** Encodes [data] in byte mode with error correction level L. */
internal fun encodeQrCode(data: ByteArray): Array<BooleanArray> {
    val version = chooseVersion(data.size)
    val codewords = buildCodewords(data, version)
    val size = version * 4 + 17
    val modules = Array(size) { BooleanArray(size) }
    val isFunction = Array(size) { BooleanArray(size) }

    fun setFunction(x: Int, y: Int, dark: Boolean) {
        if (x in 0 until size && y in 0 until size) {
            modules[y][x] = dark
            isFunction[y][x] = true
        }
    }

    // Timing patterns.
    for (i in 0 until size) {
        setFunction(6, i, i % 2 == 0)
        setFunction(i, 6, i % 2 == 0)
    }

    // Finder patterns with their separators.
    fun drawFinder(cx: Int, cy: Int) {
        for (dy in -4..4) {
            for (dx in -4..4) {
                val dist = max(abs(dx), abs(dy))
                setFunction(cx + dx, cy + dy, dist != 2 && dist != 4)
            }
        }
    }
    drawFinder(3, 3)
    drawFinder(size - 4, 3)
    drawFinder(3, size - 4)

    // Alignment patterns, skipping the three corners occupied by finders.
    val align = alignmentPatternPositions(version)
    for (i in align.indices) {
        for (j in align.indices) {
            if (
                (i == 0 && j == 0) ||
                (i == 0 && j == align.lastIndex) ||
                (i == align.lastIndex && j == 0)
            ) {
                continue
            }
            val cx = align[i]
            val cy = align[j]
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dist = max(abs(dx), abs(dy))
                    setFunction(cx + dx, cy + dy, dist != 1)
                }
            }
        }
    }

    // Version information for versions 7 and up.
    if (version >= 7) {
        var rem = version
        for (i in 0 until 12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val bit = ((bits ushr i) and 1) != 0
            val a = size - 11 + i % 3
            val b = i / 3
            setFunction(a, b, bit)
            setFunction(b, a, bit)
        }
    }

    // Reserve the format-info modules and the always-dark module.
    writeFormatBits(0, modules, isFunction)

    // Place the data bits in the two-column zigzag, leaving function modules.
    var bitIndex = 0
    var right = size - 1
    while (right >= 1) {
        if (right == 6) right = 5
        for (vert in 0 until size) {
            for (j in 0 until 2) {
                val x = right - j
                val upward = ((right + 1) and 2) == 0
                val y = if (upward) size - 1 - vert else vert
                if (!isFunction[y][x] && bitIndex < codewords.size * 8) {
                    val bit = ((codewords[bitIndex ushr 3].toInt() ushr (7 - (bitIndex and 7))) and 1) != 0
                    modules[y][x] = bit
                    bitIndex++
                }
            }
        }
        right -= 2
    }

    // Try every mask and keep the lowest-penalty one.
    var best: Array<BooleanArray>? = null
    var bestPenalty = Int.MAX_VALUE
    for (mask in 0..7) {
        val candidate = Array(size) { y -> modules[y].copyOf() }
        applyMask(candidate, isFunction, mask)
        writeFormatBits(mask, candidate, null)
        val penalty = penaltyScore(candidate)
        if (penalty < bestPenalty) {
            bestPenalty = penalty
            best = candidate
        }
    }
    return best!!
}

private fun chooseVersion(byteCount: Int): Int {
    for (version in 1..40) {
        val countBits = if (version <= 9) 8 else 16
        val capacityBits = numDataCodewords(version) * 8
        if (4 + countBits + byteCount * 8 <= capacityBits) return version
    }
    error("Data too large for a QR code")
}

private fun numRawDataModules(version: Int): Int {
    var result = (16 * version + 128) * version + 64
    if (version >= 2) {
        val numAlign = version / 7 + 2
        result -= (25 * numAlign - 10) * numAlign - 55
        if (version >= 7) result -= 36
    }
    return result
}

private fun numDataCodewords(version: Int): Int =
    numRawDataModules(version) / 8 -
        ECC_CODEWORDS_PER_BLOCK_L[version] * NUM_ERROR_CORRECTION_BLOCKS_L[version]

private fun buildCodewords(data: ByteArray, version: Int): ByteArray {
    val countBits = if (version <= 9) 8 else 16
    val capacityBits = numDataCodewords(version) * 8
    val bits = ArrayList<Boolean>(capacityBits)

    fun appendBits(value: Int, length: Int) {
        for (i in length - 1 downTo 0) {
            bits.add(((value ushr i) and 1) != 0)
        }
    }

    // Byte mode, 4-bit mode indicator 0100.
    appendBits(0x4, 4)
    appendBits(data.size, countBits)
    for (b in data) appendBits(b.toInt() and 0xFF, 8)

    val terminator = minOf(4, capacityBits - bits.size)
    repeat(terminator) { bits.add(false) }
    while (bits.size % 8 != 0) bits.add(false)

    val padBytes = intArrayOf(0xEC, 0x11)
    var padIndex = 0
    while (bits.size < capacityBits) {
        appendBits(padBytes[padIndex % 2], 8)
        padIndex++
    }

    val dataCodewords = ByteArray(bits.size / 8)
    for (i in dataCodewords.indices) {
        var value = 0
        for (j in 0 until 8) {
            if (bits[i * 8 + j]) value = value or (1 shl (7 - j))
        }
        dataCodewords[i] = value.toByte()
    }
    return addEccAndInterleave(dataCodewords, version)
}

private fun addEccAndInterleave(data: ByteArray, version: Int): ByteArray {
    val numBlocks = NUM_ERROR_CORRECTION_BLOCKS_L[version]
    val blockEccLen = ECC_CODEWORDS_PER_BLOCK_L[version]
    val rawCodewords = numRawDataModules(version) / 8
    val numShortBlocks = numBlocks - rawCodewords % numBlocks
    val shortBlockLen = rawCodewords / numBlocks

    val blocks = Array(numBlocks) { ByteArray(shortBlockLen + 1) }
    val divisor = reedSolomonDivisor(blockEccLen)
    var dataOffset = 0
    for (i in 0 until numBlocks) {
        val dataLen = shortBlockLen - blockEccLen + if (i < numShortBlocks) 0 else 1
        val blockData = data.copyOfRange(dataOffset, dataOffset + dataLen)
        dataOffset += dataLen
        val block = ByteArray(shortBlockLen + 1)
        blockData.copyInto(block, 0)
        val ecc = reedSolomonRemainder(blockData, divisor)
        ecc.copyInto(block, block.size - blockEccLen)
        blocks[i] = block
    }

    val result = ByteArray(rawCodewords)
    var index = 0
    for (i in 0 until blocks[0].size) {
        for (j in 0 until numBlocks) {
            if (i != shortBlockLen - blockEccLen || j >= numShortBlocks) {
                result[index++] = blocks[j][i]
            }
        }
    }
    return result
}

private fun reedSolomonDivisor(degree: Int): ByteArray {
    val result = ByteArray(degree)
    result[degree - 1] = 1
    var root = 1
    for (i in 0 until degree) {
        for (j in 0 until degree) {
            result[j] = gfMultiply(result[j].toInt() and 0xFF, root).toByte()
            if (j + 1 < degree) {
                result[j] = ((result[j].toInt() and 0xFF) xor (result[j + 1].toInt() and 0xFF)).toByte()
            }
        }
        root = gfMultiply(root, 0x02)
    }
    return result
}

private fun reedSolomonRemainder(data: ByteArray, divisor: ByteArray): ByteArray {
    val result = ByteArray(divisor.size)
    for (b in data) {
        val factor = (b.toInt() and 0xFF) xor (result[0].toInt() and 0xFF)
        for (i in 0 until result.size - 1) {
            result[i] = result[i + 1]
        }
        result[result.size - 1] = 0
        for (i in result.indices) {
            result[i] = ((result[i].toInt() and 0xFF) xor
                gfMultiply(divisor[i].toInt() and 0xFF, factor)).toByte()
        }
    }
    return result
}

private fun gfMultiply(x: Int, y: Int): Int {
    var z = 0
    for (i in 7 downTo 0) {
        z = (z shl 1) xor ((z ushr 7) * 0x11D)
        z = z xor (((y ushr i) and 1) * x)
    }
    return z
}

private fun alignmentPatternPositions(version: Int): IntArray {
    if (version == 1) return IntArray(0)
    val numAlign = version / 7 + 2
    val step = if (version == 32) {
        26
    } else {
        (version * 4 + numAlign * 2 + 1) / (numAlign * 2 - 2) * 2
    }
    val result = IntArray(numAlign)
    result[0] = 6
    var pos = version * 4 + 10
    for (i in numAlign - 1 downTo 1) {
        result[i] = pos
        pos -= step
    }
    return result
}

private fun writeFormatBits(
    mask: Int,
    modules: Array<BooleanArray>,
    isFunction: Array<BooleanArray>?,
) {
    val size = modules.size
    val data = (1 shl 3) or mask // Error correction level L has format bits 01.
    var rem = data
    for (i in 0 until 10) {
        rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
    }
    val bits = ((data shl 10) or rem) xor 0x5412

    fun set(x: Int, y: Int, dark: Boolean) {
        modules[y][x] = dark
        isFunction?.get(y)?.set(x, true)
    }

    for (i in 0 until 6) set(8, i, ((bits ushr i) and 1) != 0)
    set(8, 7, ((bits ushr 6) and 1) != 0)
    set(8, 8, ((bits ushr 7) and 1) != 0)
    set(7, 8, ((bits ushr 8) and 1) != 0)
    for (i in 9 until 15) set(14 - i, 8, ((bits ushr i) and 1) != 0)

    for (i in 0 until 8) set(size - 1 - i, 8, ((bits ushr i) and 1) != 0)
    for (i in 8 until 15) set(8, size - 15 + i, ((bits ushr i) and 1) != 0)
    set(8, size - 8, true)
}

private fun applyMask(
    modules: Array<BooleanArray>,
    isFunction: Array<BooleanArray>,
    mask: Int,
) {
    val size = modules.size
    for (y in 0 until size) {
        for (x in 0 until size) {
            if (isFunction[y][x]) continue
            val invert = when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> (x / 3 + y / 2) % 2 == 0
                5 -> x * y % 2 + x * y % 3 == 0
                6 -> (x * y % 2 + x * y % 3) % 2 == 0
                7 -> ((x + y) % 2 + x * y % 3) % 2 == 0
                else -> false
            }
            if (invert) modules[y][x] = !modules[y][x]
        }
    }
}

private fun penaltyScore(modules: Array<BooleanArray>): Int {
    val size = modules.size
    var result = 0

    // Rule 1: runs of five or more same-coloured modules.
    fun runPenalty(line: BooleanArray) {
        var runColor = line[0]
        var runLen = 1
        for (i in 1 until line.size) {
            if (line[i] == runColor) {
                runLen++
            } else {
                if (runLen >= 5) result += 3 + runLen - 5
                runColor = line[i]
                runLen = 1
            }
        }
        if (runLen >= 5) result += 3 + runLen - 5
    }
    for (y in 0 until size) runPenalty(modules[y])
    val column = BooleanArray(size)
    for (x in 0 until size) {
        for (y in 0 until size) column[y] = modules[y][x]
        runPenalty(column)
    }

    // Rule 2: 2x2 blocks of one colour.
    for (y in 0 until size - 1) {
        for (x in 0 until size - 1) {
            val c = modules[y][x]
            if (
                modules[y][x + 1] == c &&
                modules[y + 1][x] == c &&
                modules[y + 1][x + 1] == c
            ) {
                result += 3
            }
        }
    }

    // Rule 3: finder-like patterns with four light modules beside them.
    val p1 = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
    val p2 = booleanArrayOf(false, false, false, false, true, false, true, true, true, false, true)
    fun matches(line: BooleanArray, start: Int, pattern: BooleanArray): Boolean {
        for (i in pattern.indices) {
            if (line[start + i] != pattern[i]) return false
        }
        return true
    }
    for (y in 0 until size) {
        for (x in 0..size - 11) {
            if (matches(modules[y], x, p1) || matches(modules[y], x, p2)) result += 40
        }
    }
    for (x in 0 until size) {
        for (y in 0 until size) column[y] = modules[y][x]
        for (y in 0..size - 11) {
            if (matches(column, y, p1) || matches(column, y, p2)) result += 40
        }
    }

    // Rule 4: imbalance between dark and light modules.
    var dark = 0
    for (row in modules) {
        for (cell in row) if (cell) dark++
    }
    val total = size * size
    val deviation = abs(dark * 100 - total * 50) / total
    result += (deviation / 5) * 10
    return result
}
