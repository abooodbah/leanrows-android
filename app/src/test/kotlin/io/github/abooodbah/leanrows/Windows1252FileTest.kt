package io.github.abooodbah.leanrows

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Windows-1252 files as desktop LeanRows 0.8.0 reads them: the encoding is
 * chosen from the same first 64 KiB as the separator, every cell shows the
 * decoded text, Find writes the query in the file's encoding, and text sort
 * compares the decoded characters. The inputs and expected rows are the
 * desktop's, from the document engine and worker tests at the v0.8.0 tag.
 */
class Windows1252FileTest {
    private val folder: File = Files.createTempDirectory("leanrows-encoding-test").toFile()

    @After fun cleanUp() {
        folder.deleteRecursively()
    }

    private val cp1252 = TextEncoding.WINDOWS_1252

    /** One byte for each character, as the desktop's byte strings are written. */
    private fun bytes(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    private fun decide(name: String?, input: ByteArray) =
        Format.decide(name, null, input.copyOf(minOf(input.size, 4096))) { Sample.of(ByteArraySource(input)) }

    private fun table(input: ByteArray, format: Format) = Table(ByteArraySource(input), format).also { it.scan() }

    private fun Table.cells() = rows(0, Table.WINDOW).map { it.cells }

    /** The rows of [input] in the order a sort by [column] gives, with tiny limits too so keys are merged from runs. */
    private fun sorted(input: ByteArray, format: Format, column: Int = 0, descending: Boolean = false): List<Long> {
        val limits = listOf(
            SortLimits(),
            SortLimits(runBytes = Sorter.MAX_ENTRY, fanIn = 2, readBuffer = Sorter.MAX_ENTRY, inverseRows = 1),
        )
        val results = limits.map { limit ->
            Sorter(ByteArraySource(input), format, SortRequest(column, SortMode.TEXT, descending), folder, limit).run().use { order ->
                (0 until order.count).map { order.rowAt(it) }
            }
        }
        assertEquals(results[0], results[1])
        return results[0]
    }

    /** document_engine.rs a_windows_1252_file_is_decoded_for_its_cells. */
    @Test fun aWindows1252FileIsDecodedForItsCells() {
        val input = bytes("name;city\nRen\u00E9;Z\u00FCrich\n\u0093q\u0094;\u0080 5\nodd;\u0081\n")
        val format = decide("test.csv", input).format
        assertEquals(cp1252, format.encoding)
        assertEquals(Separator.SEMICOLON, format.separator)
        assertEquals(
            listOf(
                listOf("name", "city"),
                listOf("Ren\u00E9", "Z\u00FCrich"),
                listOf("\u201Cq\u201D", "\u20AC 5"),
                listOf("odd", "\\x81"),
            ),
            table(input, format).cells(),
        )

        val log = bytes("caf\u00E9 au lait\n")
        val lines = decide("test.log", log).format
        assertEquals(Format.LOG.withEncoding(cp1252), lines)
        assertEquals(listOf(listOf("caf\u00E9 au lait")), table(log, lines).cells())
    }

    /** document_engine.rs utf8_stays_the_default_and_a_chosen_encoding_replaces_detection. */
    @Test fun utf8StaysTheDefaultAndAChosenEncodingReplacesDetection() {
        // A mostly UTF-8 file with one bad byte stays UTF-8 and shows it.
        val mostly = bytes("caf\u00C3\u00A9,ok\nbad\u00FF,x\n")
        val format = decide("test.csv", mostly).format
        assertEquals(Format.CSV, format)
        assertEquals(listOf(listOf("caf\u00E9", "ok"), listOf("bad\\xFF", "x")), table(mostly, format).cells())

        val windows = bytes("Ren\u00E9,Z\u00FCrich\n")
        assertEquals(cp1252, decide("test.csv", windows).format.encoding)
        assertEquals(listOf(listOf("Ren\\xE9", "Z\\xFCrich")), table(windows, Format.CSV.withEncoding(TextEncoding.UTF8)).cells())

        assertEquals(listOf("caf\u00C3\u00A9", "ok"), table(mostly, Format.CSV.withEncoding(cp1252)).cells()[0])
    }

    /** Every kind of text file is checked, with the one sample of its first 64 KiB. */
    @Test fun everyTextFileIsCheckedFromItsFirst64KiB() {
        val line = bytes("caf\u00E9\n")
        assertEquals(Format.TSV.withEncoding(cp1252), decide("test.tsv", line).format)
        assertEquals(Format.JSONL.withEncoding(cp1252), decide("test.jsonl", line).format)
        // No name and no type: the content decides the kind, the sample the encoding.
        assertEquals(cp1252, decide(null, line).format.encoding)
        // A Windows-1252 byte past the first 64 KiB is not seen: the file stays UTF-8, as on the desktop.
        val late = ByteArray(SEPARATOR_SAMPLE_BYTES) { 'a'.code.toByte() } + line
        assertEquals(TextEncoding.UTF8, decide("test.log", late).format.encoding)
        // One inside them is.
        val early = line + ByteArray(SEPARATOR_SAMPLE_BYTES) { 'a'.code.toByte() }
        assertEquals(cp1252, decide("test.log", early).format.encoding)
        // A small file is its own sample, so a UTF-8 sequence cut by its end is not text.
        assertEquals(cp1252, decide("cut.log", bytes("plain\n\u00C3")).format.encoding)
        // A separator chosen later keeps the encoding.
        assertEquals(cp1252, Format.CSV.withEncoding(cp1252).withSeparator(Separator.PIPE).encoding)
    }

    /** worker.rs find_sort_and_events_read_a_windows_1252_file_as_text. */
    @Test fun findAndSortReadAWindows1252FileAsText() {
        val input = bytes("name;n\nZ\u00FCrich;1\n\u0080uro;2\nzebra;3\n\u00C9cole;4\n")
        val format = decide("test.csv", input).format
        assertEquals(Format.CSV.withSeparator(Separator.SEMICOLON).withEncoding(cp1252), format)
        val table = table(input, format)
        assertEquals("Z\u00FCrich", table.cells()[1][0])

        val finder = Finder(table)
        assertEquals(1L, finder.next("Z\u00FCrich", matchCase = true, after = -1)?.row)
        // ASCII letters are folded; the byte for u with diaeresis is matched as it is.
        assertEquals(1L, finder.next("z\u00FCRICH", matchCase = false, after = -1)?.row)
        assertEquals(2L, finder.previous("\u20ACuro", matchCase = true, before = 5)?.row)
        // A character Windows-1252 has no byte for is not searched for.
        assertEquals(0x15D, format.encoding.unwritable("\u015D"))
        assertNull(finder.next("\u015D", matchCase = true, after = -1))
        // The same file read as UTF-8 does not contain the UTF-8 bytes of the text.
        assertNull(Finder(table(input, format.withEncoding(TextEncoding.UTF8))).next("Z\u00FCrich", matchCase = true, after = -1))

        // Z (U+005A) < n < z < E with acute (U+00C9) < the euro sign (U+20AC).
        assertEquals(listOf<Long>(1, 0, 3, 4, 2), sorted(input, format))
    }

    /** worker.rs a_windows_1252_csv_sorts_by_its_decoded_text: byte order would give z, 0x80, 0x81, 0x8E, 0xC9. */
    @Test fun aWindows1252CsvSortsByItsDecodedText() {
        val input = bytes("\u0080\n\u00C9\nz\n\u008E\n\u0081\n")
        val format = Format.CSV.withEncoding(cp1252)
        assertEquals(listOf<Long>(2, 4, 1, 3, 0), sorted(input, format))
        assertEquals(listOf<Long>(0, 3, 1, 4, 2), sorted(input, format, descending = true))
        // Not one of the desktop's cases: the euro sign (U+20AC) and the low
        // quote (0x82, U+201A) share their first UTF-8 byte, so the whole
        // character decides.
        assertEquals(listOf<Long>(1, 0), sorted(bytes("\u0080\n\u0082\n"), format))
    }

    /**
     * sort_engine.rs windows_1252_text_sorts_by_its_characters. Past the bytes
     * each entry keeps (256 here, 32 on the desktop), the full keys are read
     * from the file and compared the same way.
     */
    @Test fun windows1252TextSortsByItsCharacters() {
        val format = Format.CSV.withEncoding(cp1252)
        assertEquals(listOf<Long>(2, 4, 1, 3, 0), sorted(bytes("\u0080\n\u00C9\nz\n\u008E\n\u0081\n"), format))
        val long = StringBuilder()
        for (last in listOf('\u0080', '\u00C9', 'z')) long.append("a".repeat(Sorter.KEY_BYTES + 40)).append(last).append('\n')
        assertEquals(listOf<Long>(2, 1, 0), sorted(bytes(long.toString()), format))
        // Not one of the desktop's cases: a long key ending in the low quote
        // (U+201A) comes before one ending in the euro sign (U+20AC).
        long.append("a".repeat(Sorter.KEY_BYTES + 40)).append('\u0082').append('\n')
        assertEquals(listOf<Long>(2, 1, 3, 0), sorted(bytes(long.toString()), format))
        // UTF-8 keys keep byte order, which is their character order.
        assertEquals(listOf<Long>(2, 1, 0), sorted("\u20AC\n\u00C9\nz\n".toByteArray(Charsets.UTF_8), Format.CSV))
    }

    /** A sorted Windows-1252 file shows the decoded text in its sorted rows too. */
    @Test fun sortedRowsShowTheDecodedText() {
        val input = bytes("\u0080\n\u00C9\nz\n")
        val format = Format.CSV.withEncoding(cp1252)
        Sorter(ByteArraySource(input), format, SortRequest(0, SortMode.TEXT, false), folder).run().use { order ->
            assertEquals(listOf("z", "\u00C9", "\u20AC"), order.rows(0, 3).map { it.cells.single() })
        }
    }
}
