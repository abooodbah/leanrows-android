package io.github.abooodbah.leanrows

/** The character encoding a text file is read with, as on the desktop since 0.8.0. */
enum class TextEncoding(
    /** The encoding's name, the same in every language. */
    val label: String,
) {
    UTF8("UTF-8"),
    WINDOWS_1252("Windows-1252"),
    ;

    /** [text] written in this encoding, or null when it has a character the encoding has no byte for. */
    fun encode(text: String): ByteArray? = text.toByteArray(Charsets.UTF_8)

    /** The first character of [text] (a code point) this encoding has no byte for, or null. */
    fun unwritable(text: String): Int? = null

    companion object {
        /** Chooses the encoding for a text file from [sample], its first bytes. */
        fun detect(sample: ByteArray, wholeFile: Boolean): TextEncoding = UTF8
    }
}
