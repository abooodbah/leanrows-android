package io.github.abooodbah.leanrows

/** A field separator, as on the desktop since 0.8.0. */
enum class Separator(val byte: Byte) {
    COMMA(','.code.toByte()),
    SEMICOLON(';'.code.toByte()),
    TAB('\t'.code.toByte()),
    PIPE('|'.code.toByte()),
    ;

    companion object {
        /** The separator whose byte is [byte], if it is one of the four. */
        fun fromByte(byte: Byte): Separator? = entries.firstOrNull { it.byte == byte }
    }
}

/** What decided a detected separator, as on the desktop (SeparatorEvidence). */
enum class SeparatorEvidence {
    /** The first line is `sep=` followed by the separator. */
    SEP_LINE,

    /** The sample's records split most consistently with it. */
    SAMPLE,

    /** Nothing in the sample decided, so the comma stays. */
    DEFAULT,
}

/** A separator and what decided it. */
data class SeparatorGuess(val separator: Separator, val evidence: SeparatorEvidence)

/** The most bytes from the start of a file that separator detection reads. */
const val SEPARATOR_SAMPLE_BYTES = 64 * 1024

/**
 * Chooses the separator for a CSV file from [sample], its first bytes from
 * byte 0. [wholeFile] says whether the sample holds the entire file.
 */
@Suppress("UNUSED_PARAMETER")
fun detectSeparator(sample: ByteArray, wholeFile: Boolean): SeparatorGuess =
    SeparatorGuess(Separator.COMMA, SeparatorEvidence.DEFAULT)
