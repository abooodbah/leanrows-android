package io.github.abooodbah.leanrows

import java.io.IOException

/**
 * How records and fields are found, as on the desktop: the kind of file
 * (DocumentFormat) and, for CSV and TSV, the separator its fields are split
 * on. JSON Lines and text have no separator: one record per line, shown as
 * one cell.
 */
data class Format(val kind: Kind, val separator: Separator?, val encoding: TextEncoding = TextEncoding.UTF8) {
    enum class Kind(
        /** The kind's own separator: comma for CSV, tab for TSV, none for lines. */
        val separator: Separator?,
    ) {
        CSV(Separator.COMMA),
        TSV(Separator.TAB),
        /** JSON Lines and NDJSON. */
        JSONL(null),
        /** Logs and plain text. */
        LOG(null),
    }

    init {
        require((separator == null) == (kind.separator == null)) { "$kind cannot have the separator $separator" }
    }

    /** The separator's byte, or null for one record per line. */
    val delimiter: Byte? = separator?.byte

    /** This kind of file read with [separator] instead. */
    fun withSeparator(separator: Separator): Format = if (kind.separator == null) this else copy(separator = separator)

    /** This file read in [encoding] instead. */
    fun withEncoding(encoding: TextEncoding): Format = copy(encoding = encoding)

    companion object {
        const val QUOTE: Byte = '"'.code.toByte()

        val CSV = Format(Kind.CSV, Separator.COMMA)
        val TSV = Format(Kind.TSV, Separator.TAB)
        val JSONL = Format(Kind.JSONL, null)
        val LOG = Format(Kind.LOG, null)

        /**
         * The format a text file is read with: [infer] from its name, content
         * type and [head], its first bytes, then the encoding the desktop
         * would choose from [sample], its first 64 KiB, and for CSV the
         * separator from the same sample. TSV keeps the tab, as on the desktop.
         */
        fun decide(name: String?, mimeType: String?, head: ByteArray, sample: () -> Sample): Reading {
            val first = sample()
            val format = infer(name, mimeType, head).withEncoding(TextEncoding.detect(first.bytes, first.wholeFile))
            return when (format.kind) {
                Kind.CSV -> {
                    val guess = detectSeparator(first.bytes, first.wholeFile)
                    val origin = when (guess.evidence) {
                        SeparatorEvidence.SEP_LINE -> SeparatorOrigin.SEP_LINE
                        SeparatorEvidence.SAMPLE -> SeparatorOrigin.SAMPLE
                        SeparatorEvidence.DEFAULT -> SeparatorOrigin.KIND
                    }
                    Reading(format.withSeparator(guess.separator), origin)
                }
                Kind.TSV -> Reading(format, SeparatorOrigin.KIND)
                Kind.JSONL, Kind.LOG -> Reading(format, null)
            }
        }

        /**
         * The desktop app chooses by extension. A shared file on Android may
         * arrive without one, so the content type is tried next, and last the
         * first lines are counted for tabs and commas.
         */
        fun infer(name: String?, mimeType: String?, sample: ByteArray): Format {
            when (name?.substringAfterLast('.', "")?.lowercase()) {
                "csv" -> return CSV
                "tsv", "tab" -> return TSV
                "jsonl", "ndjson" -> return JSONL
                "log", "txt" -> return LOG
            }
            when (mimeType?.lowercase()?.substringBefore(';')?.trim()) {
                "text/csv", "text/comma-separated-values", "text/x-csv", "application/csv" -> return CSV
                "text/tab-separated-values", "text/tsv" -> return TSV
                "application/x-ndjson", "application/jsonl", "application/x-jsonlines" -> return JSONL
            }
            return sniff(sample)
        }

        /** Tabs win over commas when both appear on most lines; otherwise text. */
        internal fun sniff(sample: ByteArray): Format {
            var lines = 0
            var tabLines = 0
            var commaLines = 0
            var tabs = 0
            var commas = 0
            for (byte in sample) {
                when (byte) {
                    '\n'.code.toByte() -> {
                        lines++
                        if (tabs > 0) tabLines++
                        if (commas > 0) commaLines++
                        tabs = 0
                        commas = 0
                    }
                    '\t'.code.toByte() -> tabs++
                    ','.code.toByte() -> commas++
                }
            }
            if (lines == 0) {
                lines = 1
                if (tabs > 0) tabLines++
                if (commas > 0) commaLines++
            }
            return when {
                tabLines * 2 > lines -> TSV
                commaLines * 2 > lines -> CSV
                else -> LOG
            }
        }
    }
}

/** How a file's separator was decided, as on the desktop (SeparatorOrigin). */
enum class SeparatorOrigin {
    /** The kind's own: tab for TSV, or comma when nothing in a CSV sample decided. */
    KIND,

    /** The sample's records split most consistently with it. */
    SAMPLE,

    /** The first line of the file is `sep=` and the separator. */
    SEP_LINE,

    /** Chosen in More > Separator. */
    CHOSEN,
}

/** The format a text file is read with, and how its separator was decided (null for lines). */
data class Reading(val format: Format, val origin: SeparatorOrigin?)

/** The first bytes of a file that encoding and separator detection read, and whether they are all of it. */
class Sample(val bytes: ByteArray, val wholeFile: Boolean) {
    companion object {
        /** Reads at most [SEPARATOR_SAMPLE_BYTES] from the start of [source]. */
        fun of(source: ByteSource): Sample {
            val length = minOf(source.size, SEPARATOR_SAMPLE_BYTES.toLong()).toInt()
            val bytes = ByteArray(length)
            var filled = 0
            while (filled < length) {
                val read = source.read(filled.toLong(), bytes, filled, length - filled)
                if (read <= 0) throw IOException("the file ended early")
                filled += read
            }
            return Sample(bytes, length.toLong() == source.size)
        }
    }
}
