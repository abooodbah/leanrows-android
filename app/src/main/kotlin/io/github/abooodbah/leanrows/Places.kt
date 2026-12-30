package io.github.abooodbah.leanrows

import java.io.File

/* The remembered places. Only the shape of the code is here yet, so that the tests build and fail. */

object Hash {
    const val START = 0L

    fun of(bytes: ByteArray): Long = bytes.size.toLong()

    fun with(hash: Long, number: Long): Long = hash + number
}

@Suppress("UNUSED_PARAMETER")
class FileKey private constructor() {
    fun content(): Long? = null

    companion object {
        const val HEAD_BYTES = 16 * 1024

        fun text(firstBytes: ByteArray) = FileKey()

        fun workbook(directory: Long) = FileKey()
    }
}

data class Place(
    val sheet: Long = 0,
    val row: Long = 0,
    val column: Long = 0,
    val anchorRow: Long = 0,
    val anchorOffset: Long = 0,
    val evidence: Long = 0,
)

@Suppress("UNUSED_PARAMETER")
class Places {
    val size: Int get() = 0

    fun get(file: FileKey): Place? = null

    fun set(file: FileKey, place: Place): Boolean = false

    fun toText(): String = ""

    companion object {
        const val MAX_PLACES = 1000
        const val MAX_FILE_BYTES = 256 * 1024

        fun parse(text: String): Places = Places()

        fun parseFor(text: String, file: FileKey): Places = Places()
    }
}

@Suppress("UNUSED_PARAMETER")
class PlaceStore(private val file: File) {
    fun find(key: FileKey): Place? = null

    fun save(key: FileKey, place: Place) = Unit

    fun forgetAll(): Boolean = !file.exists() || file.delete()

    fun finishWrites() = Unit
}
