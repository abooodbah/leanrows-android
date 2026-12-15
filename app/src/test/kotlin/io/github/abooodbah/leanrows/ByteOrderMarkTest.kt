package io.github.abooodbah.leanrows

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * A UTF-8 byte order mark at byte 0 is not data, as in desktop LeanRows
 * 0.8.0 (scan.rs, document_engine.rs): no record, field, sort key or Find
 * match includes it, and a quote right after it opens the first field. Part
 * of a mark, or a mark later in the file, is data like any other byte. The
 * inputs are the desktop tests' own.
 */
class ByteOrderMarkTest {
    private val folder: File = Files.createTempDirectory("leanrows-bom-test").toFile()

    @After fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun bytes(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    /** A file that hands out at most [chunk] bytes a read, as a slow source may. */
    private class ShortReads(private val bytes: ByteArray, private val chunk: Int) : ByteSource {
        override val size: Long get() = bytes.size.toLong()

        override fun read(position: Long, into: ByteArray, offset: Int, length: Int): Int {
            if (position >= bytes.size) return -1
            val count = minOf(length, chunk, bytes.size - position.toInt())
            System.arraycopy(bytes, position.toInt(), into, offset, count)
            return count
        }
    }

    /** The records of [input] as the table's scan finds them, read [chunk] bytes at a time. */
    private fun spans(input: ByteArray, format: Format, chunk: Int): List<Pair<Long, Long>> {
        val source = ShortReads(input, chunk)
        val start = startAfterMark(source)
        val scanner = RecordScanner(format, start)
        val spans = mutableListOf<Pair<Long, Long>>()
        val buffer = ByteArray(chunk)
        var position = start
        while (true) {
            val read = source.read(position, buffer, 0, buffer.size)
            if (read <= 0) break
            scanner.feed(buffer, 0, read) { from, to -> spans += from to to; true }
            position += read
        }
        scanner.finish { from, to -> spans += from to to; true }
        return spans
    }

    private fun records(input: ByteArray, format: Format, chunk: Int): List<String> =
        spans(input, format, chunk).map { (start, end) -> String(input, start.toInt(), (end - start).toInt(), Charsets.ISO_8859_1) }

    @Test fun aByteOrderMarkIsNotPartOfTheFirstCsvRecord() {
        val input = bytes("\u00EF\u00BB\u00BF\"a,b\",c\n\"line1\nline2\",x\nlast")
        for (chunk in 1..input.size) {
            assertEquals("chunk $chunk", listOf("\"a,b\",c", "\"line1\nline2\",x", "last"), records(input, Format.CSV, chunk))
            assertEquals("chunk $chunk", 3L, spans(input, Format.CSV, chunk)[0].first)
        }
    }

    @Test fun aByteOrderMarkIsNotPartOfTheFirstLine() {
        val input = bytes("\u00EF\u00BB\u00BFfirst\r\nsecond")
        for (chunk in 1..input.size) {
            assertEquals("chunk $chunk", listOf("first", "second"), records(input, Format.LOG, chunk))
        }
    }

    @Test fun otherByteOrderMarkBytesStayData() {
        val cases = listOf(
            "\u00EF\u00BBx,y\n" to listOf("\u00EF\u00BBx,y"),
            "\u00EF\"q\nr\"\n" to listOf("\u00EF\"q", "r\""),
            "\u00EF" to listOf("\u00EF"),
            "\u00EF\u00BB" to listOf("\u00EF\u00BB"),
            "x\n\u00EF\u00BB\u00BFy\n" to listOf("x", "\u00EF\u00BB\u00BFy"),
            "\u00EF\u00BB\u00BF\u00EF\u00BB\u00BF\n" to listOf("\u00EF\u00BB\u00BF"),
        )
        for ((text, expected) in cases) {
            val input = bytes(text)
            for (chunk in 1..input.size) {
                assertEquals("$text by $chunk", expected, records(input, Format.CSV, chunk))
                assertEquals("$text by $chunk", expected.size, records(input, Format.LOG, chunk).size)
            }
        }
    }

    @Test fun aFileHoldingOnlyAByteOrderMarkHasNoRecords() {
        for (chunk in 1..3) {
            assertEquals(emptyList<Pair<Long, Long>>(), spans(bytes("\u00EF\u00BB\u00BF"), Format.CSV, chunk))
            assertEquals(emptyList<Pair<Long, Long>>(), spans(bytes("\u00EF\u00BB\u00BF"), Format.LOG, chunk))
            assertEquals(listOf(3L to 3L), spans(bytes("\u00EF\u00BB\u00BF\n"), Format.CSV, chunk))
        }
    }

    private fun fixture(name: String) = File("src/sharedTest/fixtures/desktop/$name").readBytes()

    @Test fun theMarkIsNotShownAndAQuoteAfterItOpens() {
        val table = Table(ByteArraySource(fixture("inline-bom-quoted.csv")), Format.CSV).also { it.scan() }
        assertEquals(3L, table.rowCount)
        val plain = Table(ByteArraySource(bytes("\"a,b\",c\n\"line1\nline2\",x\nlast,row\n")), Format.CSV)
        assertEquals(listOf("a,b", "c"), table.rows(0, 1).single().cells)
        assertEquals(plain.rows(0, 3).map { it.cells }, table.rows(0, 3).map { it.cells })
        // Rows read before the scan has seen the file are the same.
        val unscanned = Table(ByteArraySource(fixture("inline-bom-quoted.csv")), Format.CSV)
        assertEquals(listOf("a,b", "c"), unscanned.rows(0, 1).single().cells)
        // A file read a byte at a time is the same.
        val slow = Table(ShortReads(fixture("inline-bom-quoted.csv"), 1), Format.CSV).also { it.scan() }
        assertEquals(table.rows(0, 3).map { it.cells }, slow.rows(0, 3).map { it.cells })

        val log = Table(ByteArraySource(fixture("inline-bom.log")), Format.LOG).also { it.scan() }
        assertEquals(listOf("first line"), log.rows(0, 1).single().cells)

        val onlyMark = Table(ByteArraySource(bytes("\u00EF\u00BB\u00BF")), Format.CSV).also { it.scan() }
        assertEquals(0L, onlyMark.rowCount)
    }

    @Test fun sortingDoesNotSeeTheMark() {
        // With the mark in its key, row 1 would sort after "b".
        val input = bytes("\u00EF\u00BB\u00BFa\nb\n")
        Sorter(ByteArraySource(input), Format.CSV, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf(0L, 1L), (0 until order.count).map { order.rowAt(it) })
            assertEquals(listOf("a"), order.rows(0, 1).single().cells)
        }
        // A quoted first field after the mark loses its quotes for the key, as any other.
        val quoted = bytes("\u00EF\u00BB\u00BF\"c\",1\n\"b\",2\n")
        Sorter(ByteArraySource(quoted), Format.CSV, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf(1L, 0L), (0 until order.count).map { order.rowAt(it) })
        }
        // Part of a mark is data, and part of the key: these bytes sort after "b".
        val part = bytes("\u00EF\u00BBa\nb\n")
        Sorter(ByteArraySource(part), Format.CSV, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf(1L, 0L), (0 until order.count).map { order.rowAt(it) })
        }
        val numbers = bytes("\u00EF\u00BB\u00BF10\n9\n")
        Sorter(ByteArraySource(numbers), Format.CSV, SortRequest(0, SortMode.NUMERIC, false), folder).run().use { order ->
            assertEquals(listOf(1L, 0L), (0 until order.count).map { order.rowAt(it) })
        }
    }

    @Test fun rowsSortedByKeysOfTheirOwnDoNotSeeTheMark() {
        // A sheet's numeric order reads its keys from a file of their own and each
        // sorted row from the sheet's CSV copy, which starts after a mark as the table does.
        val input = bytes("\u00EF\u00BB\u00BFa,2\nb,1\n")
        val keys = SortKeys { _, out, _ -> out.write("2\n1\n".toByteArray()) }
        Sorter(ByteArraySource(input), Format.CSV, SortRequest(1, SortMode.NUMERIC, false), folder, keys = keys).run().use { order ->
            assertEquals(listOf(1L, 0L), (0 until order.count).map { order.rowAt(it) })
            assertEquals(listOf(listOf("b", "1"), listOf("a", "2")), order.rows(0, 2).map { it.cells })
        }
    }

    @Test fun findDoesNotSeeTheMark() {
        val mark = "\uFEFF"
        val table = Table(ByteArraySource(fixture("inline-bom-quoted.csv")), Format.CSV).also { it.scan() }
        assertNull(Finder(table).next(mark, true, -1))
        assertNull(Finder(table).next(mark + "\"a", true, -1))
        assertEquals(0L, Finder(table).next("\"a,b", true, -1)?.row)
        assertNull(Finder(table).previous(mark, true, Long.MAX_VALUE))
        // Read before the scan has indexed anything, the start is the same.
        val unscanned = Table(ByteArraySource(fixture("inline-bom-quoted.csv")), Format.CSV)
        assertNull(Finder(unscanned).next(mark, true, -1))
        // A mark later in the file is data, and Find finds it.
        val later = Table(ByteArraySource(bytes("x\n\u00EF\u00BB\u00BFy\n")), Format.CSV).also { it.scan() }
        assertEquals(1L, Finder(later).next(mark, true, -1)?.row)
    }
}
