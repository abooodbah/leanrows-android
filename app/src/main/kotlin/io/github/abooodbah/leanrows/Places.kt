package io.github.abooodbah.leanrows

import java.io.File
import java.io.IOException
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/*
 * The remembered places: where the reader stopped in each file. One small
 * text file holds a line for each: a hash that recognises the file, and
 * numbers for the place. It holds no name, address or text. The lines and
 * their rules are the desktop's (its ADR 0008), so the examples in the tests
 * are its examples too.
 */

/** FNV-1a, 64 bits, as the desktop keys its files. */
object Hash {
    const val START = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
    private const val PRIME = 0x100000001b3L

    fun of(bytes: ByteArray, from: Int = 0, to: Int = bytes.size, hash: Long = START): Long {
        var value = hash
        for (index in from until to) value = (value xor (bytes[index].toLong() and 0xff)) * PRIME
        return value
    }

    /** Adds [number] as its eight little-endian bytes. */
    fun with(hash: Long, number: Long): Long {
        var value = hash
        for (shift in 0 until 64 step 8) value = (value xor ((number ushr shift) and 0xff)) * PRIME
        return value
    }
}

/**
 * What recognises an open file: the first bytes of a text file, or what a
 * workbook's ZIP directory says of its parts. The address another app gives a
 * file is not used, because it can change from one time to the next.
 */
class FileKey private constructor(private val head: ByteArray?, private val directory: Long) {
    /** The bytes of the file that [content] covers now; 0 for a workbook. */
    val length: Int get() = head?.size ?: 0

    /**
     * The hash of the file's first [length] bytes, or null when the file has
     * no such start. A line may have been saved when the file was shorter.
     */
    fun content(length: Int = this.length): Long? = when {
        head == null -> if (length == 0) directory else null
        length in 1..head.size -> Hash.of(head, 0, length)
        else -> null
    }

    companion object {
        /** How much of the start of a text file its hash covers. */
        const val HEAD_BYTES = 16 * 1024

        /** A text file by its first bytes; a file that grows keeps its key. */
        fun text(firstBytes: ByteArray) =
            FileKey(if (firstBytes.size > HEAD_BYTES) firstBytes.copyOf(HEAD_BYTES) else firstBytes, 0)

        fun workbook(directory: Long) = FileKey(null, directory)
    }
}

/** Where the reader stopped, in the file's own order. */
data class Place(
    /** The shown sheet's place in the list of sheets, from 1; 0 for text files. */
    val sheet: Long = 0,
    /** The top row, from 0. */
    val row: Long = 0,
    /** The first column in view, from 0, as the file numbers them. */
    val column: Long = 0,
    /**
     * A row at or above [row], the byte it starts at, and the evidence that
     * the file still has it there. All 0 without one.
     */
    val anchorRow: Long = 0,
    val anchorOffset: Long = 0,
    val evidence: Long = 0,
) {
    /** Where a text file opens anyway. In a workbook the sheet is a place even at its top. */
    val isStart: Boolean get() = sheet == 0L && row == 0L && column == 0L

    val isValid: Boolean
        get() = sheet in 0 until LIMIT && row in 0 until LIMIT && column in 0 until LIMIT &&
            anchorRow in 0..row && anchorOffset in 0 until LIMIT

    private companion object {
        /** More than any file holds. */
        const val LIMIT = 1L shl 62
    }
}

/** The lines of the store, oldest first. */
class Places private constructor(private val lines: ArrayList<Line>) {
    constructor() : this(ArrayList())

    private class Line(val content: Long, val length: Int, val place: Place)

    val size: Int get() = lines.size

    /**
     * The place saved for a file: the line for the longest start the file
     * still has, then the newest.
     */
    fun get(file: FileKey): Place? {
        val contents = HashMap<Int, Long?>()
        var best: Line? = null
        for (line in lines) {
            if (line.length < (best?.length ?: 0)) continue
            if (contents.getOrPut(line.length) { file.content(line.length) } == line.content) best = line
        }
        return best?.place
    }

    /**
     * Saves a file's place as the newest line, in place of the line for the
     * same content. The start of a file is saved only over a place it had: a
     * file read from its start leaves no line. Returns whether anything changed.
     */
    fun set(file: FileKey, place: Place): Boolean {
        val content = file.content() ?: return false
        if (!place.isValid || (place.isStart && get(file)?.isStart != false)) return false
        lines.removeAll { it.content == content && it.length == file.length }
        lines += Line(content, file.length, place)
        dropOldest(lines)
        return true
    }

    /**
     * `v1 <content> <length> <path> <sheet> <row> <column> <anchor row>
     * <anchor offset> <evidence>`: hashes in 16 hexadecimal digits, the rest
     * in decimal, one space between. The path is the desktop's; here it is 0.
     */
    fun toText(): String = buildString(lines.size * 96) {
        for (line in lines) {
            val place = line.place
            append("v1 ").append(hex(line.content)).append(' ').append(line.length).append(' ').append(NO_PATH)
            for (number in longArrayOf(place.sheet, place.row, place.column, place.anchorRow, place.anchorOffset)) {
                append(' ').append(number)
            }
            append(' ').append(hex(place.evidence)).append('\n')
        }
    }

