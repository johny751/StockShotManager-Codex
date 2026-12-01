package com.stockshot.manager.util

import android.content.Context
import android.net.Uri
import com.stockshot.manager.data.StockListEntry
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a small, dependency-free Excel workbook for the date-list export. */
object SpreadsheetExportUtils {
    const val MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private val headers = listOf("证券代码", "日期", "股票名称", "买入价", "卖出价", "获利比例(%)", "备注", "加星")

    fun buildXlsx(entries: List<StockListEntry>): ByteArray = ByteArrayOutputStream().use { output ->
        writeWorkbook(output, entries)
        output.toByteArray()
    }

    fun writeXlsxToUri(context: Context, uri: Uri, entries: List<StockListEntry>): Boolean {
        return try {
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw java.io.IOException("无法打开所选文件")
            writeWorkbook(output, entries)
            true
        } catch (e: Exception) {
            AppLogger.e("Export", "写 Excel 列表失败", e)
            false
        }
    }

    private fun writeWorkbook(output: OutputStream, entries: List<StockListEntry>) {
        ZipOutputStream(output).use { zip ->
            addEntry(zip, "[Content_Types].xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>
            """.trimIndent())
            addEntry(zip, "_rels/.rels", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
            """.trimIndent())
            addEntry(zip, "xl/workbook.xml", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="股票列表" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
            """.trimIndent())
            addEntry(zip, "xl/_rels/workbook.xml.rels", """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>
            """.trimIndent())
            addEntry(zip, "xl/worksheets/sheet1.xml", buildSheet(entries))
        }
    }

    private fun buildSheet(entries: List<StockListEntry>): String = buildString {
        val lastRow = entries.size + 1
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        append("<dimension ref=\"A1:H$lastRow\"/>")
        append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/><selection pane=\"bottomLeft\" activeCell=\"A2\" sqref=\"A2\"/></sheetView></sheetViews>")
        append("<sheetFormatPr defaultRowHeight=\"15\"/><cols>")
        listOf(14, 13, 24, 14, 14, 16, 36, 10).forEachIndexed { index, width ->
            append("<col min=\"${index + 1}\" max=\"${index + 1}\" width=\"$width\" customWidth=\"1\"/>")
        }
        append("</cols><sheetData><row r=\"1\">")
        headers.forEachIndexed { index, value -> append(inlineCell(cellRef(index, 1), value)) }
        append("</row>")
        entries.forEachIndexed { index, entry ->
            val row = index + 2
            val record = entry.record
            append("<row r=\"$row\">")
            append(inlineCell(cellRef(0, row), record.stockCode))
            append(inlineCell(cellRef(1, row), record.date))
            append(inlineCell(cellRef(2, row), record.stockName.orEmpty()))
            append(numberCell(cellRef(3, row), record.buyPrice))
            append(numberCell(cellRef(4, row), record.sellPrice))
            append(numberCell(cellRef(5, row), record.profitRate))
            append(inlineCell(cellRef(6, row), record.remarks))
            append(inlineCell(cellRef(7, row), if (entry.isMarked) "是" else "否"))
            append("</row>")
        }
        append("</sheetData><autoFilter ref=\"A1:H$lastRow\"/></worksheet>")
    }

    private fun inlineCell(ref: String, value: String): String =
        "<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(value)}</t></is></c>"

    private fun numberCell(ref: String, value: Double): String =
        "<c r=\"$ref\"><v>${value.takeIf { it.isFinite() }?.toString() ?: "0"}</v></c>"

    private fun cellRef(column: Int, row: Int): String {
        var n = column + 1
        val name = StringBuilder()
        while (n > 0) {
            val remainder = (n - 1) % 26
            name.append(('A'.code + remainder).toChar())
            n = (n - 1) / 26
        }
        return name.reverse().append(row).toString()
    }

    private fun xmlEscape(value: String): String = buildString(value.length) {
        value.forEach { char ->
            when {
                char == '&' -> append("&amp;")
                char == '<' -> append("&lt;")
                char == '>' -> append("&gt;")
                char == '"' -> append("&quot;")
                char == '\'' -> append("&apos;")
                char == '\t' || char == '\n' || char == '\r' || char >= ' ' -> append(char)
                else -> append('\uFFFD')
            }
        }
    }

    private fun addEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }
}
