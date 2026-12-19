package com.ninja.scan.util

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** What could be read off a receipt or invoice; every field may be missing. */
data class ParsedReceipt(
    val merchant: String? = null,
    /** Start of the receipt's day in UTC, epoch millis. */
    val dateMillis: Long? = null,
    val totalCents: Long? = null,
    val taxCents: Long? = null,
    /** ISO 4217 code such as "MYR", or null when the currency isn't evident. */
    val currency: String? = null,
)

/**
 * Best-effort reader for receipt and invoice text (English, Malay, Chinese
 * keywords). Pure JVM so it can be unit-tested. It is a heuristic: it prefers
 * returning nothing over returning a wrong number, because the totals end up
 * in a spreadsheet; the user can always correct a field by hand.
 */
object ReceiptParser {

    private val months = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "mei" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "ogos" to 8, "sep" to 9, "oct" to 10, "okt" to 10,
        "nov" to 11, "dec" to 12, "dis" to 12,
    )

    // A money amount has exactly two decimals: that skips phone numbers,
    // quantities, percentages and dd.mm.yyyy dates.
    private val amount = Regex("(?<![\\d.,])(\\d{1,3}(?:,\\d{3})+|\\d+)\\.(\\d{2})(?!\\d|\\.\\d)")

    /** Strongest first. A line matches the first tier whose pattern fits. */
    private val totalTiers: List<Regex> = listOf(
        Regex("grand\\s*total|amount\\s*due|total\\s*due|amount\\s*payable|total\\s*payable|balance\\s*due|jumlah\\s*besar|jumlah\\s*perlu\\s*dibayar|应付|实付|总计|合计"),
        Regex("net\\s*total|total\\s*amount|total\\s*\\(?rm|total\\s*sales|jumlah\\s*bersih|总额"),
        Regex("\\btotal\\b|\\bjumlah\\b|\\bamount\\b"),
    )
    private val notATotal = Regex(
        "sub\\s*-?\\s*total|total\\s*(tax|gst|sst|vat|disc|discount|qty|quantity|item|saving|point)|" +
            "jumlah\\s*(cukai|kuantiti|diskaun)|tax\\s*total|change|baki|tender|cash|tunai|rounding|pembundaran"
    )
    private val taxLine = Regex("\\b(sst|gst|vat|tax|cukai|service\\s*tax)\\b|税")
    private val taxHeading = Regex("tax\\s*invoice|invois\\s*cukai|tax\\s*id|tax\\s*reg|sst\\s*(id|reg|no)|gst\\s*(id|reg|no)", RegexOption.IGNORE_CASE)

    private val notMerchant = Regex(
        "^(tax\\s*invoice|invoice|receipt|resit|official\\s*receipt|cash\\s*bill|bill|order|thank\\s*you|" +
            "welcome|customer\\s*copy|duplicate|copy|e-?invoice)\\b",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): ParsedReceipt {
        if (text.isBlank()) return ParsedReceipt()
        val lines = text.lines().map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        val currency = detectCurrency(text)
        val total = findTotal(lines)
        return ParsedReceipt(
            merchant = findMerchant(lines),
            dateMillis = findDate(lines),
            totalCents = total,
            taxCents = findTax(lines, total),
            currency = currency,
        )
    }

    // --- amounts --------------------------------------------------------

    /** All money amounts on [line], in smallest units, in reading order. */
    internal fun amountsIn(line: String): List<Long> =
        amount.findAll(line).mapNotNull { match ->
            val whole = match.groupValues[1].replace(",", "")
            val cents = match.groupValues[2]
            (whole + cents).toLongOrNull()
        }.toList()

    private fun findTotal(lines: List<String>): Long? {
        for (tier in totalTiers) {
            val candidates = mutableListOf<Long>()
            for ((index, line) in lines.withIndex()) {
                val lower = line.lowercase(Locale.ROOT)
                if (!tier.containsMatchIn(lower) || notATotal.containsMatchIn(lower)) continue
                // The figure is usually on the same line; some layouts put it on the next one.
                val found = amountsIn(line).ifEmpty {
                    lines.getOrNull(index + 1)?.let { next ->
                        if (tier.containsMatchIn(next.lowercase(Locale.ROOT))) emptyList() else amountsIn(next)
                    }.orEmpty()
                }
                candidates.addAll(found)
            }
            if (candidates.isNotEmpty()) return candidates.max()
        }
        return null
    }

    private fun findTax(lines: List<String>, total: Long?): Long? {
        val candidates = lines.filter { line ->
            val lower = line.lowercase(Locale.ROOT)
            taxLine.containsMatchIn(lower) && !taxHeading.containsMatchIn(lower)
        }.flatMap(::amountsIn).filter { total == null || it < total }
        return candidates.maxOrNull()
    }

    // --- currency -------------------------------------------------------

    private fun detectCurrency(text: String): String? = when {
        Regex("\\bRM\\s?\\d|\\bMYR\\b|\\bRM\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "MYR"
        Regex("\\bS\\$|\\bSGD\\b").containsMatchIn(text) -> "SGD"
        Regex("\\bUS\\$|\\bUSD\\b").containsMatchIn(text) -> "USD"
        Regex("\\bRMB\\b|\\bCNY\\b|¥|￥").containsMatchIn(text) -> "CNY"
        Regex("\\bTHB\\b|฿").containsMatchIn(text) -> "THB"
        Regex("\\bIDR\\b|\\bRp\\b").containsMatchIn(text) -> "IDR"
        Regex("\\bEUR\\b|€").containsMatchIn(text) -> "EUR"
        Regex("\\bGBP\\b|£").containsMatchIn(text) -> "GBP"
        else -> null
    }

    // --- merchant -------------------------------------------------------

    private fun findMerchant(lines: List<String>): String? =
        lines.take(8).firstOrNull { line ->
            val letters = line.count { it.isLetter() }
            line.length in 3..40 &&
                letters >= 3 && letters * 2 >= line.length &&
                !notMerchant.containsMatchIn(line) &&
                !line.contains('@') && !line.contains("www.", ignoreCase = true) &&
                findDateIn(line) == null
        }?.trim('-', '*', '=', '#', '_', '.', ' ')

    // --- dates ----------------------------------------------------------

    private fun findDate(lines: List<String>): Long? =
        lines.firstNotNullOfOrNull(::findDateIn)

    private val isoDate = Regex("\\b(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b")
    private val dayFirst = Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b")
    private val dayMonthName = Regex("\\b(\\d{1,2})[ -]([A-Za-z]{3,9})\\.?[ ,-]*(\\d{4}|\\d{2})\\b")
    private val monthNameDay = Regex("\\b([A-Za-z]{3,9})\\.? (\\d{1,2}),? (\\d{4})\\b")

    internal fun findDateIn(line: String): Long? {
        isoDate.find(line)?.let { m ->
            return date(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        dayFirst.find(line)?.let { m ->
            var a = m.groupValues[1].toInt()
            var b = m.groupValues[2].toInt()
            // Day-first is the local convention; swap only when it can't be a month.
            if (b > 12 && a <= 12) { val t = a; a = b; b = t }
            return date(year(m.groupValues[3]), b, a)
        }
        dayMonthName.find(line)?.let { m ->
            val month = months[m.groupValues[2].lowercase(Locale.ROOT).take(3)] ?: return@let
            return date(year(m.groupValues[3]), month, m.groupValues[1].toInt())
        }
        monthNameDay.find(line)?.let { m ->
            val month = months[m.groupValues[1].lowercase(Locale.ROOT).take(3)] ?: return@let
            return date(m.groupValues[3].toInt(), month, m.groupValues[2].toInt())
        }
        return null
    }

    private fun year(text: String): Int = text.toInt().let { if (text.length == 2) 2000 + it else it }

    private fun date(year: Int, month: Int, day: Int): Long? = try {
        if (year !in 2000..2100) null
        else LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    } catch (_: DateTimeException) {
        null
    }

    // --- shared with the details dialog and the spreadsheet export ------

    /** "45", "45.5", "1,234.50", "RM 12.30" -> smallest units; null when it isn't an amount. */
    fun parseAmountToCents(input: String): Long? {
        val cleaned = input.trim().replace(Regex("[^0-9.,]"), "")
        if (cleaned.isEmpty()) return null
        val normalized = if (cleaned.contains('.')) cleaned.replace(",", "") else cleaned.replace(',', '.')
        val value = normalized.toBigDecimalOrNull() ?: return null
        if (value.signum() < 0) return null
        return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    /** Plain decimal text such as "1234.50" (no grouping, always two decimals). */
    fun formatCents(cents: Long): String =
        BigDecimal.valueOf(cents, 2).toPlainString()

    /** ISO yyyy-MM-dd for a stored UTC day, or "" when there is none. */
    fun formatDate(millis: Long?): String =
        millis?.let {
            java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
        }.orEmpty()

    /** Parses yyyy-MM-dd typed by the user; null when it isn't a real date. */
    fun parseIsoDate(input: String): Long? =
        Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").matchEntire(input.trim())?.let { m ->
            date(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
}
