package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DataSourceType(val arabicLabel: String, val subtitle: String) {
    AUTO_LIVE("السوق المصري المباشر (تلقائي)", "جلب لحظي لأسعار الصاغة في مصر مع موازنة البورصة العالمية"),
    GOLD_API_IO("تغذية مخصصة (مفتاح Secrets)", "يتطلب تفعيل مفتاح API في إعدادات الأسرار"),
    GOLDPRICE_FEED("البورصة العالمية وسعر الصرف", "حساب مباشر من سعر الأوقية العالمي وسعر الدولار البنكي");

    companion object {
        fun fromRaw(raw: String?): DataSourceType =
            entries.firstOrNull { it.name == raw } ?: AUTO_LIVE
    }
}

enum class KaratCode(
    val code: String,
    val arabicTitle: String,
    val shortLabel: String,
    val purityRatio: Double
) {
    K21("21K", "عيار 21", "21", 21.0 / 24.0),
    K24("24K", "عيار 24", "24", 1.0),
    K18("18K", "عيار 18", "18", 18.0 / 24.0),
    K14("14K", "عيار 14", "14", 14.0 / 24.0),
    POUND("POUND", "الجنيه الذهب عيار 21", "جنيه", 21.0 / 24.0),
    OUNCE("OUNCE", "أوقية الذهب", "أوقية", 1.0);

    companion object {
        val defaultVisibleCodes: List<String> = entries.map { it.code }
        val calculatorKarats: List<KaratCode> = listOf(K21, K24, K18, K14, POUND)

        fun fromCode(code: String?): KaratCode =
            entries.firstOrNull { it.code == code } ?: K21
    }
}

enum class ChartTimeframe(val label: String, val yahooRange: String, val yahooInterval: String, val windowMillis: Long) {
    HOUR_1("ساعة", "1d", "5m", 60L * 60L * 1000L),
    HOURS_24("24 ساعة", "1d", "15m", 24L * 60L * 60L * 1000L),
    WEEK_1("أسبوع", "5d", "1h", 7L * 24L * 60L * 60L * 1000L),
    MONTH_1("شهر", "1mo", "1d", 30L * 24L * 60L * 60L * 1000L)
}

enum class AlertType(val arabicLabel: String) {
    TARGET_PRICE("سعر مستهدف"),
    PERCENT_CHANGE("نسبة تغير %");

    companion object {
        fun fromRaw(raw: String?): AlertType =
            entries.firstOrNull { it.name == raw } ?: TARGET_PRICE
    }
}

enum class AlertDirection(val arabicLabel: String) {
    ABOVE("ارتفاع أعلى من"),
    BELOW("انخفاض أقل من"),
    BOTH("ارتفاع أو انخفاض");

    companion object {
        fun fromRaw(raw: String?): AlertDirection =
            entries.firstOrNull { it.name == raw } ?: ABOVE
    }
}

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val refreshIntervalSeconds: Long = 30L,
    val dataSource: String = DataSourceType.AUTO_LIVE.name,
    val localMarginPercent: Double = 0.0,
    val localMarginEgpPerGram: Double = 0.0,
    val workmanshipPerGramEgp: Double = 0.0,
    val buySpreadEgp: Double = 0.0,
    val sellSpreadEgp: Double = 0.0,
    val visibleKarats: List<String> = KaratCode.defaultVisibleCodes,
    val managementName: String = DEFAULT_MANAGEMENT_NAME,
    val autoBackupIntervalHours: Long = 6L,
    val pricesUnavailable: Boolean = false,
    val pricesUnavailableMessage: String = DEFAULT_UNAVAILABLE_MESSAGE,
    val stylePreset: String = DEFAULT_STYLE_PRESET,
    val latestAppVersion: String = "1.0",
    val appUpdateUrl: String = "",
    val appUpdateNotes: String = "",
    val forceAppUpdate: Boolean = false,
    val remoteRefreshNonce: Long = 0L,
    val coAdminEpoch: Long = 1L,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun dataSourceEnum(): DataSourceType = DataSourceType.fromRaw(dataSource)

    fun hasLocalAdjustment(): Boolean =
        localMarginPercent != 0.0 || localMarginEgpPerGram != 0.0

    fun hasSpreadOrWorkmanship(): Boolean =
        workmanshipPerGramEgp != 0.0 || buySpreadEgp != 0.0 || sellSpreadEgp != 0.0

    companion object {
        const val DEFAULT_MANAGEMENT_NAME = "إدارة / خالد محمد شقوير"
        const val DEFAULT_UNAVAILABLE_MESSAGE = "لا يوجد أسعار الآن، نرجو المتابعة بعد قليل"
        const val DEFAULT_STYLE_PRESET = "EMERALD_GOLD"
        const val SETTINGS_DOC_ID = "settings"
    }
}

@Keep
@IgnoreExtraProperties
data class AppStatsDoc(
    @DocumentId val id: String = "",
    val totalUsers: Long = 1L,
    val activeUsers: Long = 1L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val GLOBAL_DOC_ID = "global"
    }
}

