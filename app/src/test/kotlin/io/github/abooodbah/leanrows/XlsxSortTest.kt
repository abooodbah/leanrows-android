package io.github.abooodbah.leanrows

import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

/**
 * Sorting an .xlsx sheet, as desktop LeanRows 0.8.0 does it
 * (crates/leanrows-core/tests/xlsx_sort.rs at the v0.8.0 tag), on the phone's
 * way of showing a sheet: the app writes the sheet as CSV into its cache, one
 * record per row with the text it shows, and sorts that copy as it sorts any
 * CSV file. The desktop's own workbooks are in the fixtures under the same
 * names. Text order compares the text the phone shows, which differs from
 * the desktop's for two 1900 dates (see docs/XLSX.md); text order ascending
 * is the same as the desktop's for the Types sheet. Numeric order uses the
 * stored values, as on the desktop: numbers by their value, dates and times
 * by their serial, then booleans, errors and other text in text order, then
 * empty cells.
 */
class XlsxSortTest {
    private val fixtures = File("src/sharedTest/fixtures/xlsx")
    private val folder: File = Files.createTempDirectory("leanrows-xlsx-sort-test").toFile()

    @After fun cleanUp() {
        folder.deleteRecursively()
    }

    /** Sheet [sheet] of [name] as the app shows it: its CSV copy. */
    private fun sheet(name: String, sheet: Int): Table {
        val copy = ByteArrayOutputStream()
        XlsxBook.open(File(fixtures, name)).use { book -> book.writeCsv(sheet, copy) }
        val table = Table(ByteArraySource(copy.toByteArray()), Format.CSV)
        assertTrue(table.scan())
        return table
    }

    private fun sort(table: Table, column: Int, mode: SortMode = SortMode.TEXT, descending: Boolean = false): SortedOrder =
        Sorter(table.source, table.format, SortRequest(column, mode, descending), File(folder, "sort")).run()

    private fun ranks(order: SortedOrder): List<Long> = (0 until order.count).map { order.rowAt(it) }

    /** Sheet [sheet] of [name] in numeric order, with its keys read from the workbook's stored values. */
    private fun sortNumbers(
        name: String,
        sheet: Int,
        column: Int,
        descending: Boolean = false,
        cancelled: () -> Boolean = { false },
    ): SortedOrder {
        val table = sheet(name, sheet)
        return XlsxBook.open(File(fixtures, name)).use { book ->
            Sorter(table.source, table.format, SortRequest(column, SortMode.NUMERIC, descending), File(folder, "sort"), keys = book.sortKeys(sheet))
                .run(cancelled)
        }
    }

    /** Open files under [where], deleted or not, as /proc/self/fd sees them. */
    private fun openFiles(where: File): Int {
        val path = where.canonicalPath + "/"
        return File("/proc/self/fd").listFiles().orEmpty().count { link ->
            try {
                Files.readSymbolicLink(link.toPath()).toString().startsWith(path)
            } catch (ignored: Exception) {
                false
            }
        }
    }

    // Column B of the Types sheet of openpyxl-features.xlsx, by row from 0,
    // as the phone shows it: 0 "value", 1 "plain text", 2 "42", 3 "0.3",
    // 4 "-1.5e-10", 5 "TRUE", 6 "FALSE", 7 "2024-02-29",
    // 8 "2024-02-29 13:45:30", 9 "06:30:15", 10 "1999-12-31", 11 "2000-01-01",
    // 12 "0.25", 13 "12345", 14 "#DIV/0!", 15 "" (a formula without a cached
    // value), 16 "line1\nline2\ttab  two spaces ", 17 "12:00:00",
    // 18 "bold and plain", 19 "1900-02-28", 20 "1900-03-01" (serial 60),
    // 21 "1900-03-01", 22 "1899-12-31" (serial 0), 23 "-1",
    // 24 "2024-03-01 00:00:00", 25 "007".

    @Test fun textOrderComparesTheShownText() {
        val table = sheet("openpyxl-features.xlsx", 0)
        // The desktop's expected order.
        sort(table, 1).use { order ->
            assertEquals(listOf<Long>(15, 14, 23, 4, 12, 3, 25, 9, 13, 17, 22, 19, 20, 21, 10, 11, 7, 8, 24, 2, 6, 5, 18, 16, 1, 0), ranks(order))
        }
        // Descending reverses the text; equal text keeps the sheet's order and
        // the empty cell stays last, as in a CSV file.
        sort(table, 1, descending = true).use { order ->
            assertEquals(listOf<Long>(0, 1, 16, 18, 5, 6, 2, 24, 8, 7, 11, 10, 20, 21, 19, 22, 17, 13, 9, 25, 3, 12, 4, 23, 14, 15), ranks(order))
        }
    }

