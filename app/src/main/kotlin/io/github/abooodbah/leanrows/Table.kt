package io.github.abooodbah.leanrows

import java.io.IOException

/**
 * Random-access reads of the open file. The background scan and the screen
 * read at the same time, so implementations must allow concurrent calls
 * (positional reads such as pread do).
 */
interface ByteSource {
    val size: Long

    /** Reads up to [length] bytes at [position]; returns the count, 0 or less at the end. */
    fun read(position: Long, into: ByteArray, offset: Int, length: Int): Int
}

class ByteArraySource(private val bytes: ByteArray) : ByteSource {
    override val size: Long get() = bytes.size.toLong()

    override fun read(position: Long, into: ByteArray, offset: Int, length: Int): Int {
        if (position >= bytes.size) return -1
        val count = minOf(length.toLong(), bytes.size - position).toInt()
        System.arraycopy(bytes, position.toInt(), into, offset, count)
        return count
    }
}

/** The device is about to run out of space for a copy or a sort. */
class NotEnoughSpace : IOException("not enough free space for a copy")

/** One row as shown: its number (from 1) and its cells. */
class Row(val number: Long, val cells: List<String>)

/**
 * What the first screen shows: [rows] of the file from row [first] on, which
 * starts a window, with [row] at the top and [column] at the left.
 */
class FirstRows(val first: Long, val rows: List<Row>, val row: Long, val column: Int)

/**
 * A row-based file opened read-only. [scan] walks it once in the background
 * to count rows and keep a bounded set of checkpoints; [rows] reads any
 * window of rows by seeking to the nearest checkpoint. Only the rows asked
 * for are ever held as text, so memory follows the screen, not the file.
 */
class Table(val source: ByteSource, val format: Format) {
    val index = RowIndex()

    @Volatile var scanned = false
        private set

    @Volatile var unterminatedQuote = false
        private set

    @Volatile var rowCount = 0L
        private set

    /** Where row 0 starts: after a byte order mark at byte 0, which is not data. Read once. */
    val dataStart: Long by lazy { startAfterMark(source) }

    /** Bytes the scan has read so far. */
    @Volatile var scannedBytes = 0L
        private set

    /**
     * Reads the whole file once, in [CHUNK] steps. [progress] is called with
     * the rows found so far after each step; [cancelled] stops the walk early.
     * Returns false when cancelled.
     */
    fun scan(cancelled: () -> Boolean = { false }, progress: (Long) -> Unit = {}): Boolean {
        val buffer = ByteArray(CHUNK)
        val start = dataStart
        val scanner = RecordScanner(format, start)
        var position = start
        val rows = Counter(index)
        while (true) {
            if (cancelled()) return false
            val read = source.read(position, buffer, 0, buffer.size)
            if (read <= 0) break
            scanner.feed(buffer, 0, read, rows)
            position += read
            rowCount = rows.count
            scannedBytes = position
            checkAnchor()
            progress(rows.count)
        }
        unterminatedQuote = scanner.finish(rows)
        rowCount = rows.count
        scanned = true
        checkAnchor()
        progress(rows.count)
        return true
    }

    /** Counts the rows and hands the index the ones it keeps. */
    private class Counter(private val index: RowIndex) : RecordScanner.Records {
        var count = 0L
        private var next = 0L

        override fun record(start: Long, end: Long): Boolean {
            if (count == next) {
                index.observe(count, start)
                next = index.nextRow
            }
            count++
            return true
        }
    }

    /** Rows [first] to [first] + [count] - 1 (0-based), or fewer at the end. */
    fun rows(first: Long, count: Int): List<Row> = rowsWithin(first, count, Long.MAX_VALUE).orEmpty()

