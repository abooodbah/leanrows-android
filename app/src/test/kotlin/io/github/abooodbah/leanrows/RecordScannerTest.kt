package io.github.abooodbah.leanrows

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [RecordScanner] against the same rules written one byte at a time. */
class RecordScannerTest {
    private class Result(val records: List<Pair<Int, Int>>, val unterminated: Boolean) {
        override fun toString() = "$records, unterminated: $unterminated"
    }

    /** The rules as they read: every byte looked at alone. */
    private fun byTheRules(bytes: ByteArray, format: Format): Result {
        val records = mutableListOf<Pair<Int, Int>>()
        val quote = '"'.code.toByte()
        var start = 0
        var fieldStart = true
        var quoted = false
        var closed = false
        var index = 0
        while (index < bytes.size) {
            val byte = bytes[index]
            val lineBreak = !quoted && (byte == '\n'.code.toByte() || byte == '\r'.code.toByte())
            if (lineBreak) {
                records += start to index
                if (byte == '\r'.code.toByte() && index + 1 < bytes.size && bytes[index + 1] == '\n'.code.toByte()) index++
                start = index + 1
                fieldStart = true
                closed = false
            } else if (format.delimiter != null) {
                if (quoted) {
                    if (byte == quote) {
                        quoted = false
                        closed = true
                    }
                } else if (byte == quote && (fieldStart || closed)) {
                    quoted = true
                    closed = false
                    fieldStart = false
                } else {
                    fieldStart = byte == format.delimiter
                    closed = false
                }
            }
            index++
        }
        if (start < bytes.size) records += start to bytes.size
        return Result(records, quoted)
    }

    /** Feeds [bytes] in pieces of any size, from any place of a buffer, stopping now and then. */
    private fun scanned(bytes: ByteArray, format: Format, from: Long, random: Random): Result {
        val scanner = RecordScanner(format, from)
        val records = mutableListOf<Pair<Int, Int>>()
        var stop = false
        val collect = RecordScanner.Records { start, end ->
            records += (start - from).toInt() to (end - from).toInt()
            stop = random.nextInt(3) == 0
            !stop
        }
        var index = 0
        while (index < bytes.size) {
            val size = if (random.nextInt(3) == 0) 1 + random.nextInt(3) else maxOf(1, near(random, 9))
            val length = minOf(size, bytes.size - index)
            // Bytes around the piece must not be looked at.
            val place = random.nextInt(8)
            val chunk = ByteArray(place + length + 4) { '"'.code.toByte() }
            bytes.copyInto(chunk, place, index, index + length)
            index += scanner.feed(chunk, place, length, collect)
            assertEquals(from + index, scanner.offset)
        }
        return Result(records, scanner.finish(collect))
    }

    /** A length next to a multiple of eight. */
    private fun near(random: Random, eights: Int) = maxOf(0, random.nextInt(eights) * 8 + random.nextInt(3) - 1)

    /** Full of the bytes that mean something, and of bytes that look like them. */
    private fun input(random: Random, separator: Byte): ByteArray {
        val bytes = java.io.ByteArrayOutputStream()
        val length = near(random, 13)
        while (bytes.size() < length) {
            when (random.nextInt(18)) {
                in 0..2 -> bytes.write('"'.code)
                3 -> bytes.write('\r'.code)
                4 -> bytes.write('\n'.code)
                5 -> bytes.write("\r\n".toByteArray())
                in 6..8 -> bytes.write(separator.toInt())
                9 -> bytes.write(0)
                in 10..11 -> bytes.write(0x80 or random.nextInt(0x80))
                12 -> bytes.write(intArrayOf(0x21, 0x23, 0x0b, 0x0c, 0x0e, 0x8a, 0x8d, 0xa2)[random.nextInt(8)])
                13 -> bytes.write(random.nextInt(256))
                14 -> repeat(near(random, 5)) { bytes.write('x'.code) }
                else -> bytes.write('a'.code)
            }
        }
        if (random.nextInt(6) == 0) bytes.write("\n\"open".toByteArray())
        return bytes.toByteArray()
    }

    @Test fun anyBytesInAnyPiecesGiveTheRecordsTheRulesGive() {
        val random = Random(20261230)
        val formats = listOf(Format.CSV, Format.TSV, Format.CSV.withSeparator(Separator.SEMICOLON), Format.CSV.withSeparator(Separator.PIPE), Format.LOG, Format.JSONL)
        var records = 0
        var open = 0
        repeat(60_000) {
            val format = formats[random.nextInt(formats.size)]
            val bytes = input(random, format.delimiter ?: ','.code.toByte())
            val from = if (random.nextBoolean()) 0 else random.nextInt(Int.MAX_VALUE).toLong() * 5
            val expected = byTheRules(bytes, format)
            val shown = bytes.joinToString(" ") { byte -> "%02x".format(byte) }
            assertEquals("${format.kind} ${format.separator}: $shown", expected.toString(), scanned(bytes, format, from, random).toString())
            records += expected.records.size
            if (expected.unterminated) open++
        }
        // The inputs are worth something: many rows, and many open quotes.
        assertTrue("$records records", records > 200_000)
        assertTrue("$open open quotes", open > 6_000)
    }

    @Test fun theScanKeepsTheRowStartsThatEveryRowWouldGive() {
        val text = (0 until 300_000).joinToString("") { "$it,${"y".repeat(it % 11)}\n" }.toByteArray()
        val table = Table(ByteArraySource(text), Format.CSV)
        table.scan()
        val index = RowIndex()
        val starts = LongArray(300_000)
        var row = 0
        RecordScanner(Format.CSV).feed(text) { start, _ ->
            starts[row] = start
            index.observe(row.toLong(), start)
            row++
            true
        }
        assertEquals(300_000L, table.rowCount)
        assertEquals(index.stride, table.index.stride)
        assertEquals(index.checkpoints, table.index.checkpoints)
        for (at in 0L until 300_000L step 77) {
            assertEquals(index.nearest(at), table.index.nearest(at))
            val (kept, offset) = table.index.nearest(at)
            assertEquals(starts[kept.toInt()], offset)
        }
    }
}
