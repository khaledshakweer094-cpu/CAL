package com.example.data.calc

import com.example.data.model.AlertDirection
import com.example.data.model.AlertType
import com.example.data.model.AppConfig
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.data.model.PriceAlert
import kotlin.math.abs

data class GoldCalculationBreakdown(
    val karat: KaratCode,
    val weightGrams: Double,
    val unitPricePerGramEgp: Double,
    val rawGoldValueEgp: Double,
    val totalWorkmanshipEgp: Double,
    val spreadAdjustmentEgp: Double,
    val finalTotalEgp: Double
)

data class TriggeredAlertEvent(
    val alert: PriceAlert,
    val currentPrice: Double,
    val message: String
)

object GoldPriceCalculator {
    const val GRAMS_PER_TROY_OUNCE = 31.1034768
    const val POUND_WEIGHT_GRAMS = 8.0

    fun calculateFromSpot(
        ounceUsd: Double,
        usdToEgp: Double,
        ounceChangeUsd: Double,
        ounceChangePercent: Double,
        config: AppConfig,
        previous24kEgp: Double?,
        sourceName: String,
        sourceFetchTimeIso: String,
        fetchedAtMillis: Long
    ): GoldMarketSnapshot {
        require(ounceUsd > 0.0) { "سعر الأوقية يجب أن يكون أكبر من صفر" }
        require(usdToEgp > 0.0) { "سعر الدولار يجب أن يكون أكبر من صفر" }

        val ounceEgp = ounceUsd * usdToEgp
        val gram24kGlobal = ounceEgp / GRAMS_PER_TROY_OUNCE

        // Local market adjustment (0 by default unless explicitly set in Admin Panel)
        val gram24kLocal = (gram24kGlobal * (1.0 + config.localMarginPercent / 100.0)) +
            config.localMarginEgpPerGram

        val gram21k = gram24kLocal * 21.0 / 24.0
        val gram18k = gram24kLocal * 18.0 / 24.0
        val gram14k = gram24kLocal * 14.0 / 24.0
        val pound21k = gram21k * POUND_WEIGHT_GRAMS

        val changeAmount24k = when {
            previous24kEgp != null && previous24kEgp > 0.0 -> gram24kLocal - previous24kEgp
            ounceChangePercent != 0.0 -> gram24kLocal * (ounceChangePercent / 100.0)
            else -> 0.0
        }
        val changePercent24k = when {
            previous24kEgp != null && previous24kEgp > 0.0 ->
                ((gram24kLocal - previous24kEgp) / previous24kEgp) * 100.0
            else -> ounceChangePercent
        }

        return GoldMarketSnapshot(
            ounceUsd = ounceUsd,
            usdToEgp = usdToEgp,
            ounceEgp = ounceEgp,
            gram24kGlobal = gram24kGlobal,
            gram24k = gram24kLocal,
            gram21k = gram21k,
            gram18k = gram18k,
            gram14k = gram14k,
            pound21k = pound21k,
            changeAmount24k = changeAmount24k,
            changePercent24k = changePercent24k,
            ounceChangeUsd = ounceChangeUsd,
            ounceChangePercent = ounceChangePercent,
            sourceName = sourceName,
            sourceFetchTimeIso = sourceFetchTimeIso,
            fetchedAtMillis = fetchedAtMillis,
            isStale = false,
            localMarginApplied = config.hasLocalAdjustment()
        )
    }

