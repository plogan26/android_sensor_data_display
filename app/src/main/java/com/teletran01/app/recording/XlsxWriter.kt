package com.teletran01.app.recording

import java.io.BufferedWriter
import java.io.Closeable
import java.io.OutputStream
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MAX_NAME = 31
private const val EPOCH_AS_EXCEL_DAY = 25569.0 // 1970-01-01
private const val DAY_MS = 86_400_000.0
private const val HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PKG = "http://schemas.openxmlformats.org/package/2006"
private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"

/**
 * Minimal streaming .xlsx writer: rows go straight to [out], so file size is not limited by memory.
 * The first column of every sheet is a date/time.
 */
class XlsxWriter(
    out: OutputStream,
    private val maxRows: Int = 1_048_576, // Excel's limit, header included
) : Closeable {
    private val zip = ZipOutputStream(out)
    private val writer: BufferedWriter = zip.bufferedWriter()
    private val names = mutableListOf<String>()
    private var title = ""
    private var headers = emptyList<String>()
    private var rowNumber = 0
    private var sheetOpen = false

    fun beginSheet(title: String, headers: List<String>) {
        endSheet()
        this.title = title
        this.headers = headers
        names += uniqueName(title)
        beginEntry("xl/worksheets/sheet${names.size}.xml")
        writer.write(
            """$HEAD<worksheet xmlns="$MAIN"><sheetViews><sheetView workbookViewId="0">""" +
                """<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""" +
                """</sheetView></sheetViews><cols><col min="1" max="${headers.size}" """ +
                """width="22" customWidth="1"/></cols><sheetData>""",
        )
        sheetOpen = true
        rowNumber = 1
        writer.write("""<row r="1">""")
        headers.forEachIndexed { i, header -> text(i, header, style = 2) }
        writer.write("</row>")
    }

    /** Values are Number, String or null (blank). Continues on a new sheet when one is full. */
    fun row(epochMs: Long, values: List<Any?>, zone: TimeZone) {
        if (rowNumber == maxRows) beginSheet(title, headers)
        rowNumber++
        // Excel dates carry no time zone, so store local wall-clock time.
        val day = (epochMs + zone.getOffset(epochMs)) / DAY_MS + EPOCH_AS_EXCEL_DAY
        writer.write("""<row r="$rowNumber"><c r="A$rowNumber" s="1"><v>$day</v></c>""")
        values.forEachIndexed { i, value ->
            when (value) {
                null -> Unit
                is Number -> writer.write("""<c r="${cell(i + 1)}"><v>$value</v></c>""")
                else -> text(i + 1, value.toString(), style = 0)
            }
        }
        writer.write("</row>")
    }

    override fun close() {
        if (names.isEmpty()) beginSheet("Empty", listOf("Date/time"))
        endSheet()
        val ids = names.indices.map { it + 1 }
        entry(
            "xl/workbook.xml",
            """<workbook xmlns="$MAIN" xmlns:r="$REL"><sheets>""" +
                ids.joinToString("") {
                    """<sheet name="${escape(names[it - 1])}" sheetId="$it" r:id="rId$it"/>"""
                } + "</sheets></workbook>",
        )
        entry(
            "xl/_rels/workbook.xml.rels",
            """<Relationships xmlns="$PKG/relationships">""" +
                ids.joinToString("") {
                    """<Relationship Id="rId$it" Type="$REL/worksheet" """ +
                        """Target="worksheets/sheet$it.xml"/>"""
                } +
                """<Relationship Id="rId${ids.size + 1}" Type="$REL/styles" """ +
                """Target="styles.xml"/></Relationships>""",
        )
        // Cell styles by index: 0 plain, 1 date/time, 2 bold header.
        entry(
            "xl/styles.xml",
            """<styleSheet xmlns="$MAIN"><numFmts count="1"><numFmt numFmtId="164" """ +
                """formatCode="yyyy\-mm\-dd\ hh:mm:ss"/></numFmts><fonts count="2">""" +
                """<font><sz val="11"/><name val="Calibri"/></font>""" +
                """<font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
                """<fills count="2"><fill><patternFill patternType="none"/></fill>""" +
                """<fill><patternFill patternType="gray125"/></fill></fills>""" +
                """<borders count="1"><border/></borders>""" +
                """<cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="3">""" +
                """<xf xfId="0"/><xf numFmtId="164" xfId="0" applyNumberFormat="1"/>""" +
                """<xf fontId="1" xfId="0" applyFont="1"/></cellXfs>""" +
                """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/>""" +
                """</cellStyles></styleSheet>""",
        )
        entry(
            "_rels/.rels",
            """<Relationships xmlns="$PKG/relationships"><Relationship Id="rId1" """ +
                """Type="$REL/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
        )
        entry(
            "[Content_Types].xml",
            """<Types xmlns="$PKG/content-types"><Default Extension="rels" """ +
                """ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                """<Override PartName="/xl/workbook.xml" ContentType="$TYPE.sheet.main+xml"/>""" +
                """<Override PartName="/xl/styles.xml" ContentType="$TYPE.styles+xml"/>""" +
                ids.joinToString("") {
                    """<Override PartName="/xl/worksheets/sheet$it.xml" """ +
                        """ContentType="$TYPE.worksheet+xml"/>"""
                } + "</Types>",
        )
        writer.close()
    }

    private fun endSheet() {
        if (!sheetOpen) return
        writer.write("</sheetData></worksheet>")
        endEntry()
        sheetOpen = false
    }

    private fun entry(path: String, body: String) {
        beginEntry(path)
        writer.write(HEAD + body)
        endEntry()
    }

    private fun beginEntry(path: String) = zip.putNextEntry(ZipEntry(path))

    private fun endEntry() {
        writer.flush()
        zip.closeEntry()
    }

    private fun text(column: Int, value: String, style: Int) = writer.write(
        """<c r="${cell(column)}" s="$style" t="inlineStr"><is>""" +
            """<t xml:space="preserve">${escape(value)}</t></is></c>""",
    )

    private fun cell(column: Int) = "${'A' + column}$rowNumber"

    /** Excel allows 31 characters, bans some, and compares names ignoring case. */
    private fun uniqueName(title: String): String {
        val base = title.replace(Regex("[\\[\\]:*?/\\\\]"), "-").trim().trim('\'').ifBlank { "Sheet" }
        return generateSequence(1) { it + 1 }
            .map { n ->
                val suffix = if (n == 1) "" else " ($n)"
                base.take(MAX_NAME - suffix.length).trimEnd('\'') + suffix
            }
            .first { name -> names.none { it.equals(name, ignoreCase = true) } }
    }

    private fun escape(text: String) = text
        .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFE\\uFFFF]"), "")
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
