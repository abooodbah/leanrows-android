package io.github.abooodbah.leanrows

/**
 * Finds record boundaries in a byte stream without keeping the bytes, as the
 * desktop CsvBoundaryScanner and LineBoundaryScanner do. A record ends at LF,
 * CR or CRLF, except inside a quoted field of a delimited format. Feed chunks
 * in order; [emit] gets each record's start and end offsets (the end excludes
 * the line break) and returns false to stop.
 *
 * A UTF-8 byte order mark at byte 0 is not data, as on the desktop since
 * 0.8.0: a scanner that starts at 0 consumes it before the first record,
 * however the chunks split it, so no record includes it and a quote right
 * after it opens the first field. Part of a mark, or a mark anywhere else, is
 * data.
 */
class RecordScanner(private val format: Format, private val startOffset: Long = 0) {
    private enum class State { FIELD_START, UNQUOTED, QUOTED, QUOTE_CLOSED }

    private var state = State.FIELD_START
    private var recordStart = startOffset
    private var pendingCrEnd = -1L

    /** Bytes of a byte order mark matched at byte 0 so far, or [MARK_DONE] or [MARK_SKIPPED]. */
    private var mark = if (startOffset == 0L) 0 else MARK_DONE

    /** Where the first record starts: after a byte order mark at byte 0, or where the scanner started. */
    val dataStart: Long get() = if (mark == MARK_SKIPPED) UTF8_BOM.size.toLong() else startOffset

    /** The absolute position after every byte consumed so far. */
    var offset = startOffset
        private set

    /** Bytes of [chunk] consumed. Less than [length] only when [emit] stopped. */
    fun feed(chunk: ByteArray, start: Int = 0, length: Int = chunk.size, emit: (Long, Long) -> Boolean): Int {
        val delimiter = format.delimiter
        var index = start
        val end = start + length
        // Before the first record, outside the loop below, which runs for every byte.
        while (mark >= 0 && index < end) {
            if (chunk[index] != UTF8_BOM[mark]) {
                // Part of a mark is data: those bytes start an unquoted field.
                if (mark > 0 && delimiter != null) state = State.UNQUOTED
                mark = MARK_DONE
                break
            }
            mark++
            offset++
            index++
            if (mark == UTF8_BOM.size) {
                mark = MARK_SKIPPED
                recordStart = offset
            }
        }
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
        const val MARK_DONE = -1
        const val MARK_SKIPPED = -2
    }
}

/** The UTF-8 byte order mark. At byte 0 of a file it is not data. */
val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