@Keep
@IgnoreExtraProperties
data class AdminPasscodeDoc(
    @DocumentId val id: String = "",
    val label: String = "",
    val active: Boolean = true,
    val epoch: Long = 1L,
    val addedByLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class SavedCoAdminEntry(
    val passHash: String,
    val label: String,
    val epoch: Long
)

@Keep
@IgnoreExtraProperties
data class LatestPriceDoc(
    @DocumentId val id: String = "",
    val ounceUsd: Double = 0.0,
    val usdToEgp: Double = 0.0,
    val ounceEgp: Double = 0.0,
    val gram24kGlobal: Double = 0.0,
    val gram24k: Double = 0.0,
    val gram21k: Double = 0.0,
    val gram18k: Double = 0.0,
    val gram14k: Double = 0.0,
    val pound21k: Double = 0.0,
    val changeAmount24k: Double = 0.0,
    val changePercent24k: Double = 0.0,
    val ounceChangeUsd: Double = 0.0,
    val ounceChangePercent: Double = 0.0,
    val sourceName: String = "",
    val sourceFetchTimeIso: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GoldMarketSnapshot(
    val ounceUsd: Double,
    val usdToEgp: Double,
    val ounceEgp: Double,
    val gram24kGlobal: Double,
    val gram24k: Double,
    val gram21k: Double,
    val gram18k: Double,
    val gram14k: Double,
    val pound21k: Double,
    val changeAmount24k: Double,
    val changePercent24k: Double,
    val ounceChangeUsd: Double,
    val ounceChangePercent: Double,
    val sourceName: String,
    val sourceFetchTimeIso: String,
    val fetchedAtMillis: Long,
    val isStale: Boolean = false,
    val localMarginApplied: Boolean = false,
    val buyGram24k: Double = 0.0,
    val buyGram21k: Double = 0.0,
    val buyGram18k: Double = 0.0,
    val buyGram14k: Double = 0.0,
    val buyPound21k: Double = 0.0
) {
    fun priceForKarat(karat: KaratCode): Double = when (karat) {
        KaratCode.K24 -> gram24k
        KaratCode.K21 -> gram21k
        KaratCode.K18 -> gram18k
        KaratCode.K14 -> gram14k
        KaratCode.POUND -> pound21k
        KaratCode.OUNCE -> ounceUsd
    }
}

@Keep
@IgnoreExtraProperties
data class PriceHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ounceUsd: Double = 0.0,
    val usdToEgp: Double = 0.0,
    val gram24k: Double = 0.0,
    val gram21k: Double = 0.0,
    val gram18k: Double = 0.0,
    val gram14k: Double = 0.0,
    val pound21k: Double = 0.0,
    val sourceName: String = "",
    val recordedAtMillis: Long = 0L,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun valueForKarat(karat: KaratCode): Double = when (karat) {
        KaratCode.K24 -> gram24k
        KaratCode.K21 -> gram21k
        KaratCode.K18 -> gram18k
        KaratCode.K14 -> gram14k
        KaratCode.POUND -> pound21k
        KaratCode.OUNCE -> ounceUsd
    }
}

@Keep
@IgnoreExtraProperties
data class PriceBackupDoc(
    @DocumentId val id: String = "",
    val label: String = "",
    val backupType: String = "AUTO",
    val ounceUsd: Double = 0.0,
    val usdToEgp: Double = 0.0,
    val gram24k: Double = 0.0,
    val gram21k: Double = 0.0,
    val gram18k: Double = 0.0,
    val gram14k: Double = 0.0,
    val pound21k: Double = 0.0,
    val refreshIntervalSeconds: Long = 30L,
    val dataSource: String = DataSourceType.AUTO_LIVE.name,
    val localMarginPercent: Double = 0.0,
    val localMarginEgpPerGram: Double = 0.0,
    val workmanshipPerGramEgp: Double = 0.0,
    val buySpreadEgp: Double = 0.0,
    val sellSpreadEgp: Double = 0.0,
    val managementName: String = AppConfig.DEFAULT_MANAGEMENT_NAME,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PriceAlert(
    @DocumentId val id: String = "",
    val userId: String = "",
    val karatCode: String = KaratCode.K21.code,
    val alertType: String = AlertType.TARGET_PRICE.name,
    val direction: String = AlertDirection.ABOVE.name,
    val thresholdValue: Double = 0.0,
    val baselinePrice: Double = 0.0,
    val enabled: Boolean = true,
    val triggered: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminUser(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val addedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ChartPoint(
    val timestampMillis: Long,
    val value: Double
)

data class ApiConnectionStatus(
    val providerName: String = "",
    val isConnected: Boolean = false,
    val latencyMs: Long = 0L,
    val lastError: String? = null,
    val lastSuccessTimeIso: String? = null,
    val goldApiKeyConfigured: Boolean = false
)