    @Test fun numericOrderUsesStoredNumbersSoDatesSortInTimeOrder() {
        // The desktop's expected orders. Numbers first: dates, times and
        // date-times by their serial, text that reads as a number ("007") as
        // that number. Then text, booleans and errors in text order, then the
        // empty cell.
        sortNumbers("openpyxl-features.xlsx", 0, 1).use { order ->
            assertEquals(listOf<Long>(23, 4, 22, 12, 9, 3, 17, 25, 2, 19, 20, 21, 13, 10, 11, 7, 8, 24, 14, 6, 5, 18, 16, 1, 0, 15), ranks(order))
        }
        // Descending reverses the numbers and the text; the empty cell stays last.
        sortNumbers("openpyxl-features.xlsx", 0, 1, descending = true).use { order ->
            assertEquals(listOf<Long>(24, 8, 7, 11, 10, 13, 21, 20, 19, 2, 25, 17, 3, 9, 12, 22, 4, 23, 0, 1, 16, 18, 5, 6, 14, 15), ranks(order))
        }
    }

    @Test fun numericOrderShowsTheShownCells() {
        sortNumbers("openpyxl-features.xlsx", 0, 1).use { order ->
            assertEquals(listOf("negative serial", "-1"), order.rows(0, 1)[0].cells)
            // Serials 0, 59, 60 and 61 in time order, shown as the phone shows them.
            val serials = listOf(2L, 9L, 10L, 11L).map { order.rows(it, 1)[0] }
            assertEquals(listOf("1899-12-31", "1900-02-28", "1900-03-01", "1900-03-01"), serials.map { it.cells[1] })
            assertEquals(listOf(23L, 20L, 21L, 22L), serials.map { it.number })
            assertEquals(listOf("datetime", "2024-02-29 13:45:30"), order.rows(16, 1)[0].cells)
        }
    }

    @Test fun aWorkbookWith1904DatesSortsByItsSerials() {
        // date-1904.xlsx: 0 "Day", 1 2026-01-01, 2 1904-01-02 (serial 1).
        sortNumbers("date-1904.xlsx", 0, 0).use { order -> assertEquals(listOf<Long>(2, 1, 0), ranks(order)) }
        // Descending reverses the dates; the text title still follows them.
        sortNumbers("date-1904.xlsx", 0, 0, descending = true).use { order -> assertEquals(listOf<Long>(1, 2, 0), ranks(order)) }
    }

    @Test fun aLargeSheetSortsByItsStoredNumbers() {
        // Column F of large-weather.xlsx, the temperature, as stored numbers;
        // the title "temperature_c" is text and follows them.
        val expected = File(fixtures, "expected/large-weather.xlsx.0.jsonl").readLines().map { JSONArray(it).getString(5) }
        val numbers = expected.map { it.toBigDecimalOrNull() }
        for (descending in listOf(false, true)) {
            val want = expected.indices.sortedWith { a, b ->
                val x = numbers[a]
                val y = numbers[b]
                when {
                    x == null || y == null -> (x == null).compareTo(y == null)
                    descending -> y.compareTo(x)
                    else -> x.compareTo(y)
                }
            }.map { it.toLong() }
            sortNumbers("large-weather.xlsx", 0, 5, descending).use { order -> assertEquals("descending $descending", want, ranks(order)) }
        }
    }

    @Test fun sortedRowsKeepTheirShownCells() {
        val table = sheet("openpyxl-features.xlsx", 0)
        sort(table, 1).use { order ->
            assertEquals(listOf("formula without cached value", ""), order.rows(0, 1)[0].cells)
            assertEquals(listOf("rounds to next day", "2024-03-01 00:00:00"), order.rows(18, 1)[0].cells)
            assertEquals(listOf("whitespace", "line1\\nline2\\ttab  two spaces "), order.rows(23, 1)[0].cells)
            assertEquals(17L, order.rows(23, 1)[0].number)
        }
    }

    @Test fun rowsThatAreNotStoredSortAsEmptyRows() {
        // The Sparse sheet stores A1 "top-left", C3, J10, BR12 and A1048576
        // "last row"; every other row is empty.
        val table = sheet("openpyxl-features.xlsx", 1)
        assertEquals(1_048_576L, table.rowCount)
        sort(table, 0, descending = true).use { order ->
            assertEquals(1_048_576L, order.count)
            assertEquals(listOf(0L, 1_048_575L, 1L, 2L), (0L until 4L).map { order.rowAt(it) })
            assertEquals(listOf("top-left"), order.rows(0, 1)[0].cells)
            assertEquals(listOf("last row"), order.rows(1, 1)[0].cells)
            assertEquals(listOf("", "", "C3"), order.rows(3, 1)[0].cells.take(3))
            // Empty keys last, in the sheet's order.
            assertEquals(1_048_574L, order.rowAt(1_048_575))
        }
    }

