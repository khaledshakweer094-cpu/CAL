package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.calc.GoldPriceCalculator
import com.example.data.local.LocalPriceCache
import com.example.data.local.UserUsageStats
import com.example.data.model.AdminUser
import com.example.data.model.AlertDirection
import com.example.data.model.AlertType
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.AppConfig
import com.example.data.model.ChartPoint
import com.example.data.model.ChartTimeframe
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.data.model.PriceAlert
import com.example.data.model.PriceBackupDoc
import com.example.data.model.PriceHistoryEntry
import com.example.data.model.SavedCoAdminEntry
import com.example.data.remote.GoldMarketApiClient
import com.example.data.repository.GoldFirestoreRepository
import com.example.notifications.PriceAlertNotifier
import com.example.ui.theme.AppStylePreset
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class MarketUiState(
    val snapshot: GoldMarketSnapshot? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val secondsUntilRefresh: Int = 30,
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus(
        goldApiKeyConfigured = BuildConfig.GOLD_API_KEY.isNotBlank() &&
            !BuildConfig.GOLD_API_KEY.equals("MY_GOLD_API_KEY", ignoreCase = true)
    )
)

data class ChartUiState(
    val selectedKarat: KaratCode = KaratCode.K21,
    val selectedTimeframe: ChartTimeframe = ChartTimeframe.HOURS_24,
    val points: List<ChartPoint> = emptyList(),
    val highPrice: Double = 0.0,
    val lowPrice: Double = 0.0,
    val changePercent: Double = 0.0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val usingLocalFallback: Boolean = false
)

data class AdminSessionState(
    val isLoggedIn: Boolean = false,
    val isPrimaryAdmin: Boolean = false,
    val adminLabel: String = "",
    val tokenHash: String? = null,
    val isVerifying: Boolean = false,
    val errorMessage: String? = null
)