    /** [rows], or null when finding them takes more than [limit] bytes of the file. */
    private fun rowsWithin(first: Long, count: Int, limit: Long): List<Row>? {
        if (count <= 0) return emptyList()
        val (checkpointRow, checkpointOffset) = nearest(first)
        val spans = ArrayList<LongArray>(count)
        // Before the scan has a checkpoint, row 0 starts after a byte order mark.
        val start = maxOf(checkpointOffset, dataStart)
        val scanner = RecordScanner(format, start)
        val buffer = ByteArray(CHUNK)
        var position = start
        var row = checkpointRow
        val last = first + count
        val collect = RecordScanner.Records { start, end ->
            if (row >= first && row < last) spans += longArrayOf(row, start, end)
            row++
            row < last
        }
        var more = true
        while (more) {
            if (position - start >= limit) return null
            val read = source.read(position, buffer, 0, buffer.size)
            if (read <= 0) {
                scanner.finish(collect)
                break
            }
            val consumed = scanner.feed(buffer, 0, read, collect)
            position += consumed
            more = consumed == read
        }
        val record = ByteArray(Fields.MAX_RECORD_BYTES)
        return spans.map { (number, start, end) ->
            val length = minOf(end - start, Fields.MAX_RECORD_BYTES.toLong()).toInt()
            var filled = 0
            while (filled < length) {
                val read = source.read(start + filled, record, filled, length - filled)
                if (read <= 0) throw IOException("the file ended early")
                filled += read
            }
            Row(number + 1, Fields.cells(record, length, format, end - start > Fields.MAX_RECORD_BYTES))
        }
    }

    // Opening where the reader stopped

    /** A row and the byte it starts at. */
    private class Anchor(val row: Long, val offset: Long)

    /**
     * A row start from the last time the file was open, while the scan has
     * not reached it. Rows after it are read from it, without waiting.
     */
    @Volatile private var anchor: Anchor? = null

    /** Whether the scan has yet to reach the row the first rows were found from. */
    val hasAnchor: Boolean get() = anchor != null

    /**
     * Set when the scan found the anchor's row elsewhere, so rows read from
     * it carry wrong numbers and must be read again.
     */
    @Volatile var anchorWasWrong = false
        private set

    /** The nearest known row start at or before [row]. */
    private fun nearest(row: Long): Pair<Long, Long> {
        val indexed = index.nearest(row)
        val anchor = anchor ?: return indexed
        return if (anchor.row in indexed.first + 1..row) anchor.row to anchor.offset else indexed
    }

    /**
     * Whether rows from [row] on can be read now. Rows between the scan and
     * the anchor wait for the scan: reading them would walk up to them a
     * second time.
     */
    fun canRead(row: Long): Boolean {
        val anchor = anchor ?: return true
        return anchor.row <= row || rowCount > row
    }

    /**
     * The first rows, for the first screen, or null when they take more of
     * the file than a screen should wait for, or when there are none.
     */
    fun firstRows(): FirstRows? =
        rowsWithin(0, WINDOW, FIRST_ROWS_BYTES)?.takeIf { it.isNotEmpty() }?.let { FirstRows(0, it, 0, 0) }

    /**
     * The rows around [place]. A file that is shorter now gives its last
     * rows. Null when the place is not found within about one frame: then the
     * top is shown and the scan finds the row.
     */
    fun rowsAt(place: Place): FirstRows? {
        if (useAnchor(place)) {
            around(place.row, place.column)?.let { return it }
            anchor = null
        }
        val row = find(place.row) ?: return null
        return around(row, place.column)
    }

