package com.reputationtenability.scanner.doc

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Document names. Pure Kotlin so it is unit-tested on the JVM. */
object ScanNaming {
    /** Auto name for a new scan, e.g. RT-Scan_20261203_174501. */
    fun autoName(at: Date = Date()): String =
        "RT-Scan_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(at)

    /** A title the user typed, made safe for a file name (no path characters, bounded length). */
    fun safeFileName(title: String, fallback: String = "RT-Scan"): String {
        val cleaned = title.replace(Regex("[^A-Za-z0-9._ -]"), "_").replace(Regex("\\s+"), " ").trim(' ', '.', '_')
        return cleaned.take(80).ifBlank { fallback }
    }
}
