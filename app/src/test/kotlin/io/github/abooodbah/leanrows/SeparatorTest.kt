package io.github.abooodbah.leanrows

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The separator rule of desktop LeanRows 0.8.0 (ADR 0006, separator.rs), on
 * the desktop's own inputs from tests/separator_detection.rs at the v0.8.0
 * tag, one test for each of its tests. [whole] passes a sample that is the
 * entire file; [cut] passes one that stops before the end of the file, as
 * the first 64 KiB of a larger file do.
 */
class SeparatorTest {
    private val comma = Separator.COMMA
    private val semicolon = Separator.SEMICOLON
    private val tab = Separator.TAB
    private val pipe = Separator.PIPE
    private val sample = SeparatorEvidence.SAMPLE
    private val default = SeparatorEvidence.DEFAULT
    private val sepLine = SeparatorEvidence.SEP_LINE

    /** One byte for each character, as the desktop's byte strings are written. */
    private fun bytes(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    private fun whole(text: String) = whole(bytes(text))

    private fun whole(input: ByteArray) = detectSeparator(input, wholeFile = true).let { it.separator to it.evidence }

    private fun cut(text: String) = detectSeparator(bytes(text), wholeFile = false).let { it.separator to it.evidence }

    @Test fun aCommaFileKeepsTheComma() {
        assertEquals(comma to sample, whole("name,city,score\nalice,paris,10\nbob,berlin,7\n"))
        // Quoted commas, semicolons and line breaks do not change it.
        assertEquals(comma to sample, whole("a,b\n\"x;y,z\",\"line1\nline2\"\n1,2\n"))
        // Neither does a column that holds semicolons in every row.
        assertEquals(comma to sample, whole("id,tags\n1,a;b\n2,c;d\n"))
    }

    @Test fun semicolonTabAndPipeFilesAreDetected() {
        assertEquals(semicolon to sample, whole("name;city;score\nalice;paris;10\nbob;berlin;7\n"))
        assertEquals(tab to sample, whole("name\tcity\tscore\nalice\tparis\t10\n"))
        assertEquals(pipe to sample, whole("name|city|score\nalice|paris|10\n"))
        assertEquals(semicolon to sample, whole("a;b\r\nc;d\r\n"))
        // A file of one line.
        assertEquals(semicolon to sample, whole("a;b;c"))
        // A byte order mark changes nothing.
        assertEquals(pipe to sample, whole("\u00EF\u00BB\u00BFa|b\nc|d\n"))
    }

    @Test fun commasInsideQuotedFieldsOfASemicolonFileDoNotCount() {
        val input = "name;address;note\n" +
            "\"Smith, John\";\"1 Main St, Springfield\";\"a, b, c\"\n" +
            "\"Doe, Jane\";\"2 High St, Oxford\";none\n"
        assertEquals(semicolon to sample, whole(input))
    }

    @Test fun decimalCommasPointToTheSemicolon() {
        // A header without commas, then prices with decimal commas.
        assertEquals(semicolon to sample, whole("Name;Price;Qty\nApple;1,50;3\nPear;2,25;10\n"))
        // Numbers only: both separators split every line the same way, and
        // every comma sits between two digits.
        assertEquals(semicolon to sample, whole("1,5;2,5\n3,25;4,75\n10,0;0,5\n"))
        // Commas between digits in a comma file whose other separator does not
        // split every line the same way.
        assertEquals(comma to sample, whole("x,y\n1,2\n3,4\n"))
    }

    /**
     * A bank export: two lines of account details, then rows of four fields
     * with a decimal comma and a comma in the text. Splitting on commas gives
     * three fields in every row too, so the larger split wins.
     */
    @Test fun aShortPreambleAndCommasInTextDoNotHideTheSemicolon() {
        val input = StringBuilder("Account;12345\nPeriod;2026\n")
        for (row in 0 until 20) input.append("$row;Shop, Main St;-12,50;EUR\n")
        assertEquals(semicolon to sample, whole(input.toString()))
    }

    @Test fun aOneColumnFileKeepsTheComma() {
        assertEquals(comma to default, whole("name\nalice\nbob\ncarol\n"))
        assertEquals(comma to default, whole("\"Smith, John\"\n\"Doe; Jane\"\n\"Roe| Ann\"\n"))
    }

    @Test fun anEmptyFileKeepsTheComma() {
        assertEquals(comma to default, whole(""))
        assertEquals(comma to default, cut(""))
        assertEquals(comma to default, whole("\u00EF\u00BB\u00BF"))
        assertEquals(comma to default, whole("\n\n\r\n"))
    }

    @Test fun aRecordTheSampleCutsIsNotCounted() {
        // The sample ends inside a quoted field full of commas.
        assertEquals(semicolon to sample, cut("a;b\nc;d\ne;\"x,y,z\nmore,commas,here"))
        // The sample ends inside a quoted field full of semicolons.
        assertEquals(comma to sample, cut("a,b\nc,d\ne,\"x;y;z\nw;v;u;t"))
        // A last line without a line end is cut unless the sample is the file.
        assertEquals(semicolon to sample, cut("a;b\nc;d\ne"))
        // A first line longer than the sample leaves nothing to go on.
        assertEquals(comma to default, cut("a;b;c;d;e;f"))
    }

    @Test fun noClearWinnerKeepsTheComma() {
        // Comma and semicolon split every line into the same number of fields.
        assertEquals(comma to sample, whole("a,b;c\nd;e,f\n"))
        // Prose with commas and semicolons in no pattern.
        assertEquals(comma to default, whole("Hello, world; and more\nNo separators here\nOne; two, three, four\n"))
        // Two other separators tie.
        assertEquals(comma to default, whole("a;b|c\nd|e;f\n"))
        // Rows of different lengths.
        assertEquals(comma to default, whole("a;b\nc;d;e\nf;g;h;i\nj\n"))
    }

    /**
     * When no field count is common enough, the one separator that splits
     * nearly every record into two or more fields wins: a header shorter than
     * the data rows, or rows missing some fields.
     */
    @Test fun theOnlySeparatorThatSplitsNearlyEveryRecordWins() {
        // Data rows end with a quoted field that holds a line break.
        assertEquals(semicolon to sample, whole("\"a\";\"b\";\"c\"\n\"1\";\"2\";\"3\";\"\n\"\n"))
        val input = StringBuilder("a\tb\tc\td\n")
        for (row in 0 until 17) input.append(if (row % 6 == 0) "x\ty\n" else "1\t2\t3\t4\n")
        assertEquals(tab to sample, whole(input.toString()))
        // The comma splits nearly every record too: no clear winner.
        assertEquals(comma to default, whole("a;b,c\nd;e,f,g\nh;i;j,k\n"))
    }

    @Test fun aSepLineDecides() {
        val lines = listOf("sep=," to comma, "sep=;" to semicolon, "sep=\t" to tab, "sep=|" to pipe)
        for ((line, separator) in lines) {
            val input = line + "\nname,city;x|y\tz\n1,2;3|4\t5\n"
            assertEquals(line, separator to sepLine, whole(input))
            assertEquals(line, separator to sepLine, cut(input))
        }
        // After a byte order mark, with a CRLF, in capitals, or as the whole file.
        assertEquals(semicolon to sepLine, whole("\u00EF\u00BB\u00BFsep=;\r\na,b,c\n"))
        assertEquals(pipe to sepLine, whole("SEP=|\na,b\n"))
        assertEquals(semicolon to sepLine, whole("sep=;"))
        // Anything else on the first line is data.
        assertEquals(comma to default, whole("sep=:\na,b\nc,d\n"))
        assertEquals(semicolon to sample, whole(" sep=;\na;b\n"))
        assertEquals(comma to default, whole("sep=;;\na,b\n"))
        // Only the first line counts.
        assertEquals(comma to default, whole("a,b\nsep=;\nc,d\ne,f\n"))
    }

    /** At most the first 256 records of the sample count. */
    @Test fun onlyTheFirstRecordsCount() {
        val input = StringBuilder()
        repeat(256) { input.append("a;b\n") }
        repeat(1_000) { input.append("a,b,c\n") }
        assertTrue(input.length < SEPARATOR_SAMPLE_BYTES)
        assertEquals(semicolon to sample, whole(input.toString()))
    }

    /** Not one of the desktop's tests: rule 2 of ADR 0006 says an empty record does not count. */
    @Test fun emptyLinesBetweenRowsDoNotCount() {
        assertEquals(semicolon to sample, whole("a;b\n\nc;d\n\ne;f\n"))
        assertEquals(semicolon to sample, whole("a;b\r\n\r\nc;d\r\n\r\ne;f\r\n"))
    }

    /**
     * Not one of the desktop's tests; desktop 0.8.0 gives the same answers.
     * Semicolons inside quoted fields are not separators, so the semicolon
     * splits every record in two. Without the quotes, the semicolon and the
     * comma both split every record unevenly, and the comma stays.
     */
    @Test fun separatorsInsideQuotesDoNotCount() {
        assertEquals(semicolon to sample, whole("a;b,c\n1;\"x;y,z\"\n2;\"p,q,r\"\n3;\"s,t\"\n"))
        assertEquals(comma to default, whole("a;b,c\n1;x;y,z\n2;p,q,r\n3;s,t\n"))
    }

    /**
     * Not one of the desktop's tests; desktop 0.8.0 gives the same answer.
     * A title line of one field does not hide that 10 of 11 records have
     * three fields, while the comma splits every record unevenly.
     */
    @Test fun aTitleLineDoesNotHideTheMostCommonCount() {
        val input = StringBuilder("title,x\n")
        for (row in 0 until 10) input.append(if (row % 2 == 0) "$row;a,b;c\n" else "$row;a,b,c;d\n")
        assertEquals(semicolon to sample, whole(input.toString()))
    }

    @Test fun separatorsMapToTheirBytesAndDialects() {
        for (separator in Separator.entries) {
            assertEquals(separator, Separator.fromByte(separator.byte))
            val format = Format.CSV.withSeparator(separator)
            assertEquals(separator.byte, format.delimiter)
            assertEquals('"'.code.toByte(), Format.QUOTE)
        }
        assertEquals(listOf(','.code.toByte(), ';'.code.toByte(), '\t'.code.toByte(), '|'.code.toByte()), Separator.entries.map { it.byte })
        assertNull(Separator.fromByte(':'.code.toByte()))
        assertEquals(64 * 1_024, SEPARATOR_SAMPLE_BYTES)
    }
}
