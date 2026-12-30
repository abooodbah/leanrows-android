package io.github.abooodbah.leanrows

import java.util.Random
import org.junit.Assert.assertEquals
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

    private fun scanned(bytes: ByteArray, format: Format, random: Random): Result {
        val scanner = RecordScanner(format)
        val records = mutableListOf<Pair<Int, Int>>()
        var stop = false
        val collect = RecordScanner.Records { start, end ->
            records += start.toInt() to end.toInt()
            stop = random.nextInt(3) == 0
            !stop
        }
        var index = 0
        while (index < bytes.size) {
            val length = minOf(1 + random.nextInt(9), bytes.size - index)
            // Bytes around the piece must not be looked at.
            val chunk = ByteArray(length + 4) { '"'.code.toByte() }
            bytes.copyInto(chunk, 2, index, index + length)
            val consumed = scanner.feed(chunk, 2, length, collect)
            index += consumed
            assertEquals(index.toLong(), scanner.offset)
        }
        return Result(records, scanner.finish(collect))
    }

    @Test fun anyBytesInAnyPiecesGiveTheRecordsTheRulesGive() {
        val random = Random(20261230)
        val alphabet = "aé\u0000 ,;\t\"\"\"\r\n".toByteArray()
        val formats = listOf(Format.CSV, Format.TSV, Format.CSV.withSeparator(Separator.SEMICOLON), Format.LOG, Format.JSONL)
        repeat(20_000) {
            val bytes = ByteArray(random.nextInt(40)) { alphabet[random.nextInt(alphabet.size)] }
            for (format in formats) {
                val expected = byTheRules(bytes, format).toString()
                val shown = bytes.joinToString(" ") { byte -> "%02x".format(byte) }
                assertEquals("${format.kind} ${format.separator}: $shown", expected, scanned(bytes, format, random).toString())
            }
        }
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