class GoldDashboardViewModel(
    private val currentUserId: String?,
    private val userEmail: String?,
    private val isEmailVerified: Boolean,
    private val repository: GoldFirestoreRepository,
    private val apiClient: GoldMarketApiClient,
    private val localCache: LocalPriceCache,
    private val notifier: PriceAlertNotifier
) : ViewModel() {

    companion object {
        private const val TAG = "GoldDashboardVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    private val isAuthenticated: Boolean = !currentUserId.isNullOrBlank()

    private val _adminSession = MutableStateFlow(AdminSessionState())
    val adminSession: StateFlow<AdminSessionState> = _adminSession.asStateFlow()

    // Real-time cloud AppConfig shared with every app user (with seamless local cache fallback)
    val appConfig: StateFlow<AppConfig> = repository.observeAppConfig()
        .onEach { cfg -> localCache.saveConfig(cfg) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Falling back to local cached config", fsError ?: error)
            emitAll(localCache.observeConfig())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AppConfig()
        )

    val isAdmin: StateFlow<Boolean> = if (!currentUserId.isNullOrBlank()) {
        combine(
            repository.observeIsAdmin(
                uid = currentUserId,
                email = userEmail,
                emailVerified = isEmailVerified
            ),
            _adminSession
        ) { googleAdmin, passcodeSession ->
            googleAdmin || passcodeSession.isLoggedIn
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = userEmail.equals(GoldFirestoreRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && isEmailVerified
        )
    } else {
        combine(_adminSession) { (session) -> session.isLoggedIn }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = false
            )
    }

    val savedCoAdmins: StateFlow<List<SavedCoAdminEntry>> = localCache.observeSavedCoAdmins()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val userAlerts: StateFlow<List<PriceAlert>> = if (!currentUserId.isNullOrBlank()) {
        repository.observeUserAlerts(currentUserId)
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing alerts", fsError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )
    } else {
        localCache.observeAlerts()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )
    }

    val userHistory: StateFlow<List<PriceHistoryEntry>> = if (!currentUserId.isNullOrBlank()) {
        repository.observeUserPriceHistory(currentUserId)
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing user history", fsError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )
    } else {
        localCache.observeLocalHistory()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyList()
            )
    }

    @Suppress("OPT_IN_USAGE")
    val priceBackups: StateFlow<List<PriceBackupDoc>> = isAdmin
        .flatMapLatest { admin ->
            if (!admin || currentUserId.isNullOrBlank()) flowOf(emptyList())
            else repository.observePriceBackups().catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                emit(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    @Suppress("OPT_IN_USAGE")
    val admins: StateFlow<List<AdminUser>> = isAdmin
        .flatMapLatest { admin ->
            if (!admin || currentUserId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeAdmins().catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                emit(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    private val _marketState = MutableStateFlow(MarketUiState())
    val marketState: StateFlow<MarketUiState> = _marketState.asStateFlow()

    private val _chartState = MutableStateFlow(ChartUiState())
    val chartState: StateFlow<ChartUiState> = _chartState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    val userUsageStats: StateFlow<UserUsageStats> = combine(
        localCache.observeUserUsageStats(),
        repository.observeAppStats().onEach { cloudStats ->
            if (cloudStats != null) {
                localCache.updateCachedCloudStats(
                    totalUsers = cloudStats.totalUsers,
                    activeUsers = cloudStats.activeUsers
                )
            }
        }
    ) { localStats, cloudStats ->
        if (cloudStats != null) {
            UserUsageStats(
                usersCount = cloudStats.totalUsers.coerceAtLeast(1L),
                visitsCount = localStats.visitsCount,
                activeNowCount = cloudStats.activeUsers.coerceAtLeast(0L)
            )
        } else {
            localStats
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UserUsageStats()
    )

    private var lastPersistedTickMs = 0L
    private var nextRefreshAtMs = 0L
    private var refreshJob: Job? = null
    private var lastSeenRemoteRefreshNonce: Long? = null

    init {
        viewModelScope.launch {
            localCache.recordAppLaunch()
            val cachedCfg = localCache.observeConfig().first()
            if (appConfig.value == AppConfig() && cachedCfg != AppConfig()) {
                // Local config warms cache while cloud stream initializes
                localCache.saveConfig(cachedCfg)
            }
        }
        viewModelScope.launch {
            val cached = localCache.loadLastSnapshot(markAsStale = true)
            if (cached != null) {
                _marketState.update {
                    it.copy(snapshot = cached, isLoading = false)
                }
            } else if (isAuthenticated) {
                repository.observeLatestPrice()
                    .catch { emit(null) }
                    .collect { cloudCached ->
                        if (cloudCached != null && _marketState.value.snapshot == null) {
                            _marketState.update {
                                it.copy(snapshot = cloudCached, isLoading = false)
                            }
                        }
                        return@collect
                    }
            }
        }

        // Auto-refresh loop synchronized with manual refreshes and Admin interval
        viewModelScope.launch {
            refreshLivePrices(manual = false)
            while (true) {
                val intervalSec = appConfig.value.refreshIntervalSeconds.toInt().coerceIn(15, 300)
                val intervalMs = intervalSec * 1000L
                val now = System.currentTimeMillis()
                if (nextRefreshAtMs <= 0L) {
                    nextRefreshAtMs = now + intervalMs
                } else if (nextRefreshAtMs - now > intervalMs) {
                    nextRefreshAtMs = now + intervalMs
                }

                val remaining = ((nextRefreshAtMs - now + 500L) / 1000L)
                    .toInt()
                    .coerceIn(0, intervalSec)
                _marketState.update { it.copy(secondsUntilRefresh = remaining) }

                if (now >= nextRefreshAtMs && refreshJob?.isActive != true) {
                    refreshLivePrices(manual = false)
                }
                delay(1000L)
            }
        }

        // React immediately to Admin remote changes (margin changes & remote price update triggers)
        viewModelScope.launch {
            var lastConfig: AppConfig? = null
            appConfig.collect { cfg ->
                val prevNonce = lastSeenRemoteRefreshNonce
                lastSeenRemoteRefreshNonce = cfg.remoteRefreshNonce
                if (prevNonce != null && cfg.remoteRefreshNonce > prevNonce) {
                    refreshLivePrices(manual = true)
                }

                val prevCfg = lastConfig
                lastConfig = cfg
                if (prevCfg == null || (
                        prevCfg.localMarginPercent == cfg.localMarginPercent &&
                        prevCfg.localMarginEgpPerGram == cfg.localMarginEgpPerGram
                    )
                ) {
                    return@collect
                }
                val current = _marketState.value.snapshot
                if (current != null && current.ounceUsd > 0.0 && current.usdToEgp > 0.0) {
                    val prevFactor = 1.0 + prevCfg.localMarginPercent / 100.0
                    val base24k = if (prevFactor != 0.0) {
                        (current.gram24k - prevCfg.localMarginEgpPerGram) / prevFactor
                    } else {
                        current.gram24kGlobal
                    }
                    val recalculated = GoldPriceCalculator.calculateFromEgyptMarket(
                        egyptGram24k = base24k.coerceAtLeast(1.0),
                        ounceUsd = current.ounceUsd,
                        usdToEgp = current.usdToEgp,
                        ounceChangeUsd = current.ounceChangeUsd,
                        ounceChangePercent = current.ounceChangePercent,
                        config = cfg,
                        previous24kEgp = null,
                        sourceName = current.sourceName,
                        sourceFetchTimeIso = current.sourceFetchTimeIso,
                        fetchedAtMillis = current.fetchedAtMillis,
                        buy24k = current.buyGram24k,
                        buy21k = current.buyGram21k,
                        buy18k = current.buyGram18k,
                        buy14k = current.buyGram14k,
                        buyPound21k = current.buyPound21k
                    ).copy(
                        changeAmount24k = current.changeAmount24k,
                        changePercent24k = current.changePercent24k,
                        isStale = current.isStale
                    )
                    _marketState.update { it.copy(snapshot = recalculated) }
                }
            }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun setAppActiveState(isActive: Boolean) {
        viewModelScope.launch {
            localCache.setSessionActive(isActive)
            val deviceId = localCache.getOrCreateDeviceId()
            withContext(NonCancellable) {
                repository.syncDeviceInstallAndPresence(deviceId, isActive)
                    .onSuccess { stats ->
                        localCache.markCloudInstallRegistered()
                        localCache.updateCachedCloudStats(
                            totalUsers = stats.totalUsers,
                            activeUsers = stats.activeUsers
                        )
                    }
            }
        }
    }

    fun loginAdminWithPasscode(rawPasscode: String) {
        viewModelScope.launch {
            _adminSession.update { it.copy(isVerifying = true, errorMessage = null) }
            val result = repository.verifyAdminPasscode(
                rawPasscode = rawPasscode,
                currentCoAdminEpoch = appConfig.value.coAdminEpoch
            )
            result.onSuccess { login ->
                _adminSession.value = AdminSessionState(
                    isLoggedIn = true,
                    isPrimaryAdmin = login.isPrimaryAdmin,
                    adminLabel = login.adminLabel,
                    tokenHash = login.tokenHash,
                    isVerifying = false,
                    errorMessage = null
                )
                _bannerMessage.value = "مرحباً بك في لوحة الإدارة (${login.adminLabel})"
            }.onFailure { err ->
                _adminSession.update {
                    it.copy(
                        isVerifying = false,
                        errorMessage = err.message ?: "كلمة المرور غير صحيحة"
                    )
                }
            }
        }
    }

    fun logoutAdmin() {
        _adminSession.value = AdminSessionState()
    }

    fun clearAdminLoginError() {
        _adminSession.update { it.copy(errorMessage = null) }
    }

    fun createCoAdmin(label: String, rawPasscode: String) {
        viewModelScope.launch {
            val session = _adminSession.value
            val primaryHash = session.tokenHash?.takeIf { session.isPrimaryAdmin }
            if (primaryHash == null) {
                _bannerMessage.value = "إضافة مشرف جديد متاحة للمشرف الرئيسي فقط"
                return@launch
            }
            val currentEpoch = appConfig.value.coAdminEpoch.coerceAtLeast(1L)
            repository.createCoAdminPasscode(
                label = label,
                rawPasscode = rawPasscode,
                epoch = currentEpoch,
                primaryAdminTokenHash = primaryHash
            ).onSuccess { newHash ->
                localCache.addSavedCoAdmin(
                    SavedCoAdminEntry(
                        passHash = newHash,
                        label = label.trim(),
                        epoch = currentEpoch
                    )
                )
                _bannerMessage.value = "تم إنشاء كلمة مرور للمشرف الإضافي (${label.trim()})"
            }.onFailure { err ->
                _bannerMessage.value = "تعذر إنشاء كلمة المرور: ${err.message}"
            }
        }
    }

    fun revokeCoAdmin(entry: SavedCoAdminEntry) {
        viewModelScope.launch {
            val session = _adminSession.value
            val primaryHash = session.tokenHash?.takeIf { session.isPrimaryAdmin }
            if (primaryHash == null) {
                _bannerMessage.value = "إلغاء المشرفين متاح للمشرف الرئيسي فقط"
                return@launch
            }
            repository.revokeCoAdminPasscode(entry.passHash, primaryHash)
                .onSuccess {
                    localCache.removeSavedCoAdmin(entry.passHash)
                    _bannerMessage.value = "تم إيقاف كلمة مرور ${entry.label}"
                }
                .onFailure { err ->
                    _bannerMessage.value = "تعذر الإيقاف: ${err.message}"
                }
        }
    }

    fun revokeAllCoAdmins() {
        val session = _adminSession.value
        if (!session.isPrimaryAdmin) {
            _bannerMessage.value = "هذا الإجراء متاح للمشرف الرئيسي فقط"
            return
        }
        viewModelScope.launch {
            val updated = appConfig.value.copy(coAdminEpoch = appConfig.value.coAdminEpoch + 1L)
            saveAdminConfigInternal(
                updatedConfig = updated,
                successMsg = "تم إيقاف جميع كلمات مرور المشرفين الإضافيين",
                refreshAfterSave = false
            )
            localCache.clearSavedCoAdmins()
        }
    }

    fun togglePricesUnavailable(unavailable: Boolean, message: String) {
        val cleanMsg = message.trim().ifBlank { AppConfig.DEFAULT_UNAVAILABLE_MESSAGE }.take(200)
        val updated = appConfig.value.copy(
            pricesUnavailable = unavailable,
            pricesUnavailableMessage = cleanMsg
        )
        viewModelScope.launch {
            saveAdminConfigInternal(
                updatedConfig = updated,
                successMsg = if (unavailable) {
                    "تم تفعيل شاشة «لا يوجد أسعار الآن» لكل المستخدمين"
                } else {
                    "تم إعادة عرض الأسعار المباشرة لكل المستخدمين"
                },
                refreshAfterSave = !unavailable
            )
        }
    }

    fun updateAppStylePreset(preset: AppStylePreset) {
        val updated = appConfig.value.copy(stylePreset = preset.name)
        viewModelScope.launch {
            saveAdminConfigInternal(
                updatedConfig = updated,
                successMsg = "تم تغيير استايل التطبيق إلى «${preset.arabicTitle}» لجميع المستخدمين",
                refreshAfterSave = false
            )
        }
    }

    fun publishAppUpdate(
        latestVersion: String,
        updateUrl: String,
        updateNotes: String,
        forceUpdate: Boolean
    ) {
        val cleanVer = latestVersion.trim().ifBlank { BuildConfig.VERSION_NAME }.take(30)
        val updated = appConfig.value.copy(
            latestAppVersion = cleanVer,
            appUpdateUrl = updateUrl.trim().take(300),
            appUpdateNotes = updateNotes.trim().take(400),
            forceAppUpdate = forceUpdate,
            remoteRefreshNonce = appConfig.value.remoteRefreshNonce + 1L
        )
        viewModelScope.launch {
            saveAdminConfigInternal(
                updatedConfig = updated,
                successMsg = "تم نشر تحديث التطبيق (الإصدار $cleanVer) لجميع المستخدمين",
                refreshAfterSave = true
            )
        }
    }

    fun triggerRemoteUpdateForAllUsers() {
        val updated = appConfig.value.copy(
            remoteRefreshNonce = appConfig.value.remoteRefreshNonce + 1L
        )
        viewModelScope.launch {
            saveAdminConfigInternal(
                updatedConfig = updated,
                successMsg = "تم إرسال أمر التحديث الفوري لجميع المستخدمين",
                refreshAfterSave = true
            )
        }
    }

    fun refreshLivePrices(manual: Boolean = true) {
        if (refreshJob?.isActive == true) {
            if (!manual) return
            refreshJob?.cancel()
        }
        refreshJob = viewModelScope.launch {
            val cfg = appConfig.value
            val intervalSec = cfg.refreshIntervalSeconds.toInt().coerceIn(15, 300)
            val prev24 = _marketState.value.snapshot?.takeIf { !it.isStale }?.gram24k
            _marketState.update {
                it.copy(
                    isRefreshing = true,
                    isLoading = it.snapshot == null,
                    errorMessage = if (manual) null else it.errorMessage
                )
            }

            val result = apiClient.fetchLiveMarket(
                preferredSource = cfg.dataSourceEnum(),
                goldApiKey = BuildConfig.GOLD_API_KEY,
                config = cfg,
                previous24kEgp = prev24
            )

            nextRefreshAtMs = System.currentTimeMillis() + intervalSec * 1000L

            result.onSuccess { success ->
                val snapshot = success.snapshot
                localCache.saveSnapshot(snapshot)

                _marketState.update {
                    it.copy(
                        snapshot = snapshot,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        secondsUntilRefresh = intervalSec,
                        connectionStatus = ApiConnectionStatus(
                            providerName = success.providerName,
                            isConnected = true,
                            latencyMs = success.latencyMs,
                            lastError = null,
                            lastSuccessTimeIso = snapshot.sourceFetchTimeIso,
                            goldApiKeyConfigured = BuildConfig.GOLD_API_KEY.isNotBlank() &&
                                !BuildConfig.GOLD_API_KEY.equals("MY_GOLD_API_KEY", ignoreCase = true)
                        )
                    )
                }

                evaluateAndFireAlerts(snapshot)

                val now = System.currentTimeMillis()
                if (now - lastPersistedTickMs >= 55_000L) {
                    lastPersistedTickMs = now
                    localCache.appendLocalHistory(snapshot)
                    if (!currentUserId.isNullOrBlank()) {
                        repository.recordUserPriceHistory(currentUserId, snapshot)
                        if (isAdmin.value) {
                            repository.saveLatestPrice(snapshot)
                            repository.recordAdminPriceHistory(snapshot)
                            maybeRunAutoBackup(snapshot, cfg)
                        }
                    }
                }

                if (_chartState.value.points.isEmpty()) {
                    loadChart()
                }
            }.onFailure { err ->
                val msg = err.message ?: "تعذر الاتصال بمصدر الأسعار"
                val fallback = localCache.loadLastSnapshot(markAsStale = true)
                _marketState.update { state ->
                    val staleSnapshot = (state.snapshot ?: fallback)?.copy(isStale = true)
                    state.copy(
                        snapshot = staleSnapshot,
                        isLoading = false,
                        isRefreshing = false,
                        secondsUntilRefresh = intervalSec,
                        errorMessage = msg,
                        connectionStatus = state.connectionStatus.copy(
                            isConnected = false,
                            lastError = msg
                        )
                    )
                }
            }
        }
    }

    private suspend fun evaluateAndFireAlerts(snapshot: GoldMarketSnapshot) {
        val triggered = GoldPriceCalculator.evaluateAlerts(snapshot, userAlerts.value)
        for (event in triggered) {
            notifier.notifyPriceAlert(
                notificationId = event.alert.id.hashCode(),
                title = "تنبيه أسعار لحظية",
                message = event.message
            )
            _bannerMessage.value = event.message
            if (!currentUserId.isNullOrBlank()) {
                repository.updateAlertState(
                    userId = currentUserId,
                    alertId = event.alert.id,
                    enabled = event.alert.enabled,
                    triggered = true
                )
            } else {
                val updated = userAlerts.value.map {
                    if (it.id == event.alert.id) it.copy(triggered = true) else it
                }
                localCache.saveAlerts(updated)
            }
        }
    }

    private suspend fun maybeRunAutoBackup(snapshot: GoldMarketSnapshot, cfg: AppConfig) {
        val lastAutoMs = localCache.getLastAutoBackupMillis()
        val intervalMs = cfg.autoBackupIntervalHours.coerceIn(1L, 168L) * 3600_000L
        val now = System.currentTimeMillis()
        if (now - lastAutoMs >= intervalMs) {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
            val res = repository.createPriceBackup(
                snapshot = snapshot,
                config = cfg,
                backupType = "AUTO",
                label = "نسخة تلقائية ($stamp)"
            )
            if (res.isSuccess) {
                localCache.setLastAutoBackupMillis(now)
            }
        }
    }

    fun selectChartKarat(karat: KaratCode) {
        _chartState.update { it.copy(selectedKarat = karat) }
        loadChart()
    }

    fun selectChartTimeframe(timeframe: ChartTimeframe) {
        _chartState.update { it.copy(selectedTimeframe = timeframe) }
        loadChart()
    }

    fun loadChart() {
        viewModelScope.launch {
            val state = _chartState.value
            val snap = _marketState.value.snapshot
            val usdToEgp = snap?.usdToEgp ?: 0.0
            val cfg = appConfig.value

            _chartState.update { it.copy(isLoading = true, errorMessage = null) }

            val localMultiplier = if (snap != null && snap.gram24kGlobal > 0.0 && snap.gram24k > 0.0) {
                (snap.gram24k / snap.gram24kGlobal).coerceIn(0.85, 1.40)
            } else {
                1.0
            }

            val remoteResult = if (usdToEgp > 0.0) {
                apiClient.fetchHistoricalChart(
                    timeframe = state.selectedTimeframe,
                    usdToEgp = usdToEgp,
                    karatCode = state.selectedKarat,
                    config = cfg,
                    localMarketMultiplier = localMultiplier
                )
            } else {
                Result.failure(IllegalStateException("بانتظار سعر الصرف لتحميل الرسم البياني"))
            }

            remoteResult.onSuccess { pts ->
                applyChartPoints(pts, usingFallback = false)
            }.onFailure { err ->
                val now = System.currentTimeMillis()
                val cutoff = now - state.selectedTimeframe.windowMillis
                val localPts = userHistory.value
                    .filter { it.recordedAtMillis >= cutoff }
                    .map { ChartPoint(it.recordedAtMillis, it.valueForKarat(state.selectedKarat)) }
                    .filter { it.value > 0.0 }

                if (localPts.size >= 2) {
                    applyChartPoints(localPts, usingFallback = true)
                } else {
                    _chartState.update {
                        it.copy(
                            points = emptyList(),
                            highPrice = 0.0,
                            lowPrice = 0.0,
                            changePercent = 0.0,
                            isLoading = false,
                            usingLocalFallback = false,
                            errorMessage = err.message ?: "لا تتوفر بيانات تاريخية حالياً"
                        )
                    }
                }
            }
        }
    }

    private fun applyChartPoints(points: List<ChartPoint>, usingFallback: Boolean) {
        val sorted = points.sortedBy { it.timestampMillis }
        val high = sorted.maxOfOrNull { it.value } ?: 0.0
        val low = sorted.minOfOrNull { it.value } ?: 0.0
        val first = sorted.firstOrNull()?.value ?: 0.0
        val last = sorted.lastOrNull()?.value ?: 0.0
        val pct = if (first > 0.0) ((last - first) / first) * 100.0 else 0.0
        _chartState.update {
            it.copy(
                points = sorted,
                highPrice = high,
                lowPrice = low,
                changePercent = pct,
                isLoading = false,
                errorMessage = null,
                usingLocalFallback = usingFallback
            )
        }
    }

    fun addAlert(
        karat: KaratCode,
        alertType: AlertType,
        direction: AlertDirection,
        thresholdValue: Double
    ) {
        viewModelScope.launch {
            val baseline = _marketState.value.snapshot?.priceForKarat(karat) ?: 0.0
            if (!currentUserId.isNullOrBlank()) {
                repository.addUserAlert(
                    userId = currentUserId,
                    karatCode = karat,
                    alertType = alertType,
                    direction = direction,
                    thresholdValue = thresholdValue,
                    baselinePrice = baseline
                ).onSuccess {
                    _bannerMessage.value = "تم حفظ التنبيه بنجاح"
                }.onFailure { err ->
                    _bannerMessage.value = err.message ?: "تعذر حفظ التنبيه"
                }
            } else {
                val newAlert = PriceAlert(
                    id = "local_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
                    userId = "local",
                    karatCode = karat.code,
                    alertType = alertType.name,
                    direction = direction.name,
                    thresholdValue = thresholdValue,
                    baselinePrice = baseline,
                    enabled = true,
                    triggered = false
                )
                localCache.saveAlerts(listOf(newAlert) + userAlerts.value)
                _bannerMessage.value = "تم حفظ التنبيه على الجهاز بنجاح"
            }
        }
    }

    fun toggleAlert(alert: PriceAlert, enabled: Boolean) {
        viewModelScope.launch {
            if (!currentUserId.isNullOrBlank()) {
                repository.updateAlertState(
                    userId = currentUserId,
                    alertId = alert.id,
                    enabled = enabled,
                    triggered = if (enabled) false else alert.triggered
                )
            } else {
                val updated = userAlerts.value.map {
                    if (it.id == alert.id) it.copy(enabled = enabled, triggered = if (enabled) false else it.triggered)
                    else it
                }
                localCache.saveAlerts(updated)
            }
        }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch {
            if (!currentUserId.isNullOrBlank()) {
                repository.deleteUserAlert(currentUserId, alertId)
            } else {
                localCache.saveAlerts(userAlerts.value.filterNot { it.id == alertId })
            }
        }
    }

    fun saveAdminConfig(updatedConfig: AppConfig) {
        viewModelScope.launch {
            saveAdminConfigInternal(
                updatedConfig = updatedConfig,
                successMsg = "تم حفظ إعدادات الإدارة ومزامنتها لجميع المستخدمين",
                refreshAfterSave = true
            )
        }
    }

    private suspend fun saveAdminConfigInternal(
        updatedConfig: AppConfig,
        successMsg: String,
        refreshAfterSave: Boolean
    ) {
        localCache.saveConfig(updatedConfig)
        val tokenHash = _adminSession.value.tokenHash
        if (!currentUserId.isNullOrBlank() || !tokenHash.isNullOrBlank()) {
            repository.saveAppConfig(updatedConfig, adminTokenHash = tokenHash)
                .onSuccess {
                    _bannerMessage.value = successMsg
                    if (refreshAfterSave) {
                        refreshLivePrices(manual = true)
                    }
                }
                .onFailure { err ->
                    _bannerMessage.value = "تعذر مزامنة الإعدادات سحابياً: ${err.message}"
                }
        } else {
            _bannerMessage.value = "يرجى تسجيل دخول الإدارة أولاً"
        }
    }

    fun createManualBackup(label: String) {
        viewModelScope.launch {
            val snap = _marketState.value.snapshot
            if (snap == null) {
                _bannerMessage.value = "لا توجد أسعار حالية لإنشاء نسخة احتياطية"
                return@launch
            }
            val cfg = appConfig.value
            val cleanLabel = label.ifBlank {
                "نسخة يدوية (${SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())})"
            }
            repository.createPriceBackup(snap, cfg, "MANUAL", cleanLabel)
                .onSuccess { _bannerMessage.value = "تم إنشاء النسخة الاحتياطية في السحابة" }
                .onFailure { err -> _bannerMessage.value = "فشل النسخ الاحتياطي: ${err.message}" }
        }
    }

    fun restoreFromBackup(backup: PriceBackupDoc) {
        viewModelScope.launch {
            val current = appConfig.value
            val restored = current.copy(
                refreshIntervalSeconds = backup.refreshIntervalSeconds,
                dataSource = backup.dataSource,
                localMarginPercent = backup.localMarginPercent,
                localMarginEgpPerGram = backup.localMarginEgpPerGram,
                workmanshipPerGramEgp = backup.workmanshipPerGramEgp,
                buySpreadEgp = backup.buySpreadEgp,
                sellSpreadEgp = backup.sellSpreadEgp,
                managementName = backup.managementName.ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME }
            )
            saveAdminConfigInternal(
                updatedConfig = restored,
                successMsg = "تمت استعادة الإعدادات من النسخة الاحتياطية",
                refreshAfterSave = true
            )
        }
    }

    fun addAdmin(uid: String, email: String) {
        viewModelScope.launch {
            repository.addAdminUser(uid, email)
                .onSuccess { _bannerMessage.value = "تمت إضافة المشرف بنجاح" }
                .onFailure { err -> _bannerMessage.value = "تعذر إضافة المشرف: ${err.message}" }
        }
    }

    fun removeAdmin(uid: String) {
        viewModelScope.launch {
            repository.removeAdminUser(uid)
                .onSuccess { _bannerMessage.value = "تمت إزالة المشرف" }
                .onFailure { err -> _bannerMessage.value = "تعذر الإزالة: ${err.message}" }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
