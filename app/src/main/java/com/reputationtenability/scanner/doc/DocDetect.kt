package com.reputationtenability.scanner.doc

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Page-edge detection for the live camera and the crop editor. Pure Kotlin (no Android), unit-tested on the JVM.
 *
 * A quad is 8 floats, normalised 0..1, in the order top-left, top-right, bottom-right, bottom-left:
 * [x0, y0, x1, y1, x2, y2, x3, y3].
 */
object DocDetect {

    val FULL: List<Float> = listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)

    /** Otsu's threshold for a 0..255 grayscale image. */
    fun otsu(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v.coerceIn(0, 255)]++
        val total = gray.size
        var sum = 0.0
        for (t in 0 until 256) sum += t.toDouble() * hist[t]
        var sumB = 0.0; var wB = 0; var best = 0.0; var threshold = 127
        for (t in 0 until 256) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toDouble() * hist[t]
            val mB = sumB / wB; val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; threshold = t }
        }
        return threshold
    }

    /**
     * The largest bright region (a page on a darker surface) and its four corners, or null when no page-shaped
     * region fills between 12% and 97% of the frame.
     */
    fun detectQuad(gray: IntArray, w: Int, h: Int): List<Float>? {
        if (w < 2 || h < 2 || gray.size < w * h) return null
        val t = otsu(gray)
        val n = w * h
        val label = IntArray(n)
        val queue = IntArray(n)
        var bestLabel = 0; var bestSize = 0; var next = 0
        for (start in 0 until n) {
            if (label[start] != 0 || gray[start] <= t) continue
            next++
            var head = 0; var tail = 0; var size = 0
            queue[tail++] = start; label[start] = next
            while (head < tail) {
                val i = queue[head++]; size++
                val x = i % w; val y = i / w
                if (x > 0 && label[i - 1] == 0 && gray[i - 1] > t) { label[i - 1] = next; queue[tail++] = i - 1 }
                if (x < w - 1 && label[i + 1] == 0 && gray[i + 1] > t) { label[i + 1] = next; queue[tail++] = i + 1 }
                if (y > 0 && label[i - w] == 0 && gray[i - w] > t) { label[i - w] = next; queue[tail++] = i - w }
                if (y < h - 1 && label[i + w] == 0 && gray[i + w] > t) { label[i + w] = next; queue[tail++] = i + w }
            }
            if (size > bestSize) { bestSize = size; bestLabel = next }
        }
        if (bestSize < n * 0.12 || bestSize > n * 0.97) return null
        var tl = 0; var tr = 0; var br = 0; var bl = 0
        var tlS = Int.MAX_VALUE; var brS = Int.MIN_VALUE; var trS = Int.MIN_VALUE; var blS = Int.MAX_VALUE
        for (i in 0 until n) {
            if (label[i] != bestLabel) continue
            val x = i % w; val y = i / w
            if (x + y < tlS) { tlS = x + y; tl = i }
            if (x + y > brS) { brS = x + y; br = i }
            if (x - y > trS) { trS = x - y; tr = i }
            if (x - y < blS) { blS = x - y; bl = i }
        }
        val quad = listOf(tl, tr, br, bl).flatMap { i -> listOf((i % w).toFloat() / (w - 1), (i / w).toFloat() / (h - 1)) }
        // The corners must enclose most of the region; otherwise it isn't a page shape.
        return if (area(quad) * n >= bestSize * 0.7) quad else null
    }

    /** Shoelace area of a normalised quad (fraction of the frame). */
    fun area(q: List<Float>): Float {
        var s = 0f
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            s += q[2 * i] * q[2 * j + 1] - q[2 * j] * q[2 * i + 1]
        }
        return abs(s) / 2f
    }

    /**
     * Map a quad found in a camera buffer onto the upright picture, when the buffer must be turned
     * [degrees] clockwise (0/90/180/270) to be upright. Corners are re-ordered TL, TR, BR, BL.
     */
    fun rotateQuad(q: List<Float>, degrees: Int): List<Float> {
        val d = ((degrees % 360) + 360) % 360
        val pts = (0 until 4).map { i ->
            val x = q[2 * i]; val y = q[2 * i + 1]
            when (d) {
                90 -> (1f - y) to x
                180 -> (1f - x) to (1f - y)
                270 -> y to (1f - x)
                else -> x to y
            }
        }
        return order(pts)
    }

    /** Order four points as top-left, top-right, bottom-right, bottom-left. */
    fun order(pts: List<Pair<Float, Float>>): List<Float> {
        val tl = pts.minBy { it.first + it.second }
        val br = pts.maxBy { it.first + it.second }
        val rest = pts.filter { it !== tl && it !== br }.let { if (it.size == 2) it else pts - setOf(tl, br) }
        val tr = rest.maxByOrNull { it.first - it.second } ?: pts.maxBy { it.first - it.second }
        val bl = rest.minByOrNull { it.first - it.second } ?: pts.minBy { it.first - it.second }
        return listOf(tl, tr, br, bl).flatMap { listOf(it.first, it.second) }
    }

    /** True when the quad is (almost) the whole frame, so no perspective correction is needed. */
    fun isFull(q: List<Float>?): Boolean =
        q == null || q.size != 8 || q.indices.all { abs(q[it] - FULL[it]) < 0.005f }

    /** Width and height of the flattened page for corner points in pixels [x0,y0..x3,y3]. */
    fun flattenedSize(px: FloatArray): Pair<Int, Int> {
        fun d(a: Int, b: Int) = hypot(px[2 * a] - px[2 * b], px[2 * a + 1] - px[2 * b + 1])
        val width = maxOf(d(0, 1), d(3, 2)).roundToInt().coerceAtLeast(1)
        val height = maxOf(d(0, 3), d(1, 2)).roundToInt().coerceAtLeast(1)
        return width to height
    }

    /** Blend toward the new detection so the outline doesn't jitter between frames. */
    fun smooth(prev: List<Float>?, next: List<Float>, keep: Float = 0.6f): List<Float> =
        if (prev == null || prev.size != 8) next else List(8) { prev[it] * keep + next[it] * (1 - keep) }
}
