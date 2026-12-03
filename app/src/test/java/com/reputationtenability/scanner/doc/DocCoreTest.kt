package com.reputationtenability.scanner.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.Calendar
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class DocCoreTest {

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val out = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                out[e.name] = z.readBytes().toString(Charsets.UTF_8)
            }
        }
        return out
    }

    private fun assertWellFormed(xml: String) {
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    @Test fun autoNameUsesTimestamp() {
        val at = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 3, 17, 45, 1) }.time
        assertEquals("RT-Scan_20261203_174501", ScanNaming.autoName(at))
    }

    @Test fun safeFileNameStripsPathCharacters() {
        assertEquals("a_b_c", ScanNaming.safeFileName("a/b\\c"))
        assertEquals("RT-Scan", ScanNaming.safeFileName("   "))
        assertEquals(80, ScanNaming.safeFileName("x".repeat(200)).length)
    }

    @Test fun adaptiveThresholdIgnoresShadowGradient() {
        // 40x10 page: background fades from bright (230) to shadowed (110); a dark line of text sits in each half.
        val w = 40; val h = 10
        val gray = IntArray(w * h) { i -> 230 - (i % w) * 3 }
        for (x in listOf(5, 6, 30, 31)) gray[5 * w + x] = gray[5 * w + x] - 80
        val ink = Binarize.adaptive(gray, w, h, window = 8, percent = 15)
        assertTrue(ink[5 * w + 5]); assertTrue(ink[5 * w + 31])
        // Shadowed paper with no ink stays white.
        assertFalse(ink[1 * w + 35]); assertFalse(ink[1 * w + 2])
    }

    @Test fun tableRowsSplitOnWideGaps() {
        val words = listOf(
            Word("Date", 10, 10, 50, 30), Word("Description", 200, 10, 320, 30), Word("Amount", 500, 10, 580, 30),
            Word("07/15/25", 10, 50, 80, 70), Word("Late", 200, 52, 240, 72), Word("fee", 246, 50, 280, 70), Word("$39.00", 500, 51, 570, 71)
        )
        val rows = TableLayout.rows(words)
        assertEquals(listOf("Date", "Description", "Amount"), rows[0])
        assertEquals(listOf("07/15/25", "Late fee", "$39.00"), rows[1])
    }

    @Test fun numbersParseButIdsAndDatesStayText() {
        assertEquals(1234.56, TableLayout.number("$1,234.56")!!, 0.001)
        assertEquals(-45.0, TableLayout.number("(45.00)")!!, 0.001)
        assertNull(TableLayout.number("0012"))
        assertNull(TableLayout.number("07/15/25"))
        assertNull(TableLayout.number("Late fee"))
    }

    @Test fun docxIsValidOfficeZip() {
        val parts = unzip(OfficeWriter.docx("Statement <July> & more", listOf("Line one\nLine two", "")))
        assertTrue(parts.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml")))
        parts.values.forEach(::assertWellFormed)
        val doc = parts.getValue("word/document.xml")
        assertTrue(doc.contains("Statement &lt;July&gt; &amp; more"))
        assertTrue(doc.contains("w:type=\"page\""))
        assertTrue(doc.contains("No text found on page 2"))
    }

    @Test fun xlsxHasSheetPerPageAndNumericAmounts() {
        val parts = unzip(OfficeWriter.xlsx(listOf("Page 1" to listOf(listOf("Fee", "$39.00")), "Page 1" to emptyList())))
        parts.values.forEach(::assertWellFormed)
        assertTrue(parts.containsKey("xl/worksheets/sheet2.xml"))
        val wb = parts.getValue("xl/workbook.xml")
        assertTrue(wb.contains("name=\"Page 1\"") && wb.contains("name=\"Page 1 (2)\""))
        assertTrue(parts.getValue("xl/worksheets/sheet1.xml").contains("<c r=\"B1\"><v>39</v></c>"))
    }

    @Test fun columnLetters() {
        assertEquals("A", OfficeWriter.column(0)); assertEquals("Z", OfficeWriter.column(25)); assertEquals("AA", OfficeWriter.column(26))
    }
}
