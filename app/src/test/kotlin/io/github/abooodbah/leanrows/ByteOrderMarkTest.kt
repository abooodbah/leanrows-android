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

    private fun spans(input: ByteArray, format: Format, chunk: Int, start: Long = 0): List<Pair<Long, Long>> {
        val scanner = RecordScanner(format, start)
        val spans = mutableListOf<Pair<Long, Long>>()
        var index = 0
        while (index < input.size) {
            val length = minOf(chunk, input.size - index)
            scanner.feed(input, index, length) { from, to -> spans += from to to; true }
            index += length
        }
        scanner.finish { from, to -> spans += from to to; true }
        return spans
    }

    private fun records(input: ByteArray, format: Format, chunk: Int): List<String> =
        spans(input, format, chunk).map { (start, end) -> String(input, start.toInt(), (end - start).toInt(), Charsets.ISO_8859_1) }

    @Test fun aByteOrderMarkIsNotPartOfTheFirstCsvRecord() {
        val input = bytes("ï»¿\"a,b\",c\n\"line1\nline2\",x\nlast")
        for (chunk in 1..input.size) {
            assertEquals("chunk $chunk", listOf("\"a,b\",c", "\"line1\nline2\",x", "last"), records(input, Format.CSV, chunk))
            assertEquals("chunk $chunk", 3L, spans(input, Format.CSV, chunk)[0].first)
        }
    }

    @Test fun aByteOrderMarkIsNotPartOfTheFirstLine() {
        val input = bytes("ï»¿first\r\nsecond")
        for (chunk in 1..input.size) {
            assertEquals("chunk $chunk", listOf("first", "second"), records(input, Format.LOG, chunk))
        }
    }

    @Test fun otherByteOrderMarkBytesStayData() {
        val cases = listOf(
            "ï»x,y\n" to listOf("ï»x,y"),
            "ï\"q\nr\"\n" to listOf("ï\"q", "r\""),
            "ï" to listOf("ï"),
            "ï»" to listOf("ï»"),
            "x\nï»¿y\n" to listOf("x", "ï»¿y"),
            "ï»¿ï»¿\n" to listOf("ï»¿"),
        )
        for ((text, expected) in cases) {
            val input = bytes(text)
            for (chunk in 1..input.size) {
                assertEquals("$text by $chunk", expected, records(input, Format.CSV, chunk))
                assertEquals("$text by $chunk", expected.size, records(input, Format.LOG, chunk).size)
            }
        }
        // A scanner resumed at a checkpoint after byte 0 never skips bytes.
        assertEquals(listOf(10L to 14L), spans(bytes("ï»¿a\n"), Format.CSV, chunk = 5, start = 10))
    }

    @Test fun aFileHoldingOnlyAByteOrderMarkHasNoRecords() {
        for (chunk in 1..3) {
            assertEquals(emptyList<Pair<Long, Long>>(), spans(bytes("ï»¿"), Format.CSV, chunk))
            assertEquals(emptyList<Pair<Long, Long>>(), spans(bytes("ï»¿"), Format.LOG, chunk))
            assertEquals(listOf(3L to 3L), spans(bytes("ï»¿\n"), Format.CSV, chunk))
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

        val log = Table(ByteArraySource(fixture("inline-bom.log")), Format.LOG).also { it.scan() }
        assertEquals(listOf("first line"), log.rows(0, 1).single().cells)

        val onlyMark = Table(ByteArraySource(bytes("ï»¿")), Format.CSV).also { it.scan() }
        assertEquals(0L, onlyMark.rowCount)
    }

    @Test fun sortingDoesNotSeeTheMark() {
        // With the mark in its key, row 1 would sort after "b".
        val input = bytes("ï»¿a\nb\n")
        Sorter(ByteArraySource(input), Format.CSV, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf(0L, 1L), (0 until order.count).map { order.rowAt(it) })
            assertEquals(listOf("a"), order.rows(0, 1).single().cells)
        }
        // A quoted first field after the mark loses its quotes for the key, as any other.
        val quoted = bytes("ï»¿\"c\",1\n\"b\",2\n")
        Sorter(ByteArraySource(quoted), Format.CSV, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf(1L, 0L), (0 until order.count).map { order.rowAt(it) })
        }
        val numbers = bytes("ï»¿10\n9\n")
        Sorter(ByteArraySource(numbers), Format.CSV, SortRequest(0, SortMode.NUMERIC, false), folder).run().use { order ->
            assertEquals(listOf(1L, 0L), (0 until order.count).map { order.rowAt(it) })
        }
    }

    @Test fun findDoesNotSeeTheMark() {
        val mark = "﻿"
        val table = Table(ByteArraySource(fixture("inline-bom-quoted.csv")), Format.CSV).also { it.scan() }
        assertNull(Finder(table).next(mark, true, -1))
        assertNull(Finder(table).next(mark + "\"a", true, -1))
        assertEquals(0L, Finder(table).next("\"a,b", true, -1)?.row)
        assertNull(Finder(table).previous(mark, true, Long.MAX_VALUE))
        // Read before the scan has indexed anything, the start is the same.
        val unscanned = Table(ByteArraySource(fixture("inline-bom-quoted.csv")), Format.CSV)
        assertNull(Finder(unscanned).next(mark, true, -1))
        // A mark later in the file is data, and Find finds it.
        val later = Table(ByteArraySource(bytes("x\nï»¿y\n")), Format.CSV).also { it.scan() }
        assertEquals(1L, Finder(later).next(mark, true, -1)?.row)
    }
}
