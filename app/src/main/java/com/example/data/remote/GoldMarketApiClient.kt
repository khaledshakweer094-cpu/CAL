package com.example.data.remote

import com.example.data.calc.GoldPriceCalculator
import com.example.data.model.AppConfig
import com.example.data.model.ChartPoint
import com.example.data.model.ChartTimeframe
import com.example.data.model.DataSourceType
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class LiveMarketFetchSuccess(
    val snapshot: GoldMarketSnapshot,
    val providerName: String,
    val latencyMs: Long
)

private data class SpotOunceQuote(
    val ounceUsd: Double,
    val changeUsd: Double,
    val changePercent: Double,
    val timestampIso: String
)

class ApiRateLimitException(message: String) : IOException(message)
class ApiAuthException(message: String) : IOException(message)

class GoldMarketApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
        .followRedirects(true)
        .followSslRedirects(true)
        .addNetworkInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps) {
                throw IOException("مسموح فقط بالاتصال المشفر HTTPS")
            }
            chain.proceed(req)
        }
        .build()
) {
    companion object {
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

    suspend fun fetchLiveMarket(
        preferredSource: DataSourceType,
        goldApiKey: String,
        config: AppConfig,
        previous24kEgp: Double?
    ): Result<LiveMarketFetchSuccess> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val hasValidGoldApiKey = goldApiKey.isNotBlank() &&
            !goldApiKey.equals("MY_GOLD_API_KEY", ignoreCase = true)

        val attempts: List<suspend () -> LiveMarketFetchSuccess> = when (preferredSource) {
            DataSourceType.GOLD_API_IO -> listOf {
                if (!hasValidGoldApiKey) {
                    throw ApiAuthException("مفتاح GOLD_API_KEY غير مضاف في Secrets؛ أضفه أو اختر المصدر التلقائي.")
                }
                fetchFromGoldApiIo(goldApiKey, config, previous24kEgp, startMs)
            }
            DataSourceType.GOLDPRICE_FEED -> listOf(
                { fetchFromYahooSpotAndFx(config, previous24kEgp, startMs) },
                { fetchFromGoldPriceOrg(config, previous24kEgp, startMs) },
                { fetchFromGoldApiComAndFx(config, previous24kEgp, startMs) }
            )
            DataSourceType.AUTO_LIVE -> buildList {
                // 1. Live verified Egyptian local gold market feeds (Sagha)
                add { fetchFromEgyptSaghaFeed("https://isagha.com/prices", config, previous24kEgp, startMs) }
                add { fetchFromEgyptSaghaFeed("https://www.isagha.com/prices", config, previous24kEgp, startMs) }
                add { fetchFromEgyptSaghaFeed("https://egypt.gold-price-today.com/", config, previous24kEgp, startMs) }
                add { fetchFromEgyptSaghaFeed("https://www.masrawy.com/gold", config, previous24kEgp, startMs) }
                add { fetchFromEgyptSaghaFeed("https://goldbullioneg.com/", config, previous24kEgp, startMs) }
                add { fetchFromEgyptSaghaFeed("https://btcegyptgold.com/", config, previous24kEgp, startMs) }
                // 2. Live GoldAPI.io if key is configured
                if (hasValidGoldApiKey) {
                    add { fetchFromGoldApiIo(goldApiKey, config, previous24kEgp, startMs) }
                }
                // 3. Global live spot + USD/EGP fallbacks
                add { fetchFromYahooSpotAndFx(config, previous24kEgp, startMs) }
                add { fetchFromGoldPriceOrg(config, previous24kEgp, startMs) }
                add { fetchFromGoldApiComAndFx(config, previous24kEgp, startMs) }
            }
        }

        var lastError: Throwable? = null
        for (attempt in attempts) {
            try {
                return@withContext Result.success(attempt())
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IOException("تعذر جلب الأسعار الحية حالياً"))
    }

    private fun fetchFromEgyptSaghaFeed(
        url: String,
        config: AppConfig,
        previous24kEgp: Double?,
        startMs: Long
    ): LiveMarketFetchSuccess {
        val html = executeGet(
            url = url,
            accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        )
        val parsed = EgyptSaghaHtmlParser.parseEgyptMarketHtml(html)
            ?: throw IOException("تعذر استخراج جدول أسعار الذهب المحلي")

        val spotQuote = fetchSpotOunceFallback(parsed.ounceUsd)
        val ounceUsd = parsed.ounceUsd?.takeIf { it > 0.0 } ?: spotQuote.ounceUsd
        val usdToEgp = runCatching { fetchUsdToEgp() }
            .getOrElse { parsed.usdToEgp?.takeIf { r -> r > 0.0 } ?: ((parsed.gram24k * GoldPriceCalculator.GRAMS_PER_TROY_OUNCE) / ounceUsd) }

        // Cross-check Egyptian parsed 24K against global spot EGP (sanity window 0.85x..1.40x)
        val global24k = (ounceUsd * usdToEgp) / GoldPriceCalculator.GRAMS_PER_TROY_OUNCE
        if (parsed.gram24k < global24k * 0.85 || parsed.gram24k > global24k * 1.40) {
            throw IOException("عدم تطابق قراءة السعر المحلي مع النطاق العالمي المرجعي")
        }

        val nowMs = System.currentTimeMillis()
        val iso = formatIsoUtc(nowMs)
        val snapshot = GoldPriceCalculator.calculateFromEgyptMarket(
            egyptGram24k = parsed.gram24k,
            ounceUsd = ounceUsd,
            usdToEgp = usdToEgp,
            ounceChangeUsd = spotQuote.changeUsd,
            ounceChangePercent = spotQuote.changePercent,
            config = config,
            previous24kEgp = previous24kEgp,
            sourceName = "السوق المصري المباشر",
            sourceFetchTimeIso = iso,
            fetchedAtMillis = nowMs,
            egyptGram21k = parsed.gram21k,
            egyptGram18k = parsed.gram18k,
            egyptGram14k = parsed.gram14k,
            egyptPound21k = parsed.pound21k,
            buy24k = parsed.buyGram24k,
            buy21k = parsed.buyGram21k,
            buy18k = parsed.buyGram18k,
            buy14k = parsed.buyGram14k,
            buyPound21k = parsed.buyPound21k,
            localChange24k = parsed.localChange24k,
            localChangePercent24k = parsed.localChangePercent24k
        )
        return LiveMarketFetchSuccess(
            snapshot = snapshot,
            providerName = "السوق المصري المباشر",
            latencyMs = (nowMs - startMs).coerceAtLeast(1L)
        )
    }

    private fun fetchSpotOunceFallback(existingOunceUsd: Double?): SpotOunceQuote {
        val yahooSpot = runCatching { fetchYahooSpotQuote() }.getOrNull()
        if (yahooSpot != null) {
            return if (existingOunceUsd != null && existingOunceUsd > 0.0) {
                yahooSpot.copy(ounceUsd = existingOunceUsd)
            } else {
                yahooSpot
            }
        }
        val gpSpot = runCatching { fetchGoldPriceOrgSpotQuote() }.getOrNull()
        if (gpSpot != null) {
            return if (existingOunceUsd != null && existingOunceUsd > 0.0) {
                gpSpot.copy(ounceUsd = existingOunceUsd)
            } else {
                gpSpot
            }
        }
        if (existingOunceUsd != null && existingOunceUsd > 0.0) {
            return SpotOunceQuote(
                ounceUsd = existingOunceUsd,
                changeUsd = 0.0,
                changePercent = 0.0,
                timestampIso = formatIsoUtc(System.currentTimeMillis())
            )
        }
        val goldApiComBody = executeGet("https://api.gold-api.com/price/XAU")
        val json = JSONObject(goldApiComBody)
        val price = json.optDouble("price", 0.0)
        if (price <= 0.0) throw IOException("تعذر جلب سعر الأوقية العالمي")
        return SpotOunceQuote(
            ounceUsd = price,
            changeUsd = 0.0,
            changePercent = 0.0,
            timestampIso = json.optString("updatedAt").ifBlank { formatIsoUtc(System.currentTimeMillis()) }
        )
    }

    private fun fetchYahooSpotQuote(): SpotOunceQuote {
        val urls = listOf(
            "https://query1.finance.yahoo.com/v8/finance/chart/XAUUSD=X?range=1d&interval=5m",
            "https://query1.finance.yahoo.com/v8/finance/chart/GC=F?range=1d&interval=5m"
        )
        var lastErr: Throwable? = null
        for (url in urls) {
            try {
                val body = executeGet(url)
                val meta = JSONObject(body)
                    .optJSONObject("chart")
                    ?.optJSONArray("result")
                    ?.optJSONObject(0)
                    ?.optJSONObject("meta")
                    ?: continue

                val price = meta.optDouble("regularMarketPrice", 0.0)
                if (price <= 0.0) continue
                val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
                val changeUsd = if (prevClose > 0.0) price - prevClose else 0.0
                val changePct = if (prevClose > 0.0) (changeUsd / prevClose) * 100.0 else 0.0
                val tsSec = meta.optLong("regularMarketTime", System.currentTimeMillis() / 1000L)
                return SpotOunceQuote(
                    ounceUsd = price,
                    changeUsd = changeUsd,
                    changePercent = changePct,
                    timestampIso = formatIsoUtc(tsSec * 1000L)
                )
            } catch (t: Throwable) {
                lastErr = t
            }
        }
        throw (lastErr ?: IOException("بيانات الأوقية غير متاحة"))
    }

    private fun fetchGoldPriceOrgSpotQuote(): SpotOunceQuote {
        val body = executeGet(
            url = "https://data-asg.goldprice.org/dbXRates/USD,EGP",
            extraHeaders = mapOf(
                "Referer" to "https://goldprice.org/",
                "Origin" to "https://goldprice.org"
            )
        )
        val json = JSONObject(body)
        val items = json.optJSONArray("items") ?: throw IOException("بيانات الأوقية غير مكتملة")
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            if (item.optString("curr").equals("USD", ignoreCase = true)) {
                val price = item.optDouble("xauPrice", 0.0)
                if (price > 0.0) {
                    return SpotOunceQuote(
                        ounceUsd = price,
                        changeUsd = item.optDouble("chgXau", 0.0),
                        changePercent = item.optDouble("pcXau", 0.0),
                        timestampIso = json.optString("date").ifBlank { formatIsoUtc(System.currentTimeMillis()) }
                    )
                }
            }
        }
        throw IOException("قيمة الأوقية غير متاحة")
    }

    private fun fetchFromYahooSpotAndFx(
        config: AppConfig,
        previous24kEgp: Double?,
        startMs: Long
    ): LiveMarketFetchSuccess {
        val spot = fetchYahooSpotQuote()
        val usdToEgp = fetchUsdToEgp()
        val nowMs = System.currentTimeMillis()
        val snapshot = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = spot.ounceUsd,
            usdToEgp = usdToEgp,
            ounceChangeUsd = spot.changeUsd,
            ounceChangePercent = spot.changePercent,
            config = config,
            previous24kEgp = previous24kEgp,
            sourceName = "الأسعار الفورية",
            sourceFetchTimeIso = spot.timestampIso,
            fetchedAtMillis = nowMs
        )
        return LiveMarketFetchSuccess(
            snapshot = snapshot,
            providerName = "الأسعار الفورية",
            latencyMs = (nowMs - startMs).coerceAtLeast(1L)
        )
    }

    private fun fetchFromGoldApiIo(
        apiKey: String,
        config: AppConfig,
        previous24kEgp: Double?,
        startMs: Long
    ): LiveMarketFetchSuccess {
        val body = executeGet(
            url = "https://www.goldapi.io/api/XAU/USD",
            extraHeaders = mapOf("x-access-token" to apiKey)
        )
        val json = JSONObject(body)
        val ounceUsd = json.optDouble("price", 0.0)
        if (ounceUsd <= 0.0) throw IOException("استجابة غير صالحة من خدمة الأسعار")
        val chUsd = json.optDouble("ch", 0.0)
        val chPct = json.optDouble("chp", 0.0)
        val tsSec = json.optLong("timestamp", System.currentTimeMillis() / 1000L)
        val iso = formatIsoUtc(tsSec * 1000L)

        val usdToEgp = fetchUsdToEgp()
        val nowMs = System.currentTimeMillis()
        val snapshot = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = ounceUsd,
            usdToEgp = usdToEgp,
            ounceChangeUsd = chUsd,
            ounceChangePercent = chPct,
            config = config,
            previous24kEgp = previous24kEgp,
            sourceName = "الأسعار الفورية",
            sourceFetchTimeIso = iso,
            fetchedAtMillis = nowMs
        )
        return LiveMarketFetchSuccess(
            snapshot = snapshot,
            providerName = "الأسعار الفورية",
            latencyMs = (nowMs - startMs).coerceAtLeast(1L)
        )
    }

    private fun fetchFromGoldPriceOrg(
        config: AppConfig,
        previous24kEgp: Double?,
        startMs: Long
    ): LiveMarketFetchSuccess {
        val body = executeGet(
            url = "https://data-asg.goldprice.org/dbXRates/USD,EGP",
            extraHeaders = mapOf(
                "Referer" to "https://goldprice.org/",
                "Origin" to "https://goldprice.org"
            )
        )
        val json = JSONObject(body)
        val items = json.optJSONArray("items") ?: throw IOException("بيانات غير مكتملة")
        if (items.length() == 0) throw IOException("لا توجد أسعار متاحة حالياً")

        var usdItem: JSONObject? = null
        var egpItem: JSONObject? = null
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            when (item.optString("curr").uppercase(Locale.US)) {
                "USD" -> usdItem = item
                "EGP" -> egpItem = item
            }
        }
        val mainUsd = usdItem ?: items.getJSONObject(0)
        val ounceUsd = mainUsd.optDouble("xauPrice", 0.0)
        if (ounceUsd <= 0.0) throw IOException("قيمة الأوقية غير صالحة")

        val chUsd = mainUsd.optDouble("chgXau", 0.0)
        val chPct = mainUsd.optDouble("pcXau", 0.0)

        val usdToEgp = runCatching { fetchUsdToEgp() }.getOrElse {
            val egpOunce = egpItem?.optDouble("xauPrice", 0.0) ?: 0.0
            if (egpOunce > 0.0) egpOunce / ounceUsd else throw it
        }

        val nowMs = System.currentTimeMillis()
        val sourceDate = json.optString("date").ifBlank { formatIsoUtc(nowMs) }
        val snapshot = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = ounceUsd,
            usdToEgp = usdToEgp,
            ounceChangeUsd = chUsd,
            ounceChangePercent = chPct,
            config = config,
            previous24kEgp = previous24kEgp,
            sourceName = "الأسعار الفورية",
            sourceFetchTimeIso = sourceDate,
            fetchedAtMillis = nowMs
        )
        return LiveMarketFetchSuccess(
            snapshot = snapshot,
            providerName = "الأسعار الفورية",
            latencyMs = (nowMs - startMs).coerceAtLeast(1L)
        )
    }

    private fun fetchFromGoldApiComAndFx(
        config: AppConfig,
        previous24kEgp: Double?,
        startMs: Long
    ): LiveMarketFetchSuccess {
        val body = executeGet("https://api.gold-api.com/price/XAU")
        val json = JSONObject(body)
        val ounceUsd = json.optDouble("price", 0.0)
        if (ounceUsd <= 0.0) throw IOException("استجابة غير صالحة لبيانات الذهب")

        val usdToEgp = fetchUsdToEgp()
        val nowMs = System.currentTimeMillis()
        val updatedIso = json.optString("updatedAt").ifBlank { formatIsoUtc(nowMs) }
        val snapshot = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = ounceUsd,
            usdToEgp = usdToEgp,
            ounceChangeUsd = 0.0,
            ounceChangePercent = 0.0,
            config = config,
            previous24kEgp = previous24kEgp,
            sourceName = "الأسعار الفورية",
            sourceFetchTimeIso = updatedIso,
            fetchedAtMillis = nowMs
        )
        return LiveMarketFetchSuccess(
            snapshot = snapshot,
            providerName = "الأسعار الفورية",
            latencyMs = (nowMs - startMs).coerceAtLeast(1L)
        )
    }

    private fun fetchUsdToEgp(): Double {
        val primaryError: Throwable? = try {
            val body = executeGet("https://open.er-api.com/v6/latest/USD")
            val json = JSONObject(body)
            val rate = json.optJSONObject("rates")?.optDouble("EGP", 0.0) ?: 0.0
            if (rate > 0.0) return rate
            IOException("سعر صرف EGP غير متاح")
        } catch (t: Throwable) {
            t
        }

        try {
            val yahooFxBody = executeGet(
                "https://query1.finance.yahoo.com/v8/finance/chart/EGP=X?range=1d&interval=15m"
            )
            val rate = JSONObject(yahooFxBody)
                .optJSONObject("chart")
                ?.optJSONArray("result")
                ?.optJSONObject(0)
                ?.optJSONObject("meta")
                ?.optDouble("regularMarketPrice", 0.0)
                ?: 0.0
            if (rate > 0.0) return rate
        } catch (_: Throwable) {
            // Fall through to next FX feed
        }

        return try {
            val fallbackBody = executeGet(
                "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json"
            )
            val fallbackJson = JSONObject(fallbackBody)
            val rate = fallbackJson.optJSONObject("usd")?.optDouble("egp", 0.0) ?: 0.0
            if (rate > 0.0) rate else throw IOException("سعر صرف الدولار غير صالح")
        } catch (t: Throwable) {
            throw IOException(primaryError?.message ?: t.message ?: "تعذر جلب سعر الدولار مقابل الجنيه")
        }
    }

    suspend fun fetchHistoricalChart(
        timeframe: ChartTimeframe,
        usdToEgp: Double,
        karatCode: KaratCode,
        config: AppConfig,
        localMarketMultiplier: Double = 1.0
    ): Result<List<ChartPoint>> = withContext(Dispatchers.IO) {
        try {
            if (usdToEgp <= 0.0) {
                return@withContext Result.failure(IllegalStateException("لا يتوفر سعر صرف لتحميل الرسم البياني"))
            }
            val url =
                "https://query1.finance.yahoo.com/v8/finance/chart/GC=F?range=${timeframe.yahooRange}&interval=${timeframe.yahooInterval}"
            val body = executeGet(url)
            val root = JSONObject(body)
            val resultObj = root.optJSONObject("chart")
                ?.optJSONArray("result")
                ?.optJSONObject(0)
                ?: throw IOException("لا تتوفر بيانات تاريخية للرسم البياني")

            val timestamps = resultObj.optJSONArray("timestamp")
                ?: throw IOException("الطوابع الزمنية غير متاحة")
            val closes = resultObj.optJSONObject("indicators")
                ?.optJSONArray("quote")
                ?.optJSONObject(0)
                ?.optJSONArray("close")
                ?: throw IOException("أسعار الإغلاق التاريخية غير متاحة")

            val nowMs = System.currentTimeMillis()
            val cutoffMs = nowMs - timeframe.windowMillis
            val points = mutableListOf<ChartPoint>()
            val safeMultiplier = localMarketMultiplier.coerceIn(0.85, 1.40)

            val count = minOf(timestamps.length(), closes.length())
            for (i in 0 until count) {
                if (closes.isNull(i)) continue
                val ounceUsd = closes.optDouble(i, 0.0)
                if (ounceUsd <= 0.0) continue
                val tsMillis = timestamps.optLong(i, 0L) * 1000L
                if (tsMillis <= 0L) continue
                if (timeframe == ChartTimeframe.HOUR_1 && tsMillis < cutoffMs) continue

                val value = convertOunceUsdForKarat(ounceUsd, usdToEgp, karatCode, config, safeMultiplier)
                points.add(ChartPoint(timestampMillis = tsMillis, value = value))
            }

            if (points.isEmpty() && timeframe == ChartTimeframe.HOUR_1) {
                for (i in maxOf(0, count - 12) until count) {
                    if (closes.isNull(i)) continue
                    val ounceUsd = closes.optDouble(i, 0.0)
                    val tsMillis = timestamps.optLong(i, 0L) * 1000L
                    if (ounceUsd > 0.0 && tsMillis > 0L) {
                        points.add(
                            ChartPoint(
                                timestampMillis = tsMillis,
                                value = convertOunceUsdForKarat(ounceUsd, usdToEgp, karatCode, config, safeMultiplier)
                            )
                        )
                    }
                }
            }

            if (points.isEmpty()) {
                Result.failure(IOException("لا توجد نقاط سعرية متاحة لهذه الفترة"))
            } else {
                Result.success(points)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun convertOunceUsdForKarat(
        ounceUsd: Double,
        usdToEgp: Double,
        karat: KaratCode,
        config: AppConfig,
        localMultiplier: Double
    ): Double {
        if (karat == KaratCode.OUNCE) return ounceUsd
        val base24 = GoldPriceCalculator.applyConfigToSpot(ounceUsd * localMultiplier, usdToEgp, config)
        return when (karat) {
            KaratCode.K24 -> base24
            KaratCode.K21 -> base24 * 21.0 / 24.0
            KaratCode.K18 -> base24 * 18.0 / 24.0
            KaratCode.K14 -> base24 * 14.0 / 24.0
            KaratCode.POUND -> (base24 * 21.0 / 24.0) * GoldPriceCalculator.POUND_WEIGHT_GRAMS
            KaratCode.OUNCE -> ounceUsd
        }
    }

    private fun executeGet(
        url: String,
        accept: String = "application/json",
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("Accept-Language", "ar-EG,ar;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("User-Agent", BROWSER_USER_AGENT)
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            when (response.code) {
                in 200..299 -> return rawBody
                429 -> throw ApiRateLimitException("تم تجاوز حد الطلبات المسموح به (429). انتظر قليلاً.")
                401, 403 -> throw ApiAuthException("تعذر الوصول للخدمة (${response.code}).")
                else -> throw IOException("خطأ من خادم الأسعار (${response.code})")
            }
        }
    }

    private fun formatIsoUtc(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(epochMillis))
    }
}
