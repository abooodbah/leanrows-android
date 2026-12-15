package io.github.abooodbah.leanrows

/*
 * Choosing the field separator of a CSV file from a bounded sample of its
 * first bytes, as desktop LeanRows 0.8.0 does (ADR 0006, separator.rs):
 *
 * 1. A first line `sep=` followed by one of the four separators decides.
 * 2. Otherwise each separator splits the sample's records into fields with
 *    the same quote rules the scanner uses. A record the sample cuts off and
 *    an empty record do not count, and only the first 256 records count. A
 *    separator fits when the most common field count is at least 2 and at
 *    least 90% of the records have it.
 * 3. Among the separators that fit, the one with the larger share of records
 *    at that count wins. On a tie, a comma whose every use sits between two
 *    digits loses (decimal commas), then the separator that gives more
 *    fields wins, then the comma does.
 * 4. When nothing fits, a separator that splits at least 90% of the records
 *    into two or more fields wins if it is the only one that does: rows of
 *    different lengths, such as a header shorter than the data.
 * 5. Otherwise, or when two separators other than the comma tie all the way,
 *    the comma stays.
 */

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

/** The most records of the sample that count. */
private const val SAMPLE_RECORDS = 256

/**
 * Chooses the separator for a CSV file from [sample], its first bytes from
 * byte 0. [wholeFile] says whether the sample holds the entire file; when it
 * does not, its last record may be cut and does not count.
 */
fun detectSeparator(sample: ByteArray, wholeFile: Boolean): SeparatorGuess {
    val comma = Profile.of(sample, wholeFile, Separator.COMMA)
    comma.sepLine?.let { return SeparatorGuess(it, SeparatorEvidence.SEP_LINE) }
    val candidates = listOf(
        comma,
        Profile.of(sample, wholeFile, Separator.SEMICOLON),
        Profile.of(sample, wholeFile, Separator.TAB),
        Profile.of(sample, wholeFile, Separator.PIPE),
    )
    var best: Profile? = null
    var tied = false
    for (candidate in candidates) {
        if (!candidate.fits()) continue
        val leader = best
        val rank = if (leader == null) 1 else candidate.rank(leader)
        if (rank > 0) {
            best = candidate
            tied = false
        } else if (rank == 0) {
            tied = true
        }
    }
    val winner = if (best != null) {
        if (tied) null else best.separator
    } else {
        candidates.filter { it.splits() }.singleOrNull()?.separator
    }
    return if (winner == null) {
        SeparatorGuess(Separator.COMMA, SeparatorEvidence.DEFAULT)
    } else {
        SeparatorGuess(winner, SeparatorEvidence.SAMPLE)
    }
}

/** How one separator splits the sample. */
private class Profile(val separator: Separator) {
    /** Records that count. */
    var records = 0

    /** The most common field count, the larger one on a tie. */
    var fields = 0

    /** Records with that many fields. */
    var matches = 0

    /** Records with two or more fields. */
    var split = 0

    /** Separators outside quotes, and those of them between two ASCII digits. */
    var delimiters = 0
    var betweenDigits = 0

    /** The separator a first line `sep=` names. */
    var sepLine: Separator? = null

    /** Whether this separator splits the sample consistently enough. */
    fun fits(): Boolean = fields >= 2 && matches.toLong() * 10 >= records.toLong() * 9

    /** Whether this separator splits nearly every record, whatever the field counts. */
    fun splits(): Boolean = records > 0 && split.toLong() * 10 >= records.toLong() * 9

    /** Every comma it splits on sits between two digits. */
    fun onlyDecimalCommas(): Boolean = separator == Separator.COMMA && delimiters > 0 && betweenDigits == delimiters

