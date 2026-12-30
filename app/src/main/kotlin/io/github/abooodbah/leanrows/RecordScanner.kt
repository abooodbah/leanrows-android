package io.github.abooodbah.leanrows

/**
 * Finds record boundaries in a byte stream without keeping the bytes, as the
 * desktop CsvBoundaryScanner and LineBoundaryScanner do. A record ends at LF,
 * CR or CRLF, except inside a quoted field of a delimited format. Feed chunks
 * in order; [emit] gets each record's start and end offsets (the end excludes
 * the line break) and returns false to stop.
 */
class RecordScanner(format: Format, startOffset: Long = 0) {
    /** Gets each record's start and end; false stops. An interface of its own, so the numbers are not boxed. */
    fun interface Records {
        fun record(start: Long, end: Long): Boolean
    }

    /** The separator, or a number no byte has for line formats, where a quote means nothing either. */
    private val delimiter = format.delimiter?.toInt() ?: NONE
    private val quote = if (format.delimiter != null) Format.QUOTE.toInt() else NONE

    private var state = FIELD_START
    private var recordStart = startOffset
    private var pendingCrEnd = -1L

    /** The absolute position after every byte consumed so far. */
    var offset = startOffset
        private set

    /** Bytes of [chunk] consumed. Less than [length] only when [emit] stopped. */
    fun feed(chunk: ByteArray, start: Int = 0, length: Int = chunk.size, emit: Records): Int {
        val end = start + length
        // Where the chunk's index 0 is in the file.
        val base = offset - start
        val delimiter = delimiter
        val quote = quote
        var state = state
        var index = start
        if (pendingCrEnd >= 0 && index < end) {
            // The last chunk ended at a CR: an LF here belongs to it.
            val recordEnd = pendingCrEnd
            pendingCrEnd = -1
            if (chunk[index].toInt() == LF) index++
            offset = base + index
            if (!complete(recordEnd, emit)) return index - start
            state = FIELD_START
        }
        while (index < end) {
            if (state == QUOTED) {
                // Only a quote means anything in here.
                while (index < end && chunk[index].toInt() != quote) index++
                if (index == end) break
                index++
                state = QUOTE_CLOSED
                continue
            }
            // Outside quotes only a quote and a line break mean anything:
            // whether a quote opens a field shows in the byte before it.
            val run = index
            var byte = 0
            while (index < end) {
                byte = chunk[index].toInt()
                if (byte <= HIGHEST_STOP && (byte == LF || byte == CR || byte == quote)) break
                index++
            }
            if (index > run) state = if (chunk[index - 1].toInt() == delimiter) FIELD_START else UNQUOTED
            if (index == end) break
            if (byte == quote) {
                // At a field's start, or right after a closing quote.
                if (state != UNQUOTED) state = QUOTED
                index++
                continue
            }
            val recordEnd = base + index
            index++
            if (byte == CR) {
                if (index == end) {
                    pendingCrEnd = recordEnd
                    break
                }
                if (chunk[index].toInt() == LF) index++
            }
            offset = base + index
            if (!complete(recordEnd, emit)) return index - start
            state = FIELD_START
        }
        offset = base + end
        this.state = state
        return length
    }

    /**
     * Ends the stream: emits a last record without a line break, if any.
     * Returns true when a quoted field was still open, which the desktop
     * reports as an unterminated quote rather than repairing.
     */
    fun finish(emit: Records): Boolean {
        val unterminated = state == QUOTED
        if (pendingCrEnd >= 0) {
            val recordEnd = pendingCrEnd
            pendingCrEnd = -1
            complete(recordEnd, emit)
        } else if (recordStart < offset) {
            emit.record(recordStart, offset)
            recordStart = offset
        }
        return unterminated
    }

    private fun complete(end: Long, emit: Records): Boolean {
        val keepGoing = emit.record(recordStart, end)
        recordStart = offset
        state = FIELD_START
        return keepGoing
    }

    private companion object {
        const val CR = '\r'.code
        const val LF = '\n'.code
        const val NONE = 256

        /** The quote is the highest of the bytes that end a run. */
        const val HIGHEST_STOP = '"'.code

        const val FIELD_START = 0
        const val UNQUOTED = 1
        const val QUOTED = 2
        const val QUOTE_CLOSED = 3
    }
}

/** The UTF-8 byte order mark. At byte 0 of a file it is not data. */
val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

/**
 * Where the data of [source] starts: after a whole UTF-8 byte order mark at
 * byte 0, as on the desktop since 0.8.0, or at byte 0. Part of a mark, or a
 * mark later in the file, is data. Every walk from the start of the file
 * begins here, so a quote right after the mark opens the first field and the
 * per-byte loops stay as they were.
 */
fun startAfterMark(source: ByteSource): Long {
    val first = ByteArray(UTF8_BOM.size)
    var filled = 0
    while (filled < first.size) {
        val read = source.read(filled.toLong(), first, filled, first.size - filled)
        if (read <= 0) return 0
        filled += read
    }
    return if (first.contentEquals(UTF8_BOM)) UTF8_BOM.size.toLong() else 0
}