    /** Two windows of rows, so the screen is full whichever row of its window [row] is. */
    private fun around(row: Long, column: Long): FirstRows? {
        val window = row / WINDOW - if (row % WINDOW < WINDOW / 2 && row >= WINDOW) 1 else 0
        val first = window * WINDOW
        val rows = rowsWithin(first, 2 * WINDOW, PLACE_BYTES)
        if (rows.isNullOrEmpty()) return null
        return FirstRows(first, rows, minOf(row, first + rows.size - 1), column.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }

    /**
     * Uses the row start saved with [place] when the file still has a row
     * there: the same bytes around it and the same separator. A file that
     * only grew does. The scan checks the row's number later.
     */
    private fun useAnchor(place: Place): Boolean {
        val saved = Anchor(place.anchorRow, place.anchorOffset)
        if (saved.row == 0L || evidence(saved) != place.evidence) return false
        anchor = saved
        return true
    }

    /**
     * Walks the file from its start to [row] for at most [FIND_NANOS] and
     * keeps a row start a little above it. Returns the row, or the last one
     * of a shorter file.
     */
    private fun find(row: Long): Long? {
        val until = System.nanoTime() + FIND_NANOS
        val start = dataStart
        val scanner = RecordScanner(format, start)
        val buffer = ByteArray(CHUNK)
        val above = maxOf(0, row - ROWS_ABOVE)
        var seen = 0L
        var kept: Anchor? = null
        val count = RecordScanner.Records { from, _ ->
            if (seen == above && above > 0) kept = Anchor(above, from)
            seen++ < row
        }
        var position = start
        while (true) {
            val read = source.read(position, buffer, 0, buffer.size)
            if (read <= 0) {
                scanner.finish(count)
                break
            }
            if (scanner.feed(buffer, 0, read, count) < read) break
            position += read
            if (System.nanoTime() > until) return null
        }
        if (seen == 0L) return null
        anchor = kept
        return minOf(row, seen - 1)
    }

    /** [place] with the row start that finds its row again without a scan. */
    fun withAnchor(place: Place): Place {
        val (row, offset) = nearest(maxOf(0, place.row - ROWS_ABOVE))
        val evidence = (if (row > 0) evidence(Anchor(row, offset)) else null) ?: return place
        return place.copy(anchorRow = row, anchorOffset = offset, evidence = evidence)
    }

    /** A hash of the row's number, its place and the bytes on both sides of it; null when it cannot be read. */
    private fun evidence(anchor: Anchor): Long? {
        if (anchor.offset <= 0 || anchor.offset >= source.size) return null
        val from = maxOf(0, anchor.offset - EVIDENCE_BYTES)
        val around = ByteArray((minOf(source.size, anchor.offset + EVIDENCE_BYTES) - from).toInt())
        var filled = 0
        while (filled < around.size) {
            val read = try {
                source.read(from + filled, around, filled, around.size - filled)
            } catch (error: IOException) {
                return null
            }
            if (read <= 0) return null
            filled += read
        }
        val hash = Hash.of(byteArrayOf(format.delimiter ?: 0))
        return Hash.of(around, hash = Hash.with(Hash.with(hash, anchor.row), anchor.offset))
    }

    /** Once the scan has passed the anchor, checks its row number and lets it go. */
    private fun checkAnchor() {
        val passed = anchor ?: return
        if (rowCount <= passed.row && !scanned) return
        val right = rowCount > passed.row && startOf(passed.row) == passed.offset
        if (!right) anchorWasWrong = true
        anchor = null
    }

    /** The byte that [row] starts at, which the scan has passed. */
    private fun startOf(row: Long): Long {
        val (checkpointRow, checkpointOffset) = index.nearest(row)
        if (checkpointRow == row) return checkpointOffset
        val scanner = RecordScanner(format, maxOf(checkpointOffset, dataStart))
        val buffer = ByteArray(CHUNK)
        var at = checkpointRow
        var found = -1L
        val find = RecordScanner.Records { from, _ -> if (at++ == row) { found = from; false } else true }
        var position = scanner.offset
        while (found < 0) {
            val read = source.read(position, buffer, 0, buffer.size)
            if (read <= 0) {
                scanner.finish(find)
                break
            }
            position += scanner.feed(buffer, 0, read, find)
        }
        return found
    }

    companion object {
        /** How much of the file the first screen may wait for: far more than its rows usually take. */
        private const val FIRST_ROWS_BYTES = 1024L * 1024

        /** The same for a place, which can be some way after its row start. */
        private const val PLACE_BYTES = 8L * 1024 * 1024

        /** How long opening may look for a place that its row start does not find: about one frame. */
        private const val FIND_NANOS = 15_000_000L

        /** The row start is this far above the place, so the rows just above it can be read too. */
        private const val ROWS_ABOVE = 2L * 128

        /** The bytes on each side of a row start that its evidence covers. */
        private const val EVIDENCE_BYTES = 128L

        const val CHUNK = 64 * 1024

        /** Rows read at once, as the desktop's viewport. */
        const val WINDOW = 128
    }
}