    fun calculateFromEgyptMarket(
        egyptGram24k: Double,
        ounceUsd: Double,
        usdToEgp: Double,
        ounceChangeUsd: Double,
        ounceChangePercent: Double,
        config: AppConfig,
        previous24kEgp: Double?,
        sourceName: String,
        sourceFetchTimeIso: String,
        fetchedAtMillis: Long,
        egyptGram21k: Double? = null,
        egyptGram18k: Double? = null,
        egyptGram14k: Double? = null,
        egyptPound21k: Double? = null,
        buy24k: Double = 0.0,
        buy21k: Double = 0.0,
        buy18k: Double = 0.0,
        buy14k: Double = 0.0,
        buyPound21k: Double = 0.0,
        localChange24k: Double? = null,
        localChangePercent24k: Double? = null
    ): GoldMarketSnapshot {
        require(egyptGram24k > 0.0) { "سعر جرام عيار 24 يجب أن يكون أكبر من صفر" }
        require(ounceUsd > 0.0) { "سعر الأوقية يجب أن يكون أكبر من صفر" }
        require(usdToEgp > 0.0) { "سعر الدولار يجب أن يكون أكبر من صفر" }

        val gram24kGlobal = (ounceUsd * usdToEgp) / GRAMS_PER_TROY_OUNCE

        // Real Egyptian Sagha base + optional Admin local margin
        val hasAdjustment = config.hasLocalAdjustment()
        val gram24kLocal = (egyptGram24k * (1.0 + config.localMarginPercent / 100.0)) +
            config.localMarginEgpPerGram

        val gram21k = if (!hasAdjustment && egyptGram21k != null && egyptGram21k > 0.0) {
            egyptGram21k
        } else {
            gram24kLocal * 21.0 / 24.0
        }
        val gram18k = if (!hasAdjustment && egyptGram18k != null && egyptGram18k > 0.0) {
            egyptGram18k
        } else {
            gram24kLocal * 18.0 / 24.0
        }
        val gram14k = if (!hasAdjustment && egyptGram14k != null && egyptGram14k > 0.0) {
            egyptGram14k
        } else {
            gram24kLocal * 14.0 / 24.0
        }
        val pound21k = if (!hasAdjustment && egyptPound21k != null && egyptPound21k > 0.0) {
            egyptPound21k
        } else {
            gram21k * POUND_WEIGHT_GRAMS
        }

        // Egyptian market ounce value in EGP matches 24K gram × 31.1035g
        val ounceEgp = gram24kLocal * GRAMS_PER_TROY_OUNCE

        val resolvedChangePct = when {
            previous24kEgp != null && previous24kEgp > 0.0 ->
                ((gram24kLocal - previous24kEgp) / previous24kEgp) * 100.0
            localChangePercent24k != null -> localChangePercent24k
            else -> ounceChangePercent
        }
        val resolvedChangeAmount = when {
            previous24kEgp != null && previous24kEgp > 0.0 -> gram24kLocal - previous24kEgp
            localChange24k != null -> localChange24k
            resolvedChangePct != 0.0 -> gram24kLocal * (resolvedChangePct / 100.0)
            else -> 0.0
        }

        return GoldMarketSnapshot(
            ounceUsd = ounceUsd,
            usdToEgp = usdToEgp,
            ounceEgp = ounceEgp,
            gram24kGlobal = gram24kGlobal,
            gram24k = gram24kLocal,
            gram21k = gram21k,
            gram18k = gram18k,
            gram14k = gram14k,
            pound21k = pound21k,
            changeAmount24k = resolvedChangeAmount,
            changePercent24k = resolvedChangePct,
            ounceChangeUsd = ounceChangeUsd,
            ounceChangePercent = ounceChangePercent,
            sourceName = sourceName,
            sourceFetchTimeIso = sourceFetchTimeIso,
            fetchedAtMillis = fetchedAtMillis,
            isStale = false,
            localMarginApplied = hasAdjustment,
            buyGram24k = buy24k,
            buyGram21k = buy21k,
            buyGram18k = buy18k,
            buyGram14k = buy14k,
            buyPound21k = buyPound21k
        )
    }

    fun applyConfigToSpot(
        ounceUsd: Double,
        usdToEgp: Double,
        config: AppConfig
    ): Double {
        val gram24kGlobal = (ounceUsd * usdToEgp) / GRAMS_PER_TROY_OUNCE
        return (gram24kGlobal * (1.0 + config.localMarginPercent / 100.0)) +
            config.localMarginEgpPerGram
    }

