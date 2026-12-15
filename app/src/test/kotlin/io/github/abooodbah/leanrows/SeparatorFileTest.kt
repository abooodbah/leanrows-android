package io.github.abooodbah.leanrows

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A text file opens with the separator the desktop would choose: the
 * desktop engine's 0.8.0 tests (document_engine.rs) on the same inputs,
 * which are fixtures in sharedTest/fixtures/desktop. Display, Find and
 * sorting all read a detected file with its one separator.
 */
class SeparatorFileTest {
    private val desktop = File("src/sharedTest/fixtures/desktop")
    private val folder: File = Files.createTempDirectory("leanrows-separator-test").toFile()

    @After fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun reading(name: String, bytes: ByteArray, mimeType: String? = null): Reading =
        Format.decide(name, mimeType, bytes.copyOf(minOf(bytes.size, 4096))) { Sample.of(ByteArraySource(bytes)) }

    private fun open(name: String): Table {
        val bytes = File(desktop, name).readBytes()
        return Table(ByteArraySource(bytes), reading(name, bytes).format).also { it.scan() }
    }

    private fun cells(table: Table, row: Long) = table.rows(row, 1).single().cells

    @Test fun aSemicolonCsvIsReadWithOneSemicolonDialect() {
        val bytes = File(desktop, "inline-semicolon.csv").readBytes()
        assertEquals(Reading(Format.CSV.withSeparator(Separator.SEMICOLON), SeparatorOrigin.SAMPLE), reading("inline-semicolon.csv", bytes))
        val table = open("inline-semicolon.csv")
        assertEquals(3L, table.rowCount)
        assertEquals(listOf("name", "price", "note"), cells(table, 0))
        assertEquals(listOf("apple", "1,50", "a;b"), cells(table, 1))
        assertEquals(listOf("pear", "2,25", "two\\nlines"), cells(table, 2))
        // Find sees the quoted line break inside row 3, not a row 4.
        assertEquals(2L, Finder(table).next("lines", true, -1)?.row)
        // Sorting splits on the semicolon too: apple, name, pear.
        Sorter(table.source, table.format, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf(1L, 0L, 2L), (0 until order.count).map { order.rowAt(it) })
            assertEquals(listOf("pear", "2,25", "two\\nlines"), order.rows(2, 1).single().cells)
        }
    }

    @Test fun aSepLineDecidesTheSeparatorAndStaysARow() {
        val bytes = File(desktop, "inline-sep-line.csv").readBytes()
        assertEquals(Reading(Format.CSV.withSeparator(Separator.PIPE), SeparatorOrigin.SEP_LINE), reading("inline-sep-line.csv", bytes))
        val table = open("inline-sep-line.csv")
        assertEquals(3L, table.rowCount)
        assertEquals(listOf("sep=", ""), cells(table, 0))
        assertEquals(listOf("name", "city"), cells(table, 1))
        assertEquals(listOf("alice", "paris,fr"), cells(table, 2))
    }

    @Test fun tsvKeepsTabAndAnUndecidedCsvKeepsComma() {
        val tsv = File(desktop, "inline-semicolon.tsv").readBytes()
        assertEquals(Reading(Format.TSV, SeparatorOrigin.KIND), reading("inline-semicolon.tsv", tsv))
        assertEquals(listOf("a;b", "c"), cells(open("inline-semicolon.tsv"), 0))
        val oneColumn = File(desktop, "inline-one-column.csv").readBytes()
        assertEquals(Reading(Format.CSV, SeparatorOrigin.KIND), reading("inline-one-column.csv", oneColumn))
        assertEquals(Reading(Format.CSV, SeparatorOrigin.SAMPLE), reading("comma.csv", "a,b\nc,d\n".toByteArray()))
        // Lines have no separator. Every text file's first bytes are read once,
        // for the encoding, and a CSV file's separator comes from the same sample.
        var samples = 0
        fun once(text: String): () -> Sample = { samples++; Sample(text.toByteArray(), wholeFile = true) }
        assertEquals(Reading(Format.LOG, null), Format.decide("a.log", null, "a;b\n".toByteArray(), once("a;b\n")))
        assertEquals(Reading(Format.JSONL, null), Format.decide("a.jsonl", null, "{}\n".toByteArray(), once("{}\n")))
        assertEquals(Reading(Format.TSV, SeparatorOrigin.KIND), Format.decide("a.tsv", null, "a;b\n".toByteArray(), once("a;b\n")))
        assertEquals(
            Reading(Format.CSV.withSeparator(Separator.SEMICOLON), SeparatorOrigin.SAMPLE),
            Format.decide("a.csv", null, "a;b\n".toByteArray(), once("a;b\n")),
        )
        assertEquals(4, samples)
    }

    @Test fun aByteOrderMarkBeforeAQuotedSemicolonField() {
        val bytes = File(desktop, "inline-bom-semicolon.csv").readBytes()
        assertEquals(Separator.SEMICOLON, reading("inline-bom-semicolon.csv", bytes).format.separator)
        assertEquals(listOf("x;y", "z"), cells(open("inline-bom-semicolon.csv"), 0))
    }

    @Test fun aFileWithoutANameIsDetectedWhenItsTypeOrContentSaysCsv() {
        val bytes = File(desktop, "inline-semicolon.csv").readBytes()
        assertEquals(Separator.SEMICOLON, Format.decide(null, "text/csv", bytes) { Sample.of(ByteArraySource(bytes)) }.format.separator)
        // Without a name or type, commas on most lines make it CSV, and then
        // the semicolon wins over the decimal commas.
        val prices = "Name;Price;Qty\nApple;1,50;3\nPear;2,25;10\n".toByteArray()
        assertEquals(Separator.SEMICOLON, Format.decide(null, null, prices) { Sample.of(ByteArraySource(prices)) }.format.separator)
    }

    @Test fun theSampleIsTheFirst64KiBAndSaysWhetherItIsTheWholeFile() {
        val small = Sample.of(ByteArraySource("a;b\n".toByteArray()))
        assertEquals("a;b\n", String(small.bytes))
        assertTrue(small.wholeFile)
        val exact = Sample.of(ByteArraySource(ByteArray(SEPARATOR_SAMPLE_BYTES) { 'x'.code.toByte() }))
        assertEquals(SEPARATOR_SAMPLE_BYTES, exact.bytes.size)
        assertTrue(exact.wholeFile)
        val large = ByteArray(SEPARATOR_SAMPLE_BYTES + 10) { it.toByte() }
        val cut = Sample.of(ByteArraySource(large))
        assertEquals(large.copyOf(SEPARATOR_SAMPLE_BYTES).toList(), cut.bytes.toList())
        assertFalse(cut.wholeFile)
        val empty = Sample.of(ByteArraySource(ByteArray(0)))
        assertEquals(0, empty.bytes.size)
        assertTrue(empty.wholeFile)
    }

    /** A file larger than the sample: its last sampled record is cut and does not count. */
    @Test fun aLargeSemicolonFileIsDetectedFromItsFirstBytes() {
        val text = StringBuilder("id;name;value\n")
        for (row in 0 until 20_000) text.append("$row;name, $row;$row,5\n")
        val bytes = text.toString().toByteArray()
        assertTrue(bytes.size > 4 * SEPARATOR_SAMPLE_BYTES)
        val reading = reading("large.csv", bytes)
        assertEquals(Reading(Format.CSV.withSeparator(Separator.SEMICOLON), SeparatorOrigin.SAMPLE), reading)
        val table = Table(ByteArraySource(bytes), reading.format).also { it.scan() }
        assertEquals(20_001L, table.rowCount)
        assertEquals(listOf("19999", "name, 19999", "19999,5"), cells(table, 20_000))
    }
}