    /** How this profile ranks against [other]: above 0 when it wins. */
    fun rank(other: Profile): Int {
        val share = (matches.toLong() * other.records).compareTo(other.matches.toLong() * records)
        if (share != 0) return share
        val decimal = other.onlyDecimalCommas().compareTo(onlyDecimalCommas())
        if (decimal != 0) return decimal
        val more = fields.compareTo(other.fields)
        if (more != 0) return more
        return (separator == Separator.COMMA).compareTo(other.separator == Separator.COMMA)
    }

    /** Counts the fields of one record by the scanner's quote rules, and the separators between digits. */
    private fun countFields(sample: ByteArray, from: Int, to: Int): Int {
        val delimiter = separator.byte
        var state = FIELD_START
        var fields = 1
        for (index in from until to) {
            val byte = sample[index]
            state = when (state) {
                FIELD_START -> when (byte) {
                    Format.QUOTE -> QUOTED
                    delimiter -> FIELD_START
                    else -> UNQUOTED
                }
                UNQUOTED -> if (byte == delimiter) FIELD_START else UNQUOTED
                QUOTED -> if (byte == Format.QUOTE) QUOTE_CLOSED else QUOTED
                else -> when (byte) {
                    Format.QUOTE -> QUOTED
                    delimiter -> FIELD_START
                    else -> UNQUOTED
                }
            }
            if (state == FIELD_START) {
                fields++
                delimiters++
                if (index - 1 >= from && isDigit(sample[index - 1]) && index + 1 < to && isDigit(sample[index + 1])) betweenDigits++
            }
        }
        return fields
    }

    companion object {
        private const val FIELD_START = 0
        private const val UNQUOTED = 1
        private const val QUOTED = 2
        private const val QUOTE_CLOSED = 3

        private fun isDigit(byte: Byte) = byte in '0'.code.toByte()..'9'.code.toByte()

        fun of(sample: ByteArray, wholeFile: Boolean, separator: Separator): Profile {
            val profile = Profile(separator)
            val counts = IntArray(SAMPLE_RECORDS)
            var first = true
            var stopped = false
            fun accept(start: Long, end: Long): Boolean {
                val from = start.toInt()
                val to = end.toInt()
                if (first) {
                    first = false
                    profile.sepLine = sepLine(sample, from, to)
                    if (profile.sepLine != null) {
                        stopped = true
                        return false
                    }
                }
                if (from == to) return true
                val fields = profile.countFields(sample, from, to)
                counts[profile.records] = fields
                profile.records++
                if (fields >= 2) profile.split++
                if (profile.records == SAMPLE_RECORDS) {
                    stopped = true
                    return false
                }
                return true
            }
            // A byte order mark at byte 0 is not data, as for the table.
            val start = if (sample.size >= UTF8_BOM.size && UTF8_BOM.indices.all { sample[it] == UTF8_BOM[it] }) UTF8_BOM.size else 0
            val scanner = RecordScanner(Format.CSV.withSeparator(separator), start.toLong())
            scanner.feed(sample, start, sample.size - start, ::accept)
            if (wholeFile && !stopped) scanner.finish(::accept)
            counts.sort(0, profile.records)
            var at = 0
            while (at < profile.records) {
                var run = at + 1
                while (run < profile.records && counts[run] == counts[at]) run++
                if (run - at >= profile.matches) {
                    profile.matches = run - at
                    profile.fields = counts[at]
                }
                at = run
            }
            return profile
        }

        /** The separator a record names when it is exactly `sep=` (any case) and one of the four separators. */
        private fun sepLine(sample: ByteArray, from: Int, to: Int): Separator? {
            if (to - from != 5) return null
            fun lower(byte: Byte) = if (byte in 'A'.code.toByte()..'Z'.code.toByte()) (byte + 32).toByte() else byte
            if (lower(sample[from]) != 's'.code.toByte() || lower(sample[from + 1]) != 'e'.code.toByte() ||
                lower(sample[from + 2]) != 'p'.code.toByte() || sample[from + 3] != '='.code.toByte()
            ) {
                return null
            }
            return Separator.fromByte(sample[from + 4])
        }
    }
}
