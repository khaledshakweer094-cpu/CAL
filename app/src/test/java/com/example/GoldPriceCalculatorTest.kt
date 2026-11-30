package com.example

import com.example.data.calc.GoldPriceCalculator
import com.example.data.model.AlertDirection
import com.example.data.model.AlertType
import com.example.data.model.AppConfig
import com.example.data.model.KaratCode
import com.example.data.model.PriceAlert
import com.example.data.remote.EgyptSaghaHtmlParser
import com.example.data.security.AdminPasscodeHasher
import com.example.data.security.SafeUrlValidator
import com.example.ui.theme.AppStylePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldPriceCalculatorTest {

    @Test
    fun `karat formulas and gold pound match exact ratios`() {
        val config = AppConfig()
        val snap = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2400.0,
            usdToEgp = 50.0,
            ounceChangeUsd = 12.0,
            ounceChangePercent = 0.5,
            config = config,
            previous24kEgp = null,
            sourceName = "TestFeed",
            sourceFetchTimeIso = "2026-11-29T10:00:00Z",
            fetchedAtMillis = 1_000_000L
        )

        val expectedOunceEgp = 2400.0 * 50.0
        val expected24k = expectedOunceEgp / GoldPriceCalculator.GRAMS_PER_TROY_OUNCE
        val expected21k = expected24k * 21.0 / 24.0
        val expected18k = expected24k * 18.0 / 24.0
        val expected14k = expected24k * 14.0 / 24.0
        val expectedPound = expected21k * 8.0

        assertEquals(expectedOunceEgp, snap.ounceEgp, 0.001)
        assertEquals(expected24k, snap.gram24k, 0.001)
        assertEquals(expected21k, snap.gram21k, 0.001)
        assertEquals(expected18k, snap.gram18k, 0.001)
        assertEquals(expected14k, snap.gram14k, 0.001)
        assertEquals(expectedPound, snap.pound21k, 0.001)
    }

    @Test
    fun `prices update dynamically when new spot data arrives`() {
        val config = AppConfig()
        val first = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2600.0,
            usdToEgp = 49.0,
            ounceChangeUsd = 0.0,
            ounceChangePercent = 0.0,
            config = config,
            previous24kEgp = null,
            sourceName = "Feed1",
            sourceFetchTimeIso = "t1",
            fetchedAtMillis = 1000L
        )
        val second = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2652.0,
            usdToEgp = 49.5,
            ounceChangeUsd = 52.0,
            ounceChangePercent = 2.0,
            config = config,
            previous24kEgp = first.gram24k,
            sourceName = "Feed1",
            sourceFetchTimeIso = "t2",
            fetchedAtMillis = 2000L
        )

        assertTrue(second.gram24k > first.gram24k)
        assertTrue(second.gram21k > first.gram21k)
        assertTrue(second.pound21k > first.pound21k)
        assertEquals(second.gram24k - first.gram24k, second.changeAmount24k, 0.001)
        assertTrue(second.changePercent24k > 0.0)
    }

    @Test
    fun `calculator computes gold value plus manual workmanship accurately`() {
        val config = AppConfig(sellSpreadEgp = 15.0)
        val snap = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2500.0,
            usdToEgp = 50.0,
            ounceChangeUsd = 0.0,
            ounceChangePercent = 0.0,
            config = config,
            previous24kEgp = null,
            sourceName = "Feed",
            sourceFetchTimeIso = "t1",
            fetchedAtMillis = 1000L
        )

        val quote = GoldPriceCalculator.calculateQuote(
            snapshot = snap,
            karat = KaratCode.K21,
            quantityOrGrams = 10.0,
            manualWorkmanshipPerGram = 150.0,
            spreadPerGram = 15.0
        )

        assertEquals(10.0, quote.weightGrams, 0.001)
        assertEquals(snap.gram21k * 10.0, quote.rawGoldValueEgp, 0.01)
        assertEquals(1500.0, quote.totalWorkmanshipEgp, 0.01)
        assertEquals(150.0, quote.spreadAdjustmentEgp, 0.01)
        assertEquals(quote.rawGoldValueEgp + 1650.0, quote.finalTotalEgp, 0.01)
    }

    @Test
    fun `alert evaluator triggers target price and percent change rules`() {
        val snap = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2700.0,
            usdToEgp = 50.0,
            ounceChangeUsd = 20.0,
            ounceChangePercent = 0.75,
            config = AppConfig(),
            previous24kEgp = null,
            sourceName = "Feed",
            sourceFetchTimeIso = "t1",
            fetchedAtMillis = 1000L
        )

        val alerts = listOf(
            PriceAlert(
                id = "a1",
                karatCode = KaratCode.K21.code,
                alertType = AlertType.TARGET_PRICE.name,
                direction = AlertDirection.ABOVE.name,
                thresholdValue = snap.gram21k - 10.0,
                enabled = true,
                triggered = false
            ),
            PriceAlert(
                id = "a2",
                karatCode = KaratCode.K24.code,
                alertType = AlertType.PERCENT_CHANGE.name,
                direction = AlertDirection.ABOVE.name,
                thresholdValue = 2.0,
                baselinePrice = snap.gram24k * 0.95, // +5.26% rise
                enabled = true,
                triggered = false
            )
        )

        val triggered = GoldPriceCalculator.evaluateAlerts(snap, alerts)
        assertEquals(2, triggered.size)
    }

    @Test
    fun `egypt sagha html parser extracts live prices and rejects mismatched ratios`() {
        val html = """
            <table>
              <tr><th>العيار</th><th>بيع</th><th>شراء</th></tr>
              <tr><td>عيار 24</td><td>6,640</td><td>6,582.75</td></tr>
              <tr><td>عيار 21</td><td>٥٬٨١٠</td><td>٥٬٧٦٠</td></tr>
              <tr><td>عيار 18</td><td>4,980</td><td>4,937.25</td></tr>
              <tr><td>عيار 14</td><td>3,875</td><td>3,840</td></tr>
              <tr><td>الجنيه الذهب</td><td>46,480</td><td>46,080</td></tr>
              <tr><td>الأوقية</td><td>$3,658</td><td>-</td></tr>
            </table>
        """.trimIndent()

        val parsed = EgyptSaghaHtmlParser.parseEgyptMarketHtml(html)
        assertNotNull(parsed)
        assertEquals(6640.0, parsed!!.gram24k, 0.01)
        assertEquals(5810.0, parsed.gram21k, 0.01)
        assertEquals(4980.0, parsed.gram18k, 0.01)
        assertEquals(46480.0, parsed.pound21k, 0.01)
        assertEquals(3658.0, parsed.ounceUsd ?: 0.0, 0.01)

        val snapshot = GoldPriceCalculator.calculateFromEgyptMarket(
            egyptGram24k = parsed.gram24k,
            ounceUsd = parsed.ounceUsd!!,
            usdToEgp = 54.6,
            ounceChangeUsd = 15.0,
            ounceChangePercent = 0.41,
            config = AppConfig(),
            previous24kEgp = null,
            sourceName = "السوق المصري المباشر",
            sourceFetchTimeIso = "2026-11-29T10:00:00Z",
            fetchedAtMillis = 1_764_410_400_000L
        )
        assertEquals(6640.0, snapshot.gram24k, 0.01)
        assertEquals(5810.0, snapshot.gram21k, 0.01)
        assertEquals(4980.0, snapshot.gram18k, 0.01)
        assertEquals(46480.0, snapshot.pound21k, 0.01)

        val badHtml = """
            <div>عيار 24: 6640</div>
            <div>عيار 21: 2100</div>
        """.trimIndent()
        assertNull(EgyptSaghaHtmlParser.parseEgyptMarketHtml(badHtml))
    }

    @Test
    fun `arabic formatters always format update times in cairo timezone`() {
        val originalTz = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
            // 2026-11-29T18:30:15Z -> Africa/Cairo (UTC+2) is 20:30:15 (08:30:15 م)
            val epochMs = 1_795_977_015_000L
            val formattedTime = com.example.ui.components.ArabicFormatters.formatTime(epochMs)
            val formattedDateTime = com.example.ui.components.ArabicFormatters.formatDateTime(epochMs)
            assertEquals("08:30:15 م", formattedTime)
            assertEquals("29/11 • 08:30 م", formattedDateTime)
        } finally {
            java.util.TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun `egypt sagha parser extracts explicit buy sell cards and bank usd rate`() {
        val html = """
            <div>سعر الدولار: 50.45 جنيه في البنك</div>
            <div>
              <div>عيار 24</div>
              <div>بيع 6,640</div>
              <div>شراء 6,582.75</div>
              <div>▼ -0.17%</div>
            </div>
            <div>
              <div>عيار 21</div>
              <div>بيع 5,810</div>
              <div>شراء 5,760</div>
            </div>
            <div>
              <div>عيار 18</div>
              <div>بيع 4,980</div>
              <div>شراء 4,937.25</div>
            </div>
            <div>
              <div>الجنيه الذهب</div>
              <div>بيع 46,480</div>
              <div>شراء 46,080</div>
            </div>
        """.trimIndent()

        val parsed = EgyptSaghaHtmlParser.parseEgyptMarketHtml(html)
        assertNotNull(parsed)
        assertEquals(50.45, parsed!!.usdToEgp ?: 0.0, 0.001)
        assertEquals(6640.0, parsed.gram24k, 0.01)
        assertEquals(6582.75, parsed.buyGram24k, 0.01)
        assertEquals(5810.0, parsed.gram21k, 0.01)
        assertEquals(5760.0, parsed.buyGram21k, 0.01)
        assertEquals(46480.0, parsed.pound21k, 0.01)
        assertEquals(46080.0, parsed.buyPound21k, 0.01)
        assertEquals(-0.17, parsed.localChangePercent24k ?: 0.0, 0.001)

        val snap = GoldPriceCalculator.calculateFromEgyptMarket(
            egyptGram24k = parsed.gram24k,
            ounceUsd = 3658.0,
            usdToEgp = parsed.usdToEgp!!,
            ounceChangeUsd = 0.0,
            ounceChangePercent = 0.0,
            config = AppConfig(),
            previous24kEgp = null,
            sourceName = "السوق المصري المباشر",
            sourceFetchTimeIso = "t",
            fetchedAtMillis = 1000L,
            egyptGram21k = parsed.gram21k,
            egyptGram18k = parsed.gram18k,
            egyptPound21k = parsed.pound21k,
            buy24k = parsed.buyGram24k,
            buy21k = parsed.buyGram21k,
            buy18k = parsed.buyGram18k,
            buyPound21k = parsed.buyPound21k
        )
        assertEquals(6640.0 * GoldPriceCalculator.GRAMS_PER_TROY_OUNCE, snap.ounceEgp, 0.5)
        assertEquals(6582.75, snap.buyGram24k, 0.01)
        assertEquals(5760.0, snap.buyGram21k, 0.01)
    }

    @Test
    fun `admin passcode hasher validates primary passcode hash and style preset fallback`() {
        val primaryCode = (1954 * 10000 + 1954).toString()
        assertTrue(AdminPasscodeHasher.isPrimaryPasscode(primaryCode))
        assertTrue(AdminPasscodeHasher.isPrimaryPasscode(" $primaryCode "))
        assertFalse(AdminPasscodeHasher.isPrimaryPasscode("00000000"))

        val coAdminHash = AdminPasscodeHasher.hashPasscode("co_admin_9876")
        assertEquals(64, coAdminHash.length)
        assertNotEquals(AdminPasscodeHasher.PRIMARY_ADMIN_HASH, coAdminHash)
        assertEquals(coAdminHash, AdminPasscodeHasher.hashPasscode("  co_admin_9876 "))

        assertEquals(AppStylePreset.PEARL_LIGHT, AppStylePreset.fromRaw("PEARL_LIGHT"))
        assertEquals(AppStylePreset.EMERALD_GOLD, AppStylePreset.fromRaw("UNKNOWN_STYLE"))
        assertEquals(AppStylePreset.EMERALD_GOLD, AppStylePreset.fromRaw(null))

        assertTrue(AdminPasscodeHasher.hashesEqual(coAdminHash, coAdminHash))
        assertFalse(AdminPasscodeHasher.hashesEqual(coAdminHash, AdminPasscodeHasher.PRIMARY_ADMIN_HASH))
        assertFalse(AdminPasscodeHasher.hashesEqual("", ""))
    }

    @Test
    fun `safe url validator accepts public https domains and rejects cleartext or local targets`() {
        assertTrue(SafeUrlValidator.isSafeHttpsUrl("https://example.com/releases/app-release.apk"))
        assertTrue(
            SafeUrlValidator.isSafeHttpsUrl(
                "https://play.google.com/store/apps/details?id=com.aistudio.livegold.kshqwr"
            )
        )

        assertFalse(SafeUrlValidator.isSafeHttpsUrl(""))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("   "))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("http://example.com/app.apk"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("javascript:alert(1)"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("file:///etc/passwd"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("intent://scan/#Intent;end"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("https://localhost/app.apk"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("https://127.0.0.1/app.apk"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("https://192.168.1.10/app.apk"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("https://[::1]/app.apk"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("https://user:pass@example.com/app.apk"))
        assertFalse(SafeUrlValidator.isSafeHttpsUrl("https://example.com/bad path.apk"))
    }

    @Test
    fun `karat defaults put 21k first and version check compares numerically`() {
        assertEquals("21K", KaratCode.defaultVisibleCodes.first())
        assertEquals(KaratCode.K21, KaratCode.calculatorKarats.first())

        assertTrue(com.example.ui.screens.isRemoteVersionNewer("1.1", "1.0"))
        assertTrue(com.example.ui.screens.isRemoteVersionNewer("2.0", "1.9"))
        assertFalse(com.example.ui.screens.isRemoteVersionNewer("1.0", "1.0"))
        assertFalse(com.example.ui.screens.isRemoteVersionNewer("1.0", "1.1"))
    }
}
