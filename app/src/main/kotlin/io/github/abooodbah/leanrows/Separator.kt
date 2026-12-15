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