    companion object {
        /** The most files the store remembers; the oldest line is dropped first. */
        const val MAX_PLACES = 1000

        /** The most bytes read from the store. A full store is about half of it. */
        const val MAX_FILE_BYTES = 256 * 1024
        private const val NO_PATH = "0000000000000000"
        private const val CONTENT_AT = 3
        private const val LENGTH_AT = CONTENT_AT + 17

        /** Reads the store's text. A line that breaks the rules is dropped, and only the newest are kept. */
        fun parse(text: String): Places = Places(text.lineSequence().mapNotNullTo(ArrayList(), ::parseLine).also(::dropOldest))

        /**
         * [parse] for one file: only the lines that may be its own are read
         * whole, so opening does not wait for the other places.
         */
        fun parseFor(text: String, file: FileKey): Places {
            val contents = HashMap<String, String?>()
            val found = ArrayList<Line>()
            var start = 0
            while (start < text.length) {
                val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
                val lengthEnd = text.indexOf(' ', start + LENGTH_AT)
                if (lengthEnd in start + LENGTH_AT + 1 until end) {
                    val length = text.substring(start + LENGTH_AT, lengthEnd)
                    val content = contents.getOrPut(length) { number(length)?.let { file.content(it.toInt()) }?.let(::hex) }
                    if (content != null && text.startsWith(content, start + CONTENT_AT)) {
                        parseLine(text.substring(start, end))?.let { found += it }
                    }
                }
                start = end + 1
            }
            return Places(found)
        }

        private fun parseLine(text: String): Line? {
            val parts = text.split(' ')
            if (parts.size != 10 || parts[0] != "v1" || parts[3] != NO_PATH) return null
            val content = hash(parts[1]) ?: return null
            val length = number(parts[2])?.takeIf { it <= FileKey.HEAD_BYTES } ?: return null
            val numbers = LongArray(5) { number(parts[4 + it]) ?: return null }
            val evidence = hash(parts[9]) ?: return null
            val place = Place(numbers[0], numbers[1], numbers[2], numbers[3], numbers[4], evidence)
            return if (place.isValid) Line(content, length.toInt(), place) else null
        }

        private fun hex(value: Long): String = java.lang.Long.toHexString(value).padStart(16, '0')

        private fun hash(text: String): Long? =
            if (text.length == 16 && text.all { it in '0'..'9' || it in 'a'..'f' }) java.lang.Long.parseUnsignedLong(text, 16) else null

        private fun number(text: String): Long? = if (text.all { it in '0'..'9' }) text.toLongOrNull() else null

        private fun dropOldest(lines: ArrayList<Line>) {
            if (lines.size > MAX_PLACES) lines.subList(0, lines.size - MAX_PLACES).clear()
        }
    }
}

/**
 * The store of the remembered places, [file]. It is a convenience: a missing
 * or damaged file has no places, a write that fails keeps the last saved
 * ones, and neither stops a file from opening. Writes happen on one thread
 * of their own, in order.
 */
class PlaceStore(private val file: File) {
    /** The place saved for [key]. Waits for a write that is still under way. */
    fun find(key: FileKey): Place? {
        finishWrites()
        return Places.parseFor(read(), key).get(key)
    }

    /** Saves the place of [key] in the background. */
    fun save(key: FileKey, place: Place) = write {
        val places = Places.parse(read())
        if (!places.set(key, place)) return@write
        file.parentFile?.mkdirs()
        // Written whole to a new file that then replaces the old one.
        val next = File(file.path + ".new")
        try {
            next.writeText(places.toText())
            if (!next.renameTo(file)) next.delete()
        } catch (error: IOException) {
            next.delete()
        }
    }

    /** Forgets every remembered place. Returns false when the file could not be removed. */
    fun forgetAll(): Boolean {
        write { file.delete() }
        finishWrites()
        return !file.exists()
    }

    /** Waits, for two seconds at most, until everything given to [save] is in the file. */
    fun finishWrites() {
        try {
            lastWrite?.get(2, TimeUnit.SECONDS)
        } catch (error: Exception) {
            // The last saved places stay.
        }
    }

    private fun read(): String = try {
        file.inputStream().use { input ->
            val bytes = ByteArray(minOf(file.length(), Places.MAX_FILE_BYTES.toLong()).toInt())
            var filled = 0
            while (filled < bytes.size) {
                val read = input.read(bytes, filled, bytes.size - filled)
                if (read < 0) break
                filled += read
            }
            // Every byte of a good line is ASCII.
            String(bytes, 0, filled, Charsets.ISO_8859_1)
        }
    } catch (error: IOException) {
        ""
    }

    private companion object {
        /** One thread for every window of the app; it ends when it has nothing to do. */
        val writer = ThreadPoolExecutor(1, 1, 1, TimeUnit.SECONDS, LinkedBlockingQueue()).apply { allowCoreThreadTimeOut(true) }

        @Volatile var lastWrite: Future<*>? = null

        @Synchronized
        fun write(action: () -> Unit) {
            lastWrite = writer.submit(action)
        }
    }
}
