package io.github.abooodbah.leanrows

/**
 * Finds record boundaries in a byte stream without keeping the bytes, as the
 * desktop CsvBoundaryScanner and LineBoundaryScanner do. A record ends at LF,
 * CR or CRLF, except inside a quoted field of a delimited format. Feed chunks
 * in order; [emit] gets each record's start and end offsets (the end excludes
 * the line break) and returns false to stop.
 */
class RecordScanner(private val format: Format, startOffset: Long = 0) {
    fun interface Records : (Long, Long) -> Boolean

    private enum class State { FIELD_START, UNQUOTED, QUOTED, QUOTE_CLOSED }

    private var state = State.FIELD_START
    private var recordStart = startOffset
    private var pendingCrEnd = -1L

    /** The absolute position after every byte consumed so far. */
    var offset = startOffset
        private set

    /** Bytes of [chunk] consumed. Less than [length] only when [emit] stopped. */
    fun feed(chunk: ByteArray, start: Int = 0, length: Int = chunk.size, emit: (Long, Long) -> Boolean): Int {
        val delimiter = format.delimiter
        var index = start
        val end = start + length
        while (index < end) {
            val byte = chunk[index]
            if (pendingCrEnd >= 0) {
                val recordEnd = pendingCrEnd
                pendingCrEnd = -1
                if (byte == LF) {
                    offset++
                    index++
                    if (!complete(recordEnd, emit)) return index - start
                    continue
                }
                if (!complete(recordEnd, emit)) return index - start
            }
            if (state != State.QUOTED && byte == CR) {
                pendingCrEnd = offset
                offset++
                index++
                continue
            }
            if (state != State.QUOTED && byte == LF) {
                val recordEnd = offset
                offset++
                index++
                if (!complete(recordEnd, emit)) return index - start
                continue
            }
            if (delimiter != null) {
                state = when (state) {
                    State.FIELD_START -> when (byte) {
                        Format.QUOTE -> State.QUOTED
                        delimiter -> State.FIELD_START
                        else -> State.UNQUOTED
                    }
                    State.UNQUOTED -> if (byte == delimiter) State.FIELD_START else State.UNQUOTED
                    State.QUOTED -> if (byte == Format.QUOTE) State.QUOTE_CLOSED else State.QUOTED
                    State.QUOTE_CLOSED -> when (byte) {
                        Format.QUOTE -> State.QUOTED
                        delimiter -> State.FIELD_START
                        else -> State.UNQUOTED
                    }
                }
            }
            offset++
            index++
        }
        return length
    }

    /**
     * Ends the stream: emits a last record without a line break, if any.
     * Returns true when a quoted field was still open, which the desktop
     * reports as an unterminated quote rather than repairing.
     */
    fun finish(emit: (Long, Long) -> Boolean): Boolean {
        val unterminated = state == State.QUOTED
        if (pendingCrEnd >= 0) {
            val recordEnd = pendingCrEnd
            pendingCrEnd = -1
            complete(recordEnd, emit)
        } else if (recordStart < offset) {
            emit(recordStart, offset)
            recordStart = offset
        }
        return unterminated
    }

    private fun complete(end: Long, emit: (Long, Long) -> Boolean): Boolean {
        val keepGoing = emit(recordStart, end)
        recordStart = offset
        state = State.FIELD_START
        return keepGoing
    }

    private companion object {
        const val CR: Byte = '\r'.code.toByte()
        const val LF: Byte = '\n'.code.toByte()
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
