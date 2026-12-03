package com.reputationtenability.scanner.doc

/** One recognised word with its box on the page (pixels). */
data class Word(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerY: Int get() = (top + bottom) / 2
    val height: Int get() = maxOf(1, bottom - top)
}

/** Text read from one page: plain text plus rows/cells for Excel. */
data class OcrPage(val text: String, val rows: List<List<String>>)

/**
 * Basic table detection for Excel export: words on the same line form a row;
 * a wide horizontal gap starts a new cell. Works well for statements and
 * lists laid out in columns. Pure Kotlin: unit-tested on the JVM.
 */
object TableLayout {
    /** A gap wider than this many word-heights starts a new cell. */
    private const val CELL_GAP = 1.2

    fun rows(words: List<Word>): List<List<String>> {
        val clean = words.filter { it.text.isNotBlank() }
        if (clean.isEmpty()) return emptyList()
        // Group into lines by vertical centre.
        val lines = mutableListOf<MutableList<Word>>()
        for (w in clean.sortedBy { it.centerY }) {
            val line = lines.lastOrNull()
            if (line != null) {
                val cy = line.sumOf { it.centerY } / line.size
                val lh = line.sumOf { it.height } / line.size
                if (kotlin.math.abs(w.centerY - cy) <= lh / 2) { line += w; continue }
            }
            lines += mutableListOf(w)
        }
        return lines.map { line -> cells(line.sortedBy { it.left }) }
    }

    private fun cells(line: List<Word>): List<String> {
        val heights = line.map { it.height }.sorted()
        val gapLimit = heights[heights.size / 2] * CELL_GAP
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var lastRight = Int.MIN_VALUE
        for (w in line) {
            if (current.isNotEmpty() && w.left - lastRight > gapLimit) {
                out += current.toString(); current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(w.text.trim())
            lastRight = maxOf(lastRight, w.right)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }

    /** "$1,234.56", "-12", "(45.00)" → number; anything else (dates, IDs with leading zeros) → null. */
    fun number(cell: String): Double? {
        val s = cell.trim()
        if (!Regex("^\\(?-?\\$?-?[0-9][0-9,]*(\\.[0-9]+)?\\)?$").matches(s)) return null
        val negative = s.startsWith("(") && s.endsWith(")") || s.contains('-')
        val digits = s.replace(Regex("[^0-9.]"), "")
        if (digits.length > 15) return null
        if (digits.length > 1 && digits.startsWith("0") && !digits.startsWith("0.")) return null
        val value = digits.toDoubleOrNull() ?: return null
        return if (negative) -value else value
    }
}
