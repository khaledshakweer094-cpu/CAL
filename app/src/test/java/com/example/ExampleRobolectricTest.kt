package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.calc.GoldPriceCalculator
import com.example.data.local.UserUsageStats
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.AppConfig
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.PricesHomeScreen
import com.example.ui.theme.AppStylePreset
import com.example.ui.theme.AsaarLahzeyaTheme
import com.example.ui.viewmodel.AdminSessionState
import com.example.ui.viewmodel.MarketUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context matches arabic app name`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("السيده زينب", appName)
    }

    @Test
    fun `app route items contain only prices, charts, and calculator`() {
        assertEquals("prices", AppRoute.Prices.route)
        assertEquals(3, AppRoute.items.size)
        assertEquals(listOf(AppRoute.Prices, AppRoute.Charts, AppRoute.Calculator), AppRoute.items)
        AppRoute.items.forEach { item ->
            assertEquals(true, item.route.isNotBlank())
            assertEquals(true, item.label.isNotBlank())
        }
    }

    @Test
    fun `prices home screen displays brand, bank dollar, user count box, karats, pound, and footer`() {
        val config = AppConfig()
        val snapshot = GoldPriceCalculator.calculateFromEgyptMarket(
            egyptGram24k = 6640.0,
            ounceUsd = 3658.0,
            usdToEgp = 50.2,
            ounceChangeUsd = 10.0,
            ounceChangePercent = 0.38,
            config = config,
            previous24kEgp = null,
            sourceName = "السوق المصري المباشر",
            sourceFetchTimeIso = "2026-11-29T10:00:00Z",
            fetchedAtMillis = 1_764_410_400_000L,
            egyptGram21k = 5810.0,
            egyptGram18k = 4980.0,
            egyptGram14k = 3873.0,
            egyptPound21k = 46480.0,
            buy24k = 6582.75,
            buy21k = 5760.0,
            buy18k = 4937.25,
            buy14k = 3840.0,
            buyPound21k = 46080.0
        )

        var refreshed = false
        var openedAdmin = false
        composeTestRule.setContent {
            AsaarLahzeyaTheme(stylePreset = config.stylePreset) {
                PricesHomeScreen(
                    marketState = MarketUiState(snapshot = snapshot, isLoading = false),
                    appConfig = config,
                    userUsageStats = UserUsageStats(
                        usersCount = 5,
                        visitsCount = 19,
                        activeNowCount = 3
                    ),
                    onRefreshNow = { refreshed = true },
                    onOpenAdmin = { openedAdmin = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("السيده زينب").assertIsDisplayed()
        composeTestRule.onNodeWithText("دولار البنك").assertIsDisplayed()
        composeTestRule.onNodeWithTag("users_count_box").assertIsDisplayed()
        composeTestRule.onNodeWithText("عدد المستخدمين").assertIsDisplayed()
        composeTestRule.onNodeWithText("5").assertIsDisplayed()
        composeTestRule.onNodeWithTag("active_users_box").assertIsDisplayed()
        composeTestRule.onNodeWithText("عدد النشط على التطبيق").assertIsDisplayed()
        composeTestRule.onNodeWithText("3").assertIsDisplayed()
        composeTestRule.onNodeWithText("المصدر:", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("open_admin_button").performClick()
        assertEquals(true, openedAdmin)

        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("indicative_prices_disclaimer"))
        composeTestRule.onNodeWithTag("indicative_prices_disclaimer").assertExists()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("ذهب عيار 21"))
        val top21k = composeTestRule.onNodeWithText("ذهب عيار 21").fetchSemanticsNode().boundsInRoot.top
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("ذهب عيار 24"))
        val top24k = composeTestRule.onNodeWithText("ذهب عيار 24").fetchSemanticsNode().boundsInRoot.top
        org.junit.Assert.assertTrue("21K should appear before 24K", top21k < top24k)
        composeTestRule.onNodeWithText("ذهب عيار 21").assertExists()
        composeTestRule.onNodeWithText("ذهب عيار 24").assertExists()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("الجنيه الذهب عيار 21"))
        composeTestRule.onNodeWithText("الجنيه الذهب عيار 21").assertExists()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("footer_indicative_disclaimer"))
        composeTestRule.onNodeWithTag("footer_indicative_disclaimer").assertExists()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("إدارة / خالد محمد شقوير"))
        composeTestRule.onNodeWithText("إدارة / خالد محمد شقوير").assertExists()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("تحديث الآن"))
        composeTestRule.onNodeWithTag("refresh_now_button").performClick()
        assertEquals(true, refreshed)
    }

    @Test
    fun `prices home screen displays no prices card and update notice when enabled by admin`() {
        val config = AppConfig(
            pricesUnavailable = true,
            pricesUnavailableMessage = "توقف مؤقت لحين استقرار البورصة",
            stylePreset = AppStylePreset.PEARL_LIGHT.name,
            latestAppVersion = "2.0",
            appUpdateNotes = "تحسينات في الأداء والأسعار",
            forceAppUpdate = true
        )

        composeTestRule.setContent {
            AsaarLahzeyaTheme(stylePreset = config.stylePreset) {
                PricesHomeScreen(
                    marketState = MarketUiState(snapshot = null, isLoading = false),
                    appConfig = config,
                    onRefreshNow = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_update_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("2.0", substring = true).assertIsDisplayed()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("no_prices_screen_card"))
        composeTestRule.onNodeWithTag("no_prices_screen_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("لا يوجد أسعار الآن").assertIsDisplayed()
        composeTestRule.onNodeWithText("توقف مؤقت لحين استقرار البورصة").assertIsDisplayed()
    }

    @Test
    fun `prices home screen shows stale cache warning when offline`() {
        val config = AppConfig()
        val staleSnapshot = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2650.0,
            usdToEgp = 50.0,
            ounceChangeUsd = 0.0,
            ounceChangePercent = 0.0,
            config = config,
            previous24kEgp = null,
            sourceName = "السوق المصري المباشر",
            sourceFetchTimeIso = "2026-11-29T09:00:00Z",
            fetchedAtMillis = 1_764_406_800_000L
        ).copy(isStale = true)

        composeTestRule.setContent {
            AsaarLahzeyaTheme {
                PricesHomeScreen(
                    marketState = MarketUiState(
                        snapshot = staleSnapshot,
                        isLoading = false,
                        errorMessage = "لا يوجد اتصال بالإنترنت"
                    ),
                    appConfig = config,
                    onRefreshNow = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("تنبيه: سعر محفوظ قديم (غير لحظي)").assertIsDisplayed()
    }

    @Test
    fun `admin screen passcode login and primary admin controls respond properly`() {
        var submittedPasscode = ""
        composeTestRule.setContent {
            AsaarLahzeyaTheme {
                AdminScreen(
                    adminSession = AdminSessionState(isLoggedIn = false),
                    isAdmin = false,
                    appConfig = AppConfig(),
                    userUsageStats = UserUsageStats(usersCount = 10, activeNowCount = 2),
                    connectionStatus = ApiConnectionStatus(isConnected = true, latencyMs = 120),
                    savedCoAdmins = emptyList(),
                    onBack = {},
                    onLoginWithPasscode = { submittedPasscode = it },
                    onLogout = {},
                    onTogglePricesUnavailable = { _, _ -> },
                    onSelectStylePreset = {},
                    onPublishAppUpdate = { _, _, _, _ -> },
                    onTriggerRemotePriceUpdate = {},
                    onCreateCoAdmin = { _, _ -> },
                    onRevokeCoAdmin = {},
                    onRevokeAllCoAdmins = {},
                    onSaveConfig = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_passcode_input").performTextInput("123456")
        composeTestRule.onNodeWithTag("admin_login_button").performClick()
        assertEquals("123456", submittedPasscode)
    }

    @Test
    fun `admin screen primary session displays style presets, no-prices switch, and co-admin creator`() {
        var selectedPreset: AppStylePreset? = null
        var toggledUnavailable: Boolean? = null
        composeTestRule.setContent {
            AsaarLahzeyaTheme(stylePreset = AppStylePreset.ROYAL_NAVY.name) {
                AdminScreen(
                    adminSession = AdminSessionState(
                        isLoggedIn = true,
                        isPrimaryAdmin = true,
                        adminLabel = "المشرف الرئيسي"
                    ),
                    isAdmin = true,
                    appConfig = AppConfig(stylePreset = AppStylePreset.ROYAL_NAVY.name),
                    userUsageStats = UserUsageStats(usersCount = 25, activeNowCount = 6),
                    connectionStatus = ApiConnectionStatus(isConnected = true, latencyMs = 90),
                    savedCoAdmins = emptyList(),
                    onBack = {},
                    onLoginWithPasscode = {},
                    onLogout = {},
                    onTogglePricesUnavailable = { checked, _ -> toggledUnavailable = checked },
                    onSelectStylePreset = { selectedPreset = it },
                    onPublishAppUpdate = { _, _, _, _ -> },
                    onTriggerRemotePriceUpdate = {},
                    onCreateCoAdmin = { _, _ -> },
                    onRevokeCoAdmin = {},
                    onRevokeAllCoAdmins = {},
                    onSaveConfig = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("admin_no_prices_switch").performScrollTo().performClick()
        assertEquals(true, toggledUnavailable)

        composeTestRule.onNodeWithTag("style_preset_PEARL_LIGHT").performScrollTo().performClick()
        assertEquals(AppStylePreset.PEARL_LIGHT, selectedPreset)

        composeTestRule.onNodeWithTag("admin_remote_refresh_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("admin_create_coadmin_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `calculator screen renders breakdown and footer`() {
        val config = AppConfig()
        val snapshot = GoldPriceCalculator.calculateFromSpot(
            ounceUsd = 2650.0,
            usdToEgp = 50.0,
            ounceChangeUsd = 0.0,
            ounceChangePercent = 0.0,
            config = config,
            previous24kEgp = null,
            sourceName = "السوق المصري المباشر",
            sourceFetchTimeIso = "2026-11-29T10:00:00Z",
            fetchedAtMillis = 1_764_410_400_000L
        )

        composeTestRule.setContent {
            AsaarLahzeyaTheme {
                CalculatorScreen(snapshot = snapshot, appConfig = config)
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ملخص التسعيرة").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("footer_indicative_disclaimer").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("إدارة / خالد محمد شقوير").performScrollTo().assertIsDisplayed()
    }
}
