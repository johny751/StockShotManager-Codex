package com.stockshot.manager.util

import com.stockshot.manager.data.StockListEntry
import com.stockshot.manager.data.entity.StockRecord
import com.stockshot.manager.data.filterMarkCategories
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpreadsheetExportUtilsTest {
    private val imageRoot = File("spreadsheet-test-images").absoluteFile

    private fun entry(code: String, date: String, marked: Boolean) = StockListEntry(
        record = StockRecord(
            stockCode = code,
            stockName = "测试股票",
            date = date,
            buyPrice = 12.5,
            sellPrice = 15.0,
            profitRate = 20.0,
            imagePath = File(imageRoot, "$code/$date.webp").absolutePath,
            remarks = "=HYPERLINK(\"https://example.invalid\",\"open\")\n<a>&备注",
        ),
        isMarked = marked,
    )

    @Test
    fun markCategoryFilterIncludesBothByDefaultAndCanSelectEitherGroup() {
        val rows = listOf(
            entry("000001", "2026-09-01", marked = true),
            entry("600000", "2026-09-02", marked = false),
        )

        assertEquals(rows, rows.filterMarkCategories(includeMarked = true, includeUnmarked = true))
        assertEquals(listOf(rows[0]), rows.filterMarkCategories(includeMarked = true, includeUnmarked = false))
        assertEquals(listOf(rows[1]), rows.filterMarkCategories(includeMarked = false, includeUnmarked = true))
        assertTrue(rows.filterMarkCategories(includeMarked = false, includeUnmarked = false).isEmpty())
    }

    @Test
    fun workbookKeepsStockCodesAndRemarksAsEscapedTextNotFormulas() {
        val bytes = SpreadsheetExportUtils.buildXlsx(listOf(entry("000001", "2026-09-01", marked = true)))
        val files = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            buildMap {
                while (true) {
                    val item = zip.nextEntry ?: break
                    put(item.name, zip.readBytes().toString(Charsets.UTF_8))
                }
            }
        }
        val sheet = files.getValue("xl/worksheets/sheet1.xml")

        assertTrue(files.containsKey("[Content_Types].xml"))
        assertTrue(sheet.contains("<t xml:space=\"preserve\">000001</t>"))
        assertTrue(sheet.contains("=HYPERLINK(&quot;https://example.invalid&quot;"))
        assertTrue(sheet.contains("&lt;a&gt;&amp;备注"))
        assertTrue(sheet.contains("<t xml:space=\"preserve\">是</t>"))
        assertTrue(sheet.contains("<autoFilter ref=\"A1:H2\"/>"))
        assertFalse(sheet.contains("<f>"))
        assertFalse(sheet.contains("<f "))
    }
}