    @Test fun quotesCommasAndLineBreaksInKeysKeepOneRecordPerRow() {
        // Column A of edited-sort-quotes.xlsx: 0 `say "hi"`, 1 `a,b`,
        // 2 `line1\nline2`, 3 `"quoted"`, 4 `plain`, 5 `x"`.
        val table = sheet("edited-sort-quotes.xlsx", 0)
        assertEquals(6L, table.rowCount)
        sort(table, 0).use { order -> assertEquals(listOf<Long>(3, 1, 2, 4, 0, 5), ranks(order)) }
    }

    @Test fun workbookKeysSortAsUtf8() {
        // Column A of edited-sort-utf8.xlsx: 0 é, 1 Ä, 2 Ω, 3 a. As UTF-8 text
        // the order is a, Ä, é, Ω; the same bytes read as Windows-1252 would
        // put é before Ä. A sheet's copy is always UTF-8, whatever its bytes
        // would make the encoding check say.
        val table = sheet("edited-sort-utf8.xlsx", 0)
        assertEquals(TextEncoding.UTF8, table.format.encoding)
        sort(table, 0).use { order -> assertEquals(listOf<Long>(3, 1, 0, 2), ranks(order)) }
    }

    @Test fun aLargeSheetSortsStablyByItsShownText() {
        // large-weather.xlsx: 100,001 rows; its expected cells come from
        // tools/xlsx-fixtures/oracle.py, which reads the raw XML.
        val expected = File(fixtures, "expected/large-weather.xlsx.0.jsonl").readLines().map { line ->
            JSONArray(line).let { array -> List(array.length()) { array.getString(it) } }
        }
        val table = sheet("large-weather.xlsx", 0)
        assertEquals(expected.size.toLong(), table.rowCount)
        for ((column, descending) in listOf(9 to false, 5 to true)) {
            val keys = expected.map { it.getOrElse(column) { "" }.toByteArray() }
            val byText = Comparator<Int> { a, b -> compareBytes(keys[a], keys[b]) }
            val want = expected.indices.sortedWith { a, b ->
                val empty = keys[a].isEmpty().compareTo(keys[b].isEmpty())
                when {
                    empty != 0 -> empty
                    descending -> byText.compare(b, a)
                    else -> byText.compare(a, b)
                }
            }.map { it.toLong() }
            sort(table, column, descending = descending).use { order -> assertEquals("column $column", want, ranks(order)) }
        }
    }

    @Test fun theSortFilesAreClosedWithTheOrderAndOnCancel() {
        val table = sheet("large-weather.xlsx", 0)
        val sortFolder = File(folder, "sort")
        val order = sort(table, 1)
        // Unlinked as soon as they are open: nothing is left in the folder,
        // and the space comes back when the order is closed.
        assertEquals(emptyList<String>(), sortFolder.list()!!.toList())
        assertTrue("open sort files: ${openFiles(sortFolder)}", openFiles(sortFolder) > 0)
        order.close()
        assertEquals(0, openFiles(sortFolder))

        var checks = 0
        try {
            Sorter(table.source, table.format, SortRequest(1, SortMode.TEXT, false), sortFolder, SortLimits(runBytes = Sorter.MAX_ENTRY * 64))
                .run(cancelled = { ++checks > 3 })
            fail("the sort was not cancelled")
        } catch (expected: SortCancelled) {
        }
        assertEquals(0, openFiles(sortFolder))
        assertEquals(emptyList<String>(), sortFolder.list()!!.toList())

        // Numeric order writes the stored values to a file of its own first:
        // it is closed with the sort, and when the sort is cancelled while it
        // is written.
        sortNumbers("large-weather.xlsx", 0, 5).use { assertTrue(openFiles(sortFolder) > 0) }
        assertEquals(0, openFiles(sortFolder))
        checks = 0
        try {
            sortNumbers("large-weather.xlsx", 0, 5, cancelled = { ++checks > 1_000 }).close()
            fail("the sort was not cancelled")
        } catch (expected: SortCancelled) {
        }
        assertEquals(0, openFiles(sortFolder))
        assertEquals(emptyList<String>(), sortFolder.list()!!.toList())
    }

    private fun compareBytes(a: ByteArray, b: ByteArray): Int {
        for (index in 0 until minOf(a.size, b.size)) {
            val difference = (a[index].toInt() and 0xFF) - (b[index].toInt() and 0xFF)
            if (difference != 0) return difference
        }
        return a.size - b.size
    }
}
