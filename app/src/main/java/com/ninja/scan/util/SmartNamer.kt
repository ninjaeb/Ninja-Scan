package com.ninja.scan.util

/**
 * Suggests a human title for a freshly scanned document from its OCR text,
 * e.g. "Invoice – Shopee Malaysia – 18 Dec 2026", instead of the generic
 * "Scan 2026-12-18 10.36.24".
 *
 * Pure JVM so it can be unit-tested. It is a heuristic: the first readable
 * line near the top of a page is usually the letterhead or heading, and a
 * keyword near the top usually gives away the document type.
 */
object SmartNamer {

    private const val MAX_HEADLINE_CHARS = 40
    private const val MIN_LINE_CHARS = 3
    private const val MAX_LINE_CHARS = 60
    private const val TYPE_SEARCH_CHARS = 500
    private const val SEPARATOR = " – "

    /** Keyword (lower case) -> label. Checked in order, first hit wins. */
    private val documentTypes: List<Pair<Regex, String>> = listOf(
        Regex("\\b(tax invoice|invoice|invois)\\b|发票") to "Invoice",
        Regex("\\b(receipt|resit)\\b|收据|收条") to "Receipt",
        Regex("\\b(quotation|quote|sebut harga)\\b|报价") to "Quotation",
        Regex("\\b(purchase order)\\b|采购订单") to "Purchase order",
        Regex("\\b(statement|penyata)\\b|对账单") to "Statement",
        Regex("\\b(contract|agreement|perjanjian|kontrak)\\b|合同|协议") to "Contract",
        Regex("\\b(resume|curriculum vitae)\\b|简历") to "Resume",
        Regex("\\b(certificate|sijil)\\b|证书") to "Certificate",
        Regex("\\b(prescription|preskripsi)\\b|处方") to "Prescription",
        Regex("\\b(report|laporan)\\b|报告") to "Report",
        Regex("\\b(application form|borang permohonan)\\b|申请表") to "Application",
        Regex("\\b(letter|surat)\\b|\\bdear\\b|信函") to "Letter",
    )

    private val emailLike = Regex("\\S+@\\S+\\.\\S+")
    private val urlLike = Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)

    /**
     * Returns a suggested title, or null when [ocrText] has nothing usable.
     * [dateLabel] (already formatted by the caller, e.g. "18 Dec 2026") is
     * appended so same-type documents stay distinguishable and sort sensibly.
     */
    fun suggest(ocrText: String, dateLabel: String? = null): String? {
        if (ocrText.isBlank()) return null
        val lines = ocrText.lines().map(::tidy).filter { it.isNotEmpty() }

        val headline = lines.firstOrNull(::isUsableHeadline)?.let(::shorten)
        val type = detectType(ocrText)

        val parts = buildList {
            if (type != null && (headline == null || !headline.contains(type, ignoreCase = true))) {
                add(type)
            }
            if (headline != null) add(headline)
        }
        if (parts.isEmpty()) return null
        val withDate = if (dateLabel.isNullOrBlank()) parts else parts + dateLabel
        return withDate.joinToString(SEPARATOR)
    }

    /** Collapses whitespace and trims stray punctuation from the ends. */
    private fun tidy(line: String): String =
        line.replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', '–', '—', '_', '*', '|', ':', '.', ',', '#', '=', '~')
            .trim()

    private fun isUsableHeadline(line: String): Boolean {
        if (line.length < MIN_LINE_CHARS || line.length > MAX_LINE_CHARS) return false
        if (emailLike.containsMatchIn(line) || urlLike.containsMatchIn(line)) return false
        val letters = line.count { it.isLetter() }
        // Mostly letters: skips phone numbers, amounts, dates and OCR noise.
        return letters >= 3 && letters * 2 >= line.length
    }

    private fun shorten(line: String): String {
        if (line.length <= MAX_HEADLINE_CHARS) return line
        val cut = line.take(MAX_HEADLINE_CHARS)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > MAX_HEADLINE_CHARS / 2) cut.take(lastSpace) else cut).trimEnd()
    }

    /** The kind of document the text opens with ("Invoice", "Contract", ...), or null when unclear. */
    fun detectType(ocrText: String): String? {
        val head = ocrText.take(TYPE_SEARCH_CHARS).lowercase()
        return documentTypes.firstOrNull { (pattern, _) -> pattern.containsMatchIn(head) }?.second
    }
}
