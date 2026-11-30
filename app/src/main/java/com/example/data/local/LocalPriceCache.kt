package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppConfig
import com.example.data.model.DataSourceType
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.data.model.PriceAlert
import com.example.data.model.PriceHistoryEntry
import com.example.data.model.SavedCoAdminEntry
import com.example.ui.theme.AppStylePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.priceCacheDataStore by preferencesDataStore(name = "gold_price_cache")

data class UserUsageStats(
    val usersCount: Long = 1L,
    val visitsCount: Long = 1L,
    val activeNowCount: Long = 1L
)

class LocalPriceCache(private val context: Context) {

    private object Keys {
        val OUNCE_USD = doublePreferencesKey("ounce_usd")
        val USD_TO_EGP = doublePreferencesKey("usd_to_egp")
        val OUNCE_EGP = doublePreferencesKey("ounce_egp")
        val GRAM_24_GLOBAL = doublePreferencesKey("gram_24_global")
        val GRAM_24 = doublePreferencesKey("gram_24")
        val GRAM_21 = doublePreferencesKey("gram_21")
        val GRAM_18 = doublePreferencesKey("gram_18")
        val GRAM_14 = doublePreferencesKey("gram_14")
        val POUND_21 = doublePreferencesKey("pound_21")
        val BUY_GRAM_24 = doublePreferencesKey("buy_gram_24")
        val BUY_GRAM_21 = doublePreferencesKey("buy_gram_21")
        val BUY_GRAM_18 = doublePreferencesKey("buy_gram_18")
        val BUY_GRAM_14 = doublePreferencesKey("buy_gram_14")
        val BUY_POUND_21 = doublePreferencesKey("buy_pound_21")
        val CHG_24 = doublePreferencesKey("chg_24")
        val CHG_PCT_24 = doublePreferencesKey("chg_pct_24")
        val OUNCE_CHG_USD = doublePreferencesKey("ounce_chg_usd")
        val OUNCE_CHG_PCT = doublePreferencesKey("ounce_chg_pct")
        val SOURCE_NAME = stringPreferencesKey("source_name")
        val SOURCE_ISO = stringPreferencesKey("source_iso")
        val FETCHED_AT_MS = longPreferencesKey("fetched_at_ms")
        val LAST_AUTO_BACKUP_MS = longPreferencesKey("last_auto_backup_ms")
        val CONFIG_JSON = stringPreferencesKey("app_config_json")
        val ALERTS_JSON = stringPreferencesKey("local_alerts_json")
        val HISTORY_JSON = stringPreferencesKey("local_history_json")
        val ACTIVE_USERS_COUNT = longPreferencesKey("active_users_count")
        val USER_VISIT_COUNT = longPreferencesKey("user_visit_count")
        val CURRENT_ACTIVE_COUNT = longPreferencesKey("current_active_count")
        val DEVICE_ID = stringPreferencesKey("device_uuid")
        val CLOUD_INSTALL_REGISTERED = booleanPreferencesKey("cloud_install_registered")
        val SAVED_CO_ADMINS_JSON = stringPreferencesKey("saved_co_admins_json")
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.priceCacheDataStore.data.map { it[Keys.DEVICE_ID] }.first()
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        context.priceCacheDataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_ID].isNullOrBlank()) {
                prefs[Keys.DEVICE_ID] = generated
            }
        }
        return context.priceCacheDataStore.data.map { it[Keys.DEVICE_ID] ?: generated }.first()
    }

    suspend fun isCloudInstallRegistered(): Boolean =
        context.priceCacheDataStore.data.map { it[Keys.CLOUD_INSTALL_REGISTERED] ?: false }.first()

    suspend fun markCloudInstallRegistered() {
        context.priceCacheDataStore.edit { it[Keys.CLOUD_INSTALL_REGISTERED] = true }
    }

    suspend fun saveSnapshot(snapshot: GoldMarketSnapshot) {
        context.priceCacheDataStore.edit { prefs ->
            prefs[Keys.OUNCE_USD] = snapshot.ounceUsd
            prefs[Keys.USD_TO_EGP] = snapshot.usdToEgp
            prefs[Keys.OUNCE_EGP] = snapshot.ounceEgp
            prefs[Keys.GRAM_24_GLOBAL] = snapshot.gram24kGlobal
            prefs[Keys.GRAM_24] = snapshot.gram24k
            prefs[Keys.GRAM_21] = snapshot.gram21k
            prefs[Keys.GRAM_18] = snapshot.gram18k
            prefs[Keys.GRAM_14] = snapshot.gram14k
            prefs[Keys.POUND_21] = snapshot.pound21k
            prefs[Keys.BUY_GRAM_24] = snapshot.buyGram24k
            prefs[Keys.BUY_GRAM_21] = snapshot.buyGram21k
            prefs[Keys.BUY_GRAM_18] = snapshot.buyGram18k
            prefs[Keys.BUY_GRAM_14] = snapshot.buyGram14k
            prefs[Keys.BUY_POUND_21] = snapshot.buyPound21k
            prefs[Keys.CHG_24] = snapshot.changeAmount24k
            prefs[Keys.CHG_PCT_24] = snapshot.changePercent24k
            prefs[Keys.OUNCE_CHG_USD] = snapshot.ounceChangeUsd
            prefs[Keys.OUNCE_CHG_PCT] = snapshot.ounceChangePercent
            prefs[Keys.SOURCE_NAME] = snapshot.sourceName
            prefs[Keys.SOURCE_ISO] = snapshot.sourceFetchTimeIso
            prefs[Keys.FETCHED_AT_MS] = snapshot.fetchedAtMillis
        }
    }

    suspend fun loadLastSnapshot(markAsStale: Boolean): GoldMarketSnapshot? {
        return context.priceCacheDataStore.data.map { prefs ->
            val gram24 = prefs[Keys.GRAM_24] ?: 0.0
            val ounceUsd = prefs[Keys.OUNCE_USD] ?: 0.0
            if (gram24 <= 0.0 || ounceUsd <= 0.0) return@map null
            GoldMarketSnapshot(
                ounceUsd = ounceUsd,
                usdToEgp = prefs[Keys.USD_TO_EGP] ?: 0.0,
                ounceEgp = prefs[Keys.OUNCE_EGP] ?: 0.0,
                gram24kGlobal = prefs[Keys.GRAM_24_GLOBAL] ?: gram24,
                gram24k = gram24,
                gram21k = prefs[Keys.GRAM_21] ?: 0.0,
                gram18k = prefs[Keys.GRAM_18] ?: 0.0,
                gram14k = prefs[Keys.GRAM_14] ?: 0.0,
                pound21k = prefs[Keys.POUND_21] ?: 0.0,
                changeAmount24k = prefs[Keys.CHG_24] ?: 0.0,
                changePercent24k = prefs[Keys.CHG_PCT_24] ?: 0.0,
                ounceChangeUsd = prefs[Keys.OUNCE_CHG_USD] ?: 0.0,
                ounceChangePercent = prefs[Keys.OUNCE_CHG_PCT] ?: 0.0,
                sourceName = prefs[Keys.SOURCE_NAME] ?: "بيانات محفوظة",
                sourceFetchTimeIso = prefs[Keys.SOURCE_ISO] ?: "",
                fetchedAtMillis = prefs[Keys.FETCHED_AT_MS] ?: 0L,
                isStale = markAsStale,
                localMarginApplied = false,
                buyGram24k = prefs[Keys.BUY_GRAM_24] ?: 0.0,
                buyGram21k = prefs[Keys.BUY_GRAM_21] ?: 0.0,
                buyGram18k = prefs[Keys.BUY_GRAM_18] ?: 0.0,
                buyGram14k = prefs[Keys.BUY_GRAM_14] ?: 0.0,
                buyPound21k = prefs[Keys.BUY_POUND_21] ?: 0.0
            )
        }.first()
    }

    fun observeConfig(): Flow<AppConfig> = context.priceCacheDataStore.data.map { prefs ->
        val raw = prefs[Keys.CONFIG_JSON] ?: return@map AppConfig()
        runCatching {
            val json = JSONObject(raw)
            val karatsArr = json.optJSONArray("visibleKarats")
            val karats = if (karatsArr != null && karatsArr.length() > 0) {
                (0 until karatsArr.length()).mapNotNull { karatsArr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else {
                KaratCode.defaultVisibleCodes
            }
            AppConfig(
                refreshIntervalSeconds = json.optLong("refreshIntervalSeconds", 30L).coerceIn(15L, 300L),
                dataSource = DataSourceType.fromRaw(json.optString("dataSource")).name,
                localMarginPercent = json.optDouble("localMarginPercent", 0.0),
                localMarginEgpPerGram = json.optDouble("localMarginEgpPerGram", 0.0),
                workmanshipPerGramEgp = json.optDouble("workmanshipPerGramEgp", 0.0),
                buySpreadEgp = json.optDouble("buySpreadEgp", 0.0),
                sellSpreadEgp = json.optDouble("sellSpreadEgp", 0.0),
                visibleKarats = karats,
                managementName = json.optString("managementName", AppConfig.DEFAULT_MANAGEMENT_NAME)
                    .ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME },
                autoBackupIntervalHours = json.optLong("autoBackupIntervalHours", 6L).coerceIn(1L, 168L),
                pricesUnavailable = json.optBoolean("pricesUnavailable", false),
                pricesUnavailableMessage = json.optString(
                    "pricesUnavailableMessage",
                    AppConfig.DEFAULT_UNAVAILABLE_MESSAGE
                ).ifBlank { AppConfig.DEFAULT_UNAVAILABLE_MESSAGE },
                stylePreset = AppStylePreset.fromRaw(json.optString("stylePreset")).name,
                latestAppVersion = json.optString("latestAppVersion", "1.0").ifBlank { "1.0" },
                appUpdateUrl = json.optString("appUpdateUrl", ""),
                appUpdateNotes = json.optString("appUpdateNotes", ""),
                forceAppUpdate = json.optBoolean("forceAppUpdate", false),
                remoteRefreshNonce = json.optLong("remoteRefreshNonce", 0L).coerceAtLeast(0L),
                coAdminEpoch = json.optLong("coAdminEpoch", 1L).coerceAtLeast(1L)
            )
        }.getOrDefault(AppConfig())
    }

    suspend fun saveConfig(config: AppConfig) {
        val json = JSONObject().apply {
            put("refreshIntervalSeconds", config.refreshIntervalSeconds)
            put("dataSource", config.dataSource)
            put("localMarginPercent", config.localMarginPercent)
            put("localMarginEgpPerGram", config.localMarginEgpPerGram)
            put("workmanshipPerGramEgp", config.workmanshipPerGramEgp)
            put("buySpreadEgp", config.buySpreadEgp)
            put("sellSpreadEgp", config.sellSpreadEgp)
            put("visibleKarats", JSONArray(config.visibleKarats))
            put("managementName", config.managementName)
            put("autoBackupIntervalHours", config.autoBackupIntervalHours)
            put("pricesUnavailable", config.pricesUnavailable)
            put("pricesUnavailableMessage", config.pricesUnavailableMessage)
            put("stylePreset", config.stylePreset)
            put("latestAppVersion", config.latestAppVersion)
            put("appUpdateUrl", config.appUpdateUrl)
            put("appUpdateNotes", config.appUpdateNotes)
            put("forceAppUpdate", config.forceAppUpdate)
            put("remoteRefreshNonce", config.remoteRefreshNonce)
            put("coAdminEpoch", config.coAdminEpoch)
        }
        context.priceCacheDataStore.edit { it[Keys.CONFIG_JSON] = json.toString() }
    }

    fun observeSavedCoAdmins(): Flow<List<SavedCoAdminEntry>> = context.priceCacheDataStore.data.map { prefs ->
        val raw = prefs[Keys.SAVED_CO_ADMINS_JSON] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val passHash = obj.optString("passHash")
                val label = obj.optString("label")
                if (passHash.isBlank() || label.isBlank()) return@mapNotNull null
                SavedCoAdminEntry(
                    passHash = passHash,
                    label = label,
                    epoch = obj.optLong("epoch", 1L)
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun addSavedCoAdmin(entry: SavedCoAdminEntry) {
        val existing = observeSavedCoAdmins().first().filterNot { it.passHash == entry.passHash }
        saveCoAdminsList(listOf(entry) + existing)
    }

    suspend fun removeSavedCoAdmin(passHash: String) {
        val updated = observeSavedCoAdmins().first().filterNot { it.passHash == passHash }
        saveCoAdminsList(updated)
    }

    suspend fun clearSavedCoAdmins() {
        saveCoAdminsList(emptyList())
    }

    private suspend fun saveCoAdminsList(list: List<SavedCoAdminEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("passHash", item.passHash)
                    put("label", item.label)
                    put("epoch", item.epoch)
                }
            )
        }
        context.priceCacheDataStore.edit { it[Keys.SAVED_CO_ADMINS_JSON] = arr.toString() }
    }

    fun observeAlerts(): Flow<List<PriceAlert>> = context.priceCacheDataStore.data.map { prefs ->
        val raw = prefs[Keys.ALERTS_JSON] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                PriceAlert(
                    id = obj.optString("id"),
                    userId = "local",
                    karatCode = obj.optString("karatCode", KaratCode.K21.code),
                    alertType = obj.optString("alertType"),
                    direction = obj.optString("direction"),
                    thresholdValue = obj.optDouble("thresholdValue", 0.0),
                    baselinePrice = obj.optDouble("baselinePrice", 0.0),
                    enabled = obj.optBoolean("enabled", true),
                    triggered = obj.optBoolean("triggered", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveAlerts(alerts: List<PriceAlert>) {
        val arr = JSONArray()
        alerts.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("karatCode", a.karatCode)
                    put("alertType", a.alertType)
                    put("direction", a.direction)
                    put("thresholdValue", a.thresholdValue)
                    put("baselinePrice", a.baselinePrice)
                    put("enabled", a.enabled)
                    put("triggered", a.triggered)
                }
            )
        }
        context.priceCacheDataStore.edit { it[Keys.ALERTS_JSON] = arr.toString() }
    }

    fun observeLocalHistory(): Flow<List<PriceHistoryEntry>> = context.priceCacheDataStore.data.map { prefs ->
        val raw = prefs[Keys.HISTORY_JSON] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                PriceHistoryEntry(
                    id = obj.optString("id"),
                    ounceUsd = obj.optDouble("ounceUsd", 0.0),
                    usdToEgp = obj.optDouble("usdToEgp", 0.0),
                    gram24k = obj.optDouble("gram24k", 0.0),
                    gram21k = obj.optDouble("gram21k", 0.0),
                    gram18k = obj.optDouble("gram18k", 0.0),
                    gram14k = obj.optDouble("gram14k", 0.0),
                    pound21k = obj.optDouble("pound21k", 0.0),
                    sourceName = obj.optString("sourceName"),
                    recordedAtMillis = obj.optLong("recordedAtMillis", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun appendLocalHistory(snapshot: GoldMarketSnapshot) {
        val current = observeLocalHistory().first().toMutableList()
        current.add(
            PriceHistoryEntry(
                id = "local_${snapshot.fetchedAtMillis}",
                ounceUsd = snapshot.ounceUsd,
                usdToEgp = snapshot.usdToEgp,
                gram24k = snapshot.gram24k,
                gram21k = snapshot.gram21k,
                gram18k = snapshot.gram18k,
                gram14k = snapshot.gram14k,
                pound21k = snapshot.pound21k,
                sourceName = snapshot.sourceName,
                recordedAtMillis = snapshot.fetchedAtMillis
            )
        )
        val trimmed = current.takeLast(120)
        val arr = JSONArray()
        trimmed.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("ounceUsd", e.ounceUsd)
                    put("usdToEgp", e.usdToEgp)
                    put("gram24k", e.gram24k)
                    put("gram21k", e.gram21k)
                    put("gram18k", e.gram18k)
                    put("gram14k", e.gram14k)
                    put("pound21k", e.pound21k)
                    put("sourceName", e.sourceName)
                    put("recordedAtMillis", e.recordedAtMillis)
                }
            )
        }
        context.priceCacheDataStore.edit { it[Keys.HISTORY_JSON] = arr.toString() }
    }

    suspend fun getLastAutoBackupMillis(): Long {
        return context.priceCacheDataStore.data.map { it[Keys.LAST_AUTO_BACKUP_MS] ?: 0L }.first()
    }

    suspend fun setLastAutoBackupMillis(millis: Long) {
        context.priceCacheDataStore.edit { it[Keys.LAST_AUTO_BACKUP_MS] = millis }
    }

    suspend fun recordAppLaunch(): UserUsageStats {
        var result = UserUsageStats()
        context.priceCacheDataStore.edit { prefs ->
            val currentUsers = (prefs[Keys.ACTIVE_USERS_COUNT] ?: 0L).coerceAtLeast(1L)
            val nextVisits = (prefs[Keys.USER_VISIT_COUNT] ?: 0L) + 1L
            val activeNow = (prefs[Keys.CURRENT_ACTIVE_COUNT] ?: 1L).coerceAtLeast(1L)
            prefs[Keys.ACTIVE_USERS_COUNT] = currentUsers
            prefs[Keys.USER_VISIT_COUNT] = nextVisits
            prefs[Keys.CURRENT_ACTIVE_COUNT] = activeNow
            result = UserUsageStats(
                usersCount = currentUsers,
                visitsCount = nextVisits,
                activeNowCount = activeNow
            )
        }
        return result
    }

    suspend fun updateCachedCloudStats(totalUsers: Long, activeUsers: Long) {
        context.priceCacheDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_USERS_COUNT] = totalUsers.coerceAtLeast(1L)
            prefs[Keys.CURRENT_ACTIVE_COUNT] = activeUsers.coerceAtLeast(0L)
        }
    }

    suspend fun setSessionActive(isActive: Boolean) {
        context.priceCacheDataStore.edit { prefs ->
            prefs[Keys.CURRENT_ACTIVE_COUNT] = if (isActive) {
                (prefs[Keys.CURRENT_ACTIVE_COUNT] ?: 0L).coerceAtLeast(1L)
            } else {
                0L
            }
        }
    }

    fun observeUserUsageStats(): Flow<UserUsageStats> = context.priceCacheDataStore.data.map { prefs ->
        UserUsageStats(
            usersCount = (prefs[Keys.ACTIVE_USERS_COUNT] ?: 1L).coerceAtLeast(1L),
            visitsCount = (prefs[Keys.USER_VISIT_COUNT] ?: 1L).coerceAtLeast(1L),
            activeNowCount = (prefs[Keys.CURRENT_ACTIVE_COUNT] ?: 1L).coerceAtLeast(0L)
        )
    }
}
