package com.reputationtenability.scanner.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocDetectTest {

    /** Dark table (40) with a bright page (220) whose corners are given in pixels. */
    private fun scene(w: Int, h: Int, corners: List<Pair<Int, Int>>): IntArray {
        val g = IntArray(w * h) { 40 }
        fun inside(x: Double, y: Double): Boolean {
            var sign = 0
            for (i in 0 until 4) {
                val (ax, ay) = corners[i]; val (bx, by) = corners[(i + 1) % 4]
                val c = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
                val s = if (c > 0) 1 else if (c < 0) -1 else 0
                if (s != 0) { if (sign == 0) sign = s else if (s != sign) return false }
            }
            return true
        }
        for (y in 0 until h) for (x in 0 until w) if (inside(x + 0.5, y + 0.5)) g[y * w + x] = 220
        return g
    }

    @Test fun otsuSplitsTwoLevels() {
        val t = DocDetect.otsu(IntArray(100) { if (it < 50) 40 else 220 })
        assertTrue(t in 40 until 220)
    }

    @Test fun findsTiltedPageCorners() {
        val w = 160; val h = 120
        val corners = listOf(30 to 12, 132 to 20, 126 to 108, 22 to 100)
        val q = DocDetect.detectQuad(scene(w, h, corners), w, h)
        assertNotNull(q)
        corners.forEachIndexed { i, (x, y) ->
            assertEquals(x.toFloat() / (w - 1), q!![2 * i], 0.03f)
            assertEquals(y.toFloat() / (h - 1), q[2 * i + 1], 0.03f)
        }
    }

    @Test fun noPageMeansNoOutline() {
        assertNull(DocDetect.detectQuad(IntArray(80 * 60) { 90 }, 80, 60))
        // A tiny bright spot is not a page.
        assertNull(DocDetect.detectQuad(scene(80, 60, listOf(10 to 10, 16 to 10, 16 to 16, 10 to 16)), 80, 60))
    }

    @Test fun rotateQuadForPortraitCamera() {
        // A point near the buffer's top-left ends up near the upright picture's top-right after a 90° turn.
        val q = listOf(0.1f, 0.2f, 0.9f, 0.2f, 0.9f, 0.8f, 0.1f, 0.8f)
        val r = DocDetect.rotateQuad(q, 90)
        assertEquals(listOf(20, 10, 80, 10, 80, 90, 20, 90), r.map { (it * 100 + 0.5f).toInt() })
        assertEquals(q, DocDetect.rotateQuad(q, 0))
        assertEquals(q.map { (it * 100 + 0.5f).toInt() }, DocDetect.rotateQuad(DocDetect.rotateQuad(q, 180), 180).map { (it * 100 + 0.5f).toInt() })
    }

    @Test fun flattenedSizeUsesLongestEdges() {
        val (w, h) = DocDetect.flattenedSize(floatArrayOf(0f, 0f, 100f, 0f, 110f, 200f, 0f, 190f))
        assertEquals(110, w); assertEquals(200, h)
    }

    @Test fun fullFrameNeedsNoWarp() {
        assertTrue(DocDetect.isFull(null)); assertTrue(DocDetect.isFull(DocDetect.FULL))
        assertFalse(DocDetect.isFull(listOf(0.1f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)))
        assertEquals(1f, DocDetect.area(DocDetect.FULL), 0.0001f)
    }
}
