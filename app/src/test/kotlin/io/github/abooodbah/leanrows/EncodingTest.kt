package io.github.abooodbah.leanrows

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The encoding rule of desktop LeanRows 0.8.0 (ADR 0003 amendment,
 * encoding.rs), on the desktop's own inputs from
 * tests/encoding_detection.rs at the v0.8.0 tag, one test for each of its
 * tests. [whole] passes a sample that is the entire file; [cut] passes one
 * that stops before the end of the file. Text is compared the way cells show
 * it, so line breaks read as \n.
 */
class EncodingTest {
    private val utf8 = TextEncoding.UTF8
    private val cp1252 = TextEncoding.WINDOWS_1252

    /** One byte for each character, as the desktop's byte strings are written. */
    private fun bytes(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    private fun whole(text: String) = whole(bytes(text))

    private fun whole(input: ByteArray) = TextEncoding.detect(input, wholeFile = true)

    private fun cut(text: String) = TextEncoding.detect(bytes(text), wholeFile = false)

    /** The text a cell shows for [input] read in [encoding], with a byte that is not text as \xNN. */
    private fun decoded(encoding: TextEncoding, input: ByteArray) = CellText.decode(input, 0, input.size, false, encoding)

    /** Windows-1252 bytes 0x80 to 0x9F as code points; 0 marks the five bytes it does not define. */
    private val highControls = intArrayOf(
        0x20AC, 0, 0x201A, 0x0192, 0x201E, 0x2026, 0x2020, 0x2021, 0x02C6, 0x2030, 0x0160, 0x2039,
        0x0152, 0, 0x017D, 0, 0, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2013, 0x2014, 0x02DC,
        0x2122, 0x0161, 0x203A, 0x0153, 0, 0x017E, 0x0178,
    )

    @Test fun utf8StaysTheDefault() {
        assertEquals(utf8, whole(""))
        assertEquals(utf8, whole("plain ascii, 1;2\n"))
        assertEquals(utf8, whole("caf\u00E9;Z\u00FCrich\n".toByteArray(Charsets.UTF_8)))
        // A UTF-8 byte order mark says UTF-8, whatever follows.
        assertEquals(utf8, whole("\u00EF\u00BB\u00BFcaf\u00E9\n"))
    }

    @Test fun bytesThatAreNotUtf8AndHoldNoUtf8CharacterAreWindows1252() {
        assertEquals(cp1252, whole("name;city\nRen\u00E9;Z\u00FCrich\n"))
        assertEquals(cp1252, whole("\u0093quoted\u0094 costs \u0080 5\n"))
        assertEquals(cp1252, cut("caf\u00E9 au lait\n"))
    }

    @Test fun aMostlyUtf8FileWithOneBadByteStaysUtf8() {
        val sample = "caf\u00E9 cr\u00E8me\n".toByteArray(Charsets.UTF_8) + bytes("one bad byte: \u00FF\n")
        assertEquals(utf8, whole(sample))
        assertEquals("caf\u00E9 cr\u00E8me\\none bad byte: \\xFF\\n", decoded(utf8, sample))
    }

    @Test fun aSequenceCutByTheEndOfTheSampleIsNotAnError() {
        assertEquals(utf8, cut("plain\n\u00C3"))
        assertEquals(utf8, cut("plain\n\u00E2\u0082"))
        assertEquals(utf8, cut("plain\n\u00F0\u009F\u0098"))
        // In a whole file it is a byte that is not UTF-8.
        assertEquals(cp1252, whole("plain\n\u00C3"))
        // A Windows-1252 byte earlier in the sample still counts.
        assertEquals(cp1252, cut("R\u00E9n\u00C3"))
    }

    /** UTF-16 and other encodings are out of scope: such a file is read as UTF-8, as before. */
    @Test fun utf16AndNulBytesKeepUtf8() {
        assertEquals(utf8, whole("\u00FF\u00FEa\u0000\u00E9\u0000"))
        assertEquals(utf8, whole("\u00FE\u00FF\u0000a\u0000\u00E9"))
        assertEquals(utf8, whole("caf\u00E9\u0000\n"))
        // Not one of the desktop's cases; its code gives the same answer.
        // UTF-16 text with a byte order mark and no NUL byte, here the two
        // characters for Japan, keeps UTF-8 too.
        assertEquals(utf8, whole("\u00FF\u00FE\u00E5e,g"))
    }

    /**
     * Not one of the desktop's cases; its code gives the same answers. An
     * overlong form and a UTF-16 surrogate written as UTF-8 are not UTF-8
     * characters, so they do not keep a file UTF-8.
     */
    @Test fun sequencesThatAreNotCharactersDoNotKeepUtf8() {
        assertEquals(cp1252, whole("\u00E0\u0080\u0080"))
        assertEquals(cp1252, whole("\u00ED\u00A0\u0080"))
        assertEquals(cp1252, whole("\u00F0\u0080\u0080\u0080"))
        assertEquals(cp1252, whole("\u00F4\u0090\u0080\u0080"))
        assertEquals(utf8, whole("\u00E0\u00A0\u0080"))
    }

    @Test fun windows1252DecodesEveryByte() {
        // ASCII is the same in both encodings, hidden characters included.
        for (byte in 0..0x7F) {
            val input = byteArrayOf(byte.toByte())
            assertEquals("byte $byte", decoded(utf8, input), decoded(cp1252, input))
        }
        assertEquals("A~", decoded(cp1252, bytes("A~")))
        for ((index, code) in highControls.withIndex()) {
            val byte = 0x80 + index
            val expected = if (code == 0) "\\x%02X".format(byte) else String(Character.toChars(code))
            assertEquals("byte %02X".format(byte), expected, decoded(cp1252, byteArrayOf(byte.toByte())))
        }
        for (byte in 0xA0..0xFF) {
            assertEquals("byte %02X".format(byte), String(Character.toChars(byte)), decoded(cp1252, byteArrayOf(byte.toByte())))
        }
        assertEquals(
            "Ren\u00E9 \u201Cq\u201D \u20AC \\x81\\x8D\\x8F\\x90\\x9D",
            decoded(cp1252, bytes("Ren\u00E9 \u0093q\u0094 \u0080 \u0081\u008D\u008F\u0090\u009D")),
        )
    }

    @Test fun utf8DecodingIsUnchanged() {
        assertEquals("ok \\xFF caf\u00E9 \\xE2\\x82", decoded(utf8, bytes("ok \u00FF caf\u00C3\u00A9 \u00E2\u0082")))
        assertEquals("", decoded(utf8, ByteArray(0)))
    }

    @Test fun queriesAreWrittenInTheFileEncoding() {
        assertArrayEquals(bytes("Z\u00FCrich \u0080"), cp1252.encode("Z\u00FCrich \u20AC"))
        assertNull(cp1252.unwritable("Z\u00FCrich \u20AC"))
        assertNull(cp1252.encode("\u015D"))
        assertEquals(0x15D, cp1252.unwritable("\u015D"))
        assertEquals(0x81, cp1252.unwritable("a\u0081"))
        // A character outside the Basic Multilingual Plane is one character, not two halves.
        assertEquals(0x1F680, cp1252.unwritable("a\uD83D\uDE80"))
        assertArrayEquals("\u015D".toByteArray(Charsets.UTF_8), utf8.encode("\u015D"))
        assertNull(utf8.unwritable("\u015D"))
        // Every byte the encoding defines comes back from its character.
        for (byte in 0..0xFF) {
            val text = decoded(cp1252, byteArrayOf(byte.toByte()))
            if (!text.startsWith("\\")) assertArrayEquals("byte %02X".format(byte), byteArrayOf(byte.toByte()), cp1252.encode(text))
        }
    }

    @Test fun encodingsAreNamedAsEverywhere() {
        assertEquals(listOf(utf8, cp1252), TextEncoding.entries)
        assertEquals("UTF-8", utf8.label)
        assertEquals("Windows-1252", cp1252.label)
        // Every format reads UTF-8 unless told otherwise.
        for (format in listOf(Format.CSV, Format.TSV, Format.JSONL, Format.LOG)) assertEquals(utf8, format.encoding)
    }
}