    fun calculateQuote(
        snapshot: GoldMarketSnapshot,
        karat: KaratCode,
        quantityOrGrams: Double,
        manualWorkmanshipPerGram: Double,
        spreadPerGram: Double = 0.0
    ): GoldCalculationBreakdown {
        val safeQty = quantityOrGrams.coerceAtLeast(0.0)
        val safeWorkmanship = manualWorkmanshipPerGram.coerceAtLeast(0.0)

        val effectiveGrams = if (karat == KaratCode.POUND) {
            safeQty * POUND_WEIGHT_GRAMS
        } else {
            safeQty
        }

        val unitGramPrice = when (karat) {
            KaratCode.K24 -> snapshot.gram24k
            KaratCode.K21, KaratCode.POUND -> snapshot.gram21k
            KaratCode.K18 -> snapshot.gram18k
            KaratCode.K14 -> snapshot.gram14k
            KaratCode.OUNCE -> snapshot.gram24k
        }

        val rawGoldValue = unitGramPrice * effectiveGrams
        val totalWorkmanship = safeWorkmanship * effectiveGrams
        val spreadTotal = spreadPerGram * effectiveGrams
        val finalTotal = rawGoldValue + totalWorkmanship + spreadTotal

        return GoldCalculationBreakdown(
            karat = karat,
            weightGrams = effectiveGrams,
            unitPricePerGramEgp = unitGramPrice,
            rawGoldValueEgp = rawGoldValue,
            totalWorkmanshipEgp = totalWorkmanship,
            spreadAdjustmentEgp = spreadTotal,
            finalTotalEgp = finalTotal
        )
    }

    fun evaluateAlerts(
        snapshot: GoldMarketSnapshot,
        alerts: List<PriceAlert>
    ): List<TriggeredAlertEvent> {
        val events = mutableListOf<TriggeredAlertEvent>()
        for (alert in alerts) {
            if (!alert.enabled || alert.triggered) continue
            val karat = KaratCode.fromCode(alert.karatCode)
            val currentPrice = snapshot.priceForKarat(karat)
            if (currentPrice <= 0.0) continue

            val type = AlertType.fromRaw(alert.alertType)
            val direction = AlertDirection.fromRaw(alert.direction)
            val unitLabel = if (karat == KaratCode.OUNCE) "دولار" else "ج.م"

            val matched = when (type) {
                AlertType.TARGET_PRICE -> when (direction) {
                    AlertDirection.ABOVE -> currentPrice >= alert.thresholdValue
                    AlertDirection.BELOW -> currentPrice <= alert.thresholdValue
                    AlertDirection.BOTH -> abs(currentPrice - alert.thresholdValue) <= 0.5
                }
                AlertType.PERCENT_CHANGE -> {
                    val base = if (alert.baselinePrice > 0.0) alert.baselinePrice else currentPrice
                    if (base <= 0.0) false
                    else {
                        val pctChange = ((currentPrice - base) / base) * 100.0
                        when (direction) {
                            AlertDirection.ABOVE -> pctChange >= alert.thresholdValue
                            AlertDirection.BELOW -> pctChange <= -alert.thresholdValue
                            AlertDirection.BOTH -> abs(pctChange) >= alert.thresholdValue
                        }
                    }
                }
            }

            if (matched) {
                val formattedPrice = String.format(java.util.Locale.US, "%,.2f", currentPrice)
                val msg = when (type) {
                    AlertType.TARGET_PRICE ->
                        "وصل ${karat.arabicTitle} إلى $formattedPrice $unitLabel (الهدف: ${String.format(java.util.Locale.US, "%,.2f", alert.thresholdValue)})"
                    AlertType.PERCENT_CHANGE ->
                        "تحرك ${karat.arabicTitle} بنسبة تجاوزت ${String.format(java.util.Locale.US, "%.2f", alert.thresholdValue)}% — السعر الحالي $formattedPrice $unitLabel"
                }
                events.add(TriggeredAlertEvent(alert = alert, currentPrice = currentPrice, message = msg))
            }
        }
        return events
    }
}
