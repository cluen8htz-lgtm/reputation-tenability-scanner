package com.reputationtenability.scanner.doc

/**
 * Black-and-white for documents with uneven light (Bradley adaptive threshold).
 * Each pixel is compared with the mean of its neighbourhood, so a shadow across
 * the page does not turn whole areas black. Pure Kotlin: unit-tested on the JVM.
 */
object Binarize {
    /**
     * @param gray luminance 0..255, row-major, size w*h
     * @param window neighbourhood size in pixels (about 1/8 of the page width works well)
     * @param percent a pixel is ink when it is this many percent darker than its neighbourhood
     * @return true = ink (black), false = paper (white)
     */
    fun adaptive(gray: IntArray, w: Int, h: Int, window: Int = maxOf(8, w / 8), percent: Int = 15): BooleanArray {
        require(gray.size == w * h) { "gray must have w*h entries" }
        // Integral image (1 extra row/col of zeros) in Long to avoid overflow on big pages.
        val integral = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                rowSum += gray[y * w + x]
                integral[(y + 1) * (w + 1) + (x + 1)] = integral[y * (w + 1) + (x + 1)] + rowSum
            }
        }
        val half = window / 2
        val out = BooleanArray(w * h)
        for (y in 0 until h) {
            val y0 = maxOf(0, y - half); val y1 = minOf(h - 1, y + half)
            for (x in 0 until w) {
                val x0 = maxOf(0, x - half); val x1 = minOf(w - 1, x + half)
                val count = (x1 - x0 + 1).toLong() * (y1 - y0 + 1)
                val sum = integral[(y1 + 1) * (w + 1) + (x1 + 1)] - integral[y0 * (w + 1) + (x1 + 1)] -
                    integral[(y1 + 1) * (w + 1) + x0] + integral[y0 * (w + 1) + x0]
                out[y * w + x] = gray[y * w + x].toLong() * count * 100 <= sum * (100 - percent)
            }
        }
        return out
    }

    /** ITU-R BT.601 luma from a packed ARGB pixel. */
    fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
