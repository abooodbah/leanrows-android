package io.github.abooodbah.leanrows

/**
 * How records and fields are found, as on the desktop: the kind of file
 * (DocumentFormat) and, for CSV and TSV, the separator its fields are split
 * on. JSON Lines and text have no separator: one record per line, shown as
 * one cell.
 */
data class Format(val kind: Kind, val separator: Separator?) {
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
    fun withSeparator(separator: Separator): Format = if (kind.separator == null) this else Format(kind, separator)

    companion object {
        const val QUOTE: Byte = '"'.code.toByte()

        val CSV = Format(Kind.CSV, Separator.COMMA)
        val TSV = Format(Kind.TSV, Separator.TAB)
        val JSONL = Format(Kind.JSONL, null)
        val LOG = Format(Kind.LOG, null)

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
