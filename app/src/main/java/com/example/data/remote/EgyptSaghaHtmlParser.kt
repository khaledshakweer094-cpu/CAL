package com.example.data.remote

import kotlin.math.abs

data class ParsedEgyptGoldQuote(
    val gram24k: Double,
    val gram21k: Double,
    val gram18k: Double,
    val gram14k: Double,
    val pound21k: Double,
    val ounceUsd: Double?,
    val buyGram24k: Double = 0.0,
    val buyGram21k: Double = 0.0,
    val buyGram18k: Double = 0.0,
    val buyGram14k: Double = 0.0,
    val buyPound21k: Double = 0.0,
    val usdToEgp: Double? = null,
    val localChange24k: Double? = null,
    val localChangePercent24k: Double? = null
)

private data class SellBuyQuote(
    val sell: Double,
    val buy: Double = 0.0,
    val changeAmount: Double? = null,
    val changePercent: Double? = null
)

object EgyptSaghaHtmlParser {

    private val scriptRegex = Regex("<script[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE)
    private val styleRegex = Regex("<style[^>]*>[\\s\\S]*?</style>", RegexOption.IGNORE_CASE)
    private val svgRegex = Regex("<svg[^>]*>[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE)
    private val commentRegex = Regex("<!--[\\s\\S]*?-->")
    private val cellBreakRegex = Regex("</t[dh]>", RegexOption.IGNORE_CASE)
    private val blockBreakRegex = Regex("</(?:tr|div|p|li|section|article|h[1-6])>|<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<[^>]+>")
    private val numericEntityRegex = Regex("&#(\\d+);")
    private val whitespaceRegex = Regex("[ \\t\\x0B\\f\\r]+")
    private val numberRegex = Regex("\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?")
    private val signedNumberRegex = Regex("[+-]?\\s*\\d+(?:,\\d{3})*(?:\\.\\d+)?")
    private val percentRegex = Regex("([+-]?\\s*\\d+(?:\\.\\d+)?)\\s*%")
    private val bankUsdRegex = Regex("(\\d{2}(?:\\.\\d{1,4})?)\\s*جنيه\\s*في\\s*البنك")

    fun parseEgyptMarketHtml(html: String): ParsedEgyptGoldQuote? {
        if (html.isBlank()) return null

        val plain = htmlToNormalizedLines(html)
        if (plain.isEmpty()) return null

        var k24: SellBuyQuote? = null
        var k21: SellBuyQuote? = null
        var k18: SellBuyQuote? = null
        var k14: SellBuyQuote? = null
        var pound: SellBuyQuote? = null
        var ounceUsd: Double? = null
        var usdToEgp: Double? = null

        for (i in plain.indices) {
            val line = plain[i]

            if (usdToEgp == null) {
                bankUsdRegex.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    ?.takeIf { it in 20.0..150.0 }
                    ?.let { usdToEgp = it }
            }

            when {
                isKaratLine(line, "24") -> {
                    extractSellAndBuy(plain, i, 1500.0..50000.0, setOf(24))?.let { candidate ->
                        if (shouldReplace(k24, candidate)) k24 = candidate
                    }
                }
                isKaratLine(line, "21") && !isPoundLine(line) -> {
                    extractSellAndBuy(plain, i, 1300.0..45000.0, setOf(21))?.let { candidate ->
                        if (shouldReplace(k21, candidate)) k21 = candidate
                    }
                }
                isKaratLine(line, "18") -> {
                    extractSellAndBuy(plain, i, 1100.0..40000.0, setOf(18))?.let { candidate ->
                        if (shouldReplace(k18, candidate)) k18 = candidate
                    }
                }
                isKaratLine(line, "14") -> {
                    extractSellAndBuy(plain, i, 800.0..32000.0, setOf(14))?.let { candidate ->
                        if (shouldReplace(k14, candidate)) k14 = candidate
                    }
                }
                isPoundLine(line) -> {
                    extractSellAndBuy(plain, i, 10000.0..350000.0, setOf(21, 8))?.let { candidate ->
                        if (shouldReplace(pound, candidate)) pound = candidate
                    }
                }
                ounceUsd == null && isOunceLine(line) -> {
                    extractSellAndBuy(plain, i, 1200.0..12000.0, setOf(31))?.sell?.let {
                        ounceUsd = it
                    }
                }
            }
        }

        val q24 = k24
        val q21 = k21
        val q18 = k18
        var q14 = k14

        val v24 = q24?.sell
        val v21 = q21?.sell
        val v18 = q18?.sell

        val resolved24 = when {
            v24 != null -> v24
            v21 != null -> v21 * (24.0 / 21.0)
            v18 != null -> v18 * (24.0 / 18.0)
            else -> return null
        }

        // Cross-validate purity ratios so unrelated numbers or corrupted parses are always rejected
        if (v24 != null && v21 != null) {
            val ratio = v21 / v24
            if (abs(ratio - (21.0 / 24.0)) > 0.03) return null
        } else if (v24 != null && v18 != null) {
            val ratio = v18 / v24
            if (abs(ratio - (18.0 / 24.0)) > 0.03) return null
        } else if (v21 != null && v18 != null) {
            val ratio = v18 / v21
            if (abs(ratio - (18.0 / 21.0)) > 0.03) return null
        } else {
            return null
        }

        if (q14 != null) {
            val ratio14 = q14.sell / resolved24
            if (abs(ratio14 - (14.0 / 24.0)) > 0.04) {
                q14 = null
            }
        }

        val resolved21 = v21 ?: (resolved24 * 21.0 / 24.0)
        val resolved18 = v18 ?: (resolved24 * 18.0 / 24.0)
        val resolved14 = q14?.sell ?: (resolved24 * 14.0 / 24.0)
        val resolvedPound = pound?.sell?.takeIf { abs((it / resolved21) - 8.0) <= 0.35 }
            ?: (resolved21 * 8.0)

        val buy24 = q24?.buy?.takeIf { it in (resolved24 * 0.94)..resolved24 } ?: 0.0
        val buy21 = q21?.buy?.takeIf { it in (resolved21 * 0.94)..resolved21 } ?: 0.0
        val buy18 = q18?.buy?.takeIf { it in (resolved18 * 0.94)..resolved18 } ?: 0.0
        val buy14 = q14?.buy?.takeIf { it in (resolved14 * 0.94)..resolved14 } ?: 0.0
        val buyPound = pound?.buy?.takeIf { it in (resolvedPound * 0.94)..resolvedPound } ?: 0.0

        val localChangePct = q24?.changePercent ?: q21?.changePercent
        val localChange24 = q24?.changeAmount
            ?: q21?.changeAmount?.let { it * (24.0 / 21.0) }
            ?: localChangePct?.let { resolved24 * (it / 100.0) }

        return ParsedEgyptGoldQuote(
            gram24k = resolved24,
            gram21k = resolved21,
            gram18k = resolved18,
            gram14k = resolved14,
            pound21k = resolvedPound,
            ounceUsd = ounceUsd,
            buyGram24k = buy24,
            buyGram21k = buy21,
            buyGram18k = buy18,
            buyGram14k = buy14,
            buyPound21k = buyPound,
            usdToEgp = usdToEgp,
            localChange24k = localChange24,
            localChangePercent24k = localChangePct
        )
    }

    private fun shouldReplace(existing: SellBuyQuote?, candidate: SellBuyQuote): Boolean {
        if (existing == null) return true
        // Prefer richer entries (have both sell+buy or explicit change data) when close in value
        val existingScore = (if (existing.buy > 0.0) 2 else 0) + (if (existing.changePercent != null) 1 else 0)
        val candidateScore = (if (candidate.buy > 0.0) 2 else 0) + (if (candidate.changePercent != null) 1 else 0)
        return candidateScore > existingScore && abs(candidate.sell - existing.sell) / existing.sell <= 0.05
    }

    private fun htmlToNormalizedLines(html: String): List<String> {
        var text = html
            .replace(scriptRegex, "\n")
            .replace(styleRegex, "\n")
            .replace(svgRegex, "\n")
            .replace(commentRegex, "\n")
            .replace(cellBreakRegex, " | ")
            .replace(blockBreakRegex, "\n")
            .replace(tagRegex, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("\u200E", "")
            .replace("\u200F", "")

        text = numericEntityRegex.replace(text) { match ->
            val code = match.groupValues[1].toIntOrNull() ?: return@replace " "
            if (code in 32..65535) code.toChar().toString() else " "
        }

        val normalized = normalizeDigits(text)
        return normalized.lines()
            .map { whitespaceRegex.replace(it, " ").trim() }
            .filter { it.isNotEmpty() }
    }

    private fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫' -> sb.append('.')
                '،', '٬' -> sb.append(',')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun isKaratLine(line: String, karat: String): Boolean {
        val hasKaratWord = line.contains("عيار $karat") ||
            line.contains("عيار$karat") ||
            line.contains("ذهب $karat") ||
            line.contains("${karat}k", ignoreCase = true) ||
            line.contains("${karat} k", ignoreCase = true)
        if (!hasKaratWord) return false
        return !line.contains("سبيكة") &&
            !line.contains("ربع") &&
            !line.contains("نصف") &&
            !line.contains("مصنعية") &&
            !line.contains("سنة") &&
            !line.contains("سنوات") &&
            !line.contains("85 جرام")
    }

    private fun isPoundLine(line: String): Boolean {
        return (line.contains("الجنيه الذهب") || line.contains("جنيه ذهب")) &&
            !line.contains("نصف") &&
            !line.contains("ربع") &&
            !line.contains("خمس") &&
            !line.contains("5 جنيه") &&
            !line.contains("يتكون من")
    }

    private fun isOunceLine(line: String): Boolean {
        return line.contains("الأوقية") ||
            line.contains("الاوقية") ||
            line.contains("أوقية الذهب") ||
            line.contains("الأونصة") ||
            line.contains("الاونصة") ||
            line.contains("أونصة الذهب") ||
            line.contains("اونصة الذهب")
    }

    private fun extractSellAndBuy(
        lines: List<String>,
        startIndex: Int,
        validRange: ClosedFloatingPointRange<Double>,
        forbiddenIntegers: Set<Int>
    ): SellBuyQuote? {
        val windowLines = mutableListOf<String>()
        val maxEnd = minOf(lines.size, startIndex + 16)
        for (idx in startIndex until maxEnd) {
            val l = lines[idx]
            if (idx > startIndex && (l.contains("عيار ") || isKaratHeading(l) || isPoundLine(l) || isOunceLine(l) || l.contains("iSagha.com"))) {
                break
            }
            windowLines.add(l)
        }

        val combined = windowLines.joinToString(" ")
        // Look for explicit "شراء <num>" and "بيع <num>" labels first
        var explicitBuy: Double? = null
        var explicitSell: Double? = null
        for (idx in windowLines.indices) {
            val cur = windowLines[idx]
            val next = windowLines.getOrNull(idx + 1)
            val nearby = listOfNotNull(cur, next).joinToString(" ")
            if (cur == "شراء" || cur.startsWith("شراء ")) {
                extractValidNumbers(nearby, validRange, forbiddenIntegers).firstOrNull()?.let {
                    if (explicitBuy == null) explicitBuy = it
                }
            } else if (cur == "بيع" || cur.startsWith("بيع ")) {
                extractValidNumbers(nearby, validRange, forbiddenIntegers).firstOrNull()?.let {
                    if (explicitSell == null) explicitSell = it
                }
            }
        }

        val candidates = extractValidNumbers(combined, validRange, forbiddenIntegers)
        val sell: Double
        val buy: Double
        if (explicitSell != null) {
            sell = explicitSell
            buy = explicitBuy ?: 0.0
        } else {
            if (candidates.isEmpty()) return null
            if (candidates.size == 1) {
                sell = candidates.first()
                buy = 0.0
            } else {
                val first = candidates[0]
                val second = candidates[1]
                if (abs(first - second) / maxOf(first, second) <= 0.06) {
                    sell = maxOf(first, second)
                    buy = minOf(first, second)
                } else {
                    sell = first
                    buy = 0.0
                }
            }
        }

        // Extract optional change percentage and change amount (e.g., "▼ -11.43 ج.م | ▼ -0.17%")
        var changePct: Double? = null
        var changeAmt: Double? = null
        for (l in windowLines) {
            if (l.contains("%")) {
                val pctMatch = percentRegex.find(l)?.groupValues?.getOrNull(1)
                    ?.replace(" ", "")?.toDoubleOrNull()
                if (pctMatch != null && abs(pctMatch) <= 15.0) {
                    changePct = if (l.contains("▼") && pctMatch > 0) -pctMatch else pctMatch
                }
            } else if ((l.contains("▼") || l.contains("▲") || l.startsWith("-") || l.startsWith("+")) &&
                (l.contains("ج.م") || l.contains("جنيه") || l.trim().matches(Regex("^[+-]?\\d+(?:\\.\\d+)?$")))
            ) {
                val amt = signedNumberRegex.find(l)?.value
                    ?.replace(",", "")?.replace(" ", "")?.toDoubleOrNull()
                if (amt != null && abs(amt) > 0.0 && abs(amt) < sell * 0.1) {
                    changeAmt = if (l.contains("▼") && amt > 0) -amt else amt
                }
            }
        }

        return SellBuyQuote(
            sell = sell,
            buy = buy,
            changeAmount = changeAmt,
            changePercent = changePct
        )
    }

    private fun isKaratHeading(line: String): Boolean {
        return line.startsWith("عيار 24") || line.startsWith("عيار 22") ||
            line.startsWith("عيار 21") || line.startsWith("عيار 18") ||
            line.startsWith("عيار 14") || line.contains("24K", ignoreCase = true) ||
            line.contains("21K", ignoreCase = true) || line.contains("18K", ignoreCase = true)
    }

    private fun extractValidNumbers(
        text: String,
        validRange: ClosedFloatingPointRange<Double>,
        forbiddenIntegers: Set<Int>
    ): List<Double> {
        return numberRegex.findAll(text)
            .mapNotNull { match ->
                val raw = match.value.replace(",", "")
                val value = raw.toDoubleOrNull() ?: return@mapNotNull null
                val intVal = value.toInt()
                if (value == intVal.toDouble() && intVal in forbiddenIntegers) return@mapNotNull null
                if (value == intVal.toDouble() && intVal in 2020..2035) return@mapNotNull null
                if (value in validRange) value else null
            }
            .toList()
    }
}
