package io.github.abooodbah.leanrows

import java.io.ByteArrayOutputStream

/*
 * Reading the bytes of a text file as text, as desktop LeanRows 0.8.0 does
 * (ADR 0003 amendment, encoding.rs). UTF-8 is the default. Windows-1252 is
 * chosen only when the file's first 64 KiB are not valid UTF-8 and hold no
 * valid UTF-8 character of two or more bytes. Record boundaries stay byte
 * rules: both encodings keep ASCII separators, quotes and line breaks.
 */

/** The character encoding a text file is read with, as on the desktop since 0.8.0. */
enum class TextEncoding(
    /** The encoding's name, the same in every language. */
    val label: String,
) {
    UTF8("UTF-8"),
    WINDOWS_1252("Windows-1252"),
    ;

    /** [text] written in this encoding, or null when it has a character the encoding has no byte for. */
    fun encode(text: String): ByteArray? {
        if (this == UTF8) return text.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(text.length)
        var index = 0
        while (index < text.length) {
            val code = text.codePointAt(index)
            val byte = windows1252Byte(code)
            if (byte < 0) return null
            out.write(byte)
            index += Character.charCount(code)
        }
        return out.toByteArray()
    }

    /** The first character of [text] (a code point) this encoding has no byte for, or null. */
    fun unwritable(text: String): Int? {
        if (this == UTF8) return null
        var index = 0
        while (index < text.length) {
            val code = text.codePointAt(index)
            if (windows1252Byte(code) < 0) return code
            index += Character.charCount(code)
        }
        return null
    }

    companion object {
        /**
         * Chooses the encoding for a text file from [sample], its first bytes
         * from byte 0. [wholeFile] says whether the sample holds the entire
         * file: a UTF-8 sequence cut off by the end of the sample is an error
         * only then. A UTF-8 byte order mark means UTF-8. A UTF-16 byte order
         * mark or a NUL byte keeps UTF-8 too: UTF-16 and other encodings are
         * out of scope and are shown as before.
         */
        fun detect(sample: ByteArray, wholeFile: Boolean): TextEncoding {
            if (startsWith(sample, UTF8_BOM) || startsWith(sample, UTF16_LE) || startsWith(sample, UTF16_BE)) return UTF8
            if (sample.contains(0)) return UTF8
            var invalid = false
            var index = 0
            while (index < sample.size) {
                if (sample[index] >= 0) {
                    index++
                    continue
                }
                val length = utf8Sequence(sample, index)
                when {
                    // One valid character of two or more bytes keeps UTF-8.
                    length > 0 -> return UTF8
                    length == 0 -> {
                        if (wholeFile) invalid = true
                        break
                    }
                    else -> {
                        invalid = true
                        index -= length
                    }
                }
            }
            return if (invalid) WINDOWS_1252 else UTF8
        }

        private val UTF16_LE = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        private val UTF16_BE = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

        private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean =
            bytes.size >= prefix.size && prefix.indices.all { bytes[it] == prefix[it] }

        /**
         * The UTF-8 sequence that starts at [index] with a byte from 0x80: its
         * length when it is a valid character; 0 when the bytes run out first
         * and those there are a valid start; otherwise minus the number of
         * bytes that are not text, as Rust's `Utf8Error::error_len` counts them.
         */
        private fun utf8Sequence(bytes: ByteArray, index: Int): Int {
            val lead = bytes[index].toInt() and 0xFF
            val length = when (lead) {
                in 0xC2..0xDF -> 2
                in 0xE0..0xEF -> 3
                in 0xF0..0xF4 -> 4
                else -> return -1
            }
            // The second byte's range rules out overlong forms, surrogates and code points past U+10FFFF.
            val low = when (lead) {
                0xE0 -> 0xA0
                0xF0 -> 0x90
                else -> 0x80
            }
            val high = when (lead) {
                0xED -> 0x9F
                0xF4 -> 0x8F
                else -> 0xBF
            }
            for (offset in 1 until length) {
                if (index + offset >= bytes.size) return 0
                val next = bytes[index + offset].toInt() and 0xFF
                val ok = if (offset == 1) next in low..high else next in 0x80..0xBF
                if (!ok) return -offset
            }
            return length
        }
    }
}

/**
 * Windows-1252 bytes 0x80 to 0x9F as code points; 0 marks the five bytes the
 * encoding does not define. Bytes below 0x80 are ASCII, and bytes from 0xA0
 * are the code points of the same value.
 */
private val WINDOWS_1252_HIGH = intArrayOf(
    0x20AC, 0, 0x201A, 0x0192, 0x201E, 0x2026, 0x2020, 0x2021, 0x02C6, 0x2030, 0x0160, 0x2039,
    0x0152, 0, 0x017D, 0, 0, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2013, 0x2014, 0x02DC,
    0x2122, 0x0161, 0x203A, 0x0153, 0, 0x017E, 0x0178,
)

/** The code point Windows-1252 byte [byte] (0 to 255) stands for, or -1 for the five it does not define. */
internal fun windows1252Char(byte: Int): Int {
    if (byte !in 0x80..0x9F) return byte
    val code = WINDOWS_1252_HIGH[byte - 0x80]
    return if (code == 0) -1 else code
}

/** The byte for [code] in Windows-1252, or -1 when it has none. */
private fun windows1252Byte(code: Int): Int {
    if (code < 0x80 || code in 0xA0..0xFF) return code
    val index = WINDOWS_1252_HIGH.indexOf(code)
    return if (code != 0 && index >= 0) 0x80 + index else -1
}

/**
 * The UTF-8 of the character each Windows-1252 byte from 0x80 sorts as: its
 * character, or for the five undefined bytes the code point of the same
 * value. Keys of a Windows-1252 file are compared as this UTF-8, whose byte
 * order is the characters' order, as on the desktop.
 */
internal val WINDOWS_1252_SORT_UTF8: Array<ByteArray> = Array(0x80) { index ->
    val byte = 0x80 + index
    val code = windows1252Char(byte).let { if (it < 0) byte else it }
    String(Character.toChars(code)).toByteArray(Charsets.UTF_8)
}
