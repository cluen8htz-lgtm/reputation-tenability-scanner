package com.reputationtenability.scanner.doc

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimal, standards-valid Word (.docx) and Excel (.xlsx) files built from
 * recognised text. No third-party library. Pure Kotlin: unit-tested on the JVM.
 */
object OfficeWriter {

    /** Word: title, then each page's text as paragraphs, with a page break between pages. */
    fun docx(title: String, pages: List<String>): ByteArray {
        val body = StringBuilder()
        body.append(paragraph(title, heading = true))
        pages.forEachIndexed { i, text ->
            if (i > 0) body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            val lines = text.lines()
            if (lines.all { it.isBlank() }) body.append(paragraph("(No text found on page ${i + 1})"))
            else lines.forEach { body.append(paragraph(it)) }
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr><w:pgSz w:w="12240" w:h="15840"/><w:pgMar w:top="1080" w:right="1080" w:bottom="1080" w:left="1080" w:header="720" w:footer="720" w:gutter="0"/></w:sectPr></w:body></w:document>"""
        return zip(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            "word/document.xml" to document
        )
    }

    private fun paragraph(text: String, heading: Boolean = false): String {
        val props = if (heading) "<w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr>" else ""
        return "<w:p><w:r>$props<w:t xml:space=\"preserve\">${esc(text)}</w:t></w:r></w:p>"
    }

    /** Excel: one sheet per page; amounts become real numbers so they can be summed. */
    fun xlsx(sheets: List<Pair<String, List<List<String>>>>): ByteArray {
        val list = sheets.ifEmpty { listOf("Page 1" to emptyList()) }
        val names = uniqueSheetNames(list.map { it.first })
        val parts = mutableListOf<Pair<String, String>>()
        val overrides = StringBuilder("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        val sheetTags = StringBuilder()
        val rels = StringBuilder()
        list.forEachIndexed { i, (_, rows) ->
            val n = i + 1
            overrides.append("<Override PartName=\"/xl/worksheets/sheet$n.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            sheetTags.append("<sheet name=\"${esc(names[i])}\" sheetId=\"$n\" r:id=\"rId$n\"/>")
            rels.append("<Relationship Id=\"rId$n\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet$n.xml\"/>")
            parts += "xl/worksheets/sheet$n.xml" to sheetXml(rows)
        }
        return zip(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>$overrides</Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>$sheetTags</sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$rels</Relationships>""",
            *parts.toTypedArray()
        )
    }

    private fun sheetXml(rows: List<List<String>>): String {
        val data = StringBuilder()
        rows.forEachIndexed { r, cells ->
            data.append("<row r=\"${r + 1}\">")
            cells.forEachIndexed { c, value ->
                val ref = column(c) + (r + 1)
                val num = TableLayout.number(value)
                if (num != null) data.append("<c r=\"$ref\"><v>${formatNumber(num)}</v></c>")
                else data.append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(value)}</t></is></c>")
            }
            data.append("</row>")
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$data</sheetData></worksheet>"""
    }

    private fun formatNumber(v: Double): String =
        if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()

    /** 0 → A, 25 → Z, 26 → AA. */
    fun column(index: Int): String {
        var i = index + 1
        val sb = StringBuilder()
        while (i > 0) { val m = (i - 1) % 26; sb.insert(0, ('A' + m)); i = (i - 1) / 26 }
        return sb.toString()
    }

    /** Excel sheet names: max 31 chars, no []:*?/\ , unique. */
    fun uniqueSheetNames(raw: List<String>): List<String> {
        val used = mutableSetOf<String>()
        return raw.mapIndexed { i, name ->
            var base = name.replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().take(31).ifBlank { "Page ${i + 1}" }
            var candidate = base; var n = 2
            while (!used.add(candidate.lowercase())) { val suffix = " ($n)"; candidate = base.take(31 - suffix.length) + suffix; n++ }
            candidate
        }
    }

    /** XML-escape and drop characters XML 1.0 does not allow. */
    fun esc(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\t' || ch == '\n' || ch == '\r' || ch >= ' ' -> if (ch != '￾' && ch != '￿') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            for ((name, content) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(content.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}
