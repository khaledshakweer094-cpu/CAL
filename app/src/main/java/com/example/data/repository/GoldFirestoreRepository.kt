package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AdminPasscodeDoc
import com.example.data.model.AdminUser
import com.example.data.model.AlertDirection
import com.example.data.model.AlertType
import com.example.data.model.AppConfig
import com.example.data.model.AppStatsDoc
import com.example.data.model.DataSourceType
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.data.model.LatestPriceDoc
import com.example.data.model.PriceAlert
import com.example.data.model.PriceBackupDoc
import com.example.data.model.PriceHistoryEntry
import com.example.data.security.AdminPasscodeHasher
import com.example.data.security.SafeUrlValidator
import com.example.ui.theme.AppStylePreset
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class PasscodeLoginResult(
    val tokenHash: String,
    val isPrimaryAdmin: Boolean,
    val adminLabel: String
)

class GoldFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "khaledshakweer094@gmail.com"
        private const val COLLECTION_APP_CONFIG = "app_config"
        private const val COLLECTION_APP_STATS = "app_stats"
        private const val COLLECTION_DEVICE_PRESENCE = "device_presence"
        private const val COLLECTION_ADMIN_PASSCODES = "admin_passcodes"
        private const val COLLECTION_ADMIN_PROOF = "admin_auth_proof"
        private const val PROOF_DOC_ID = "latest"
        private const val COLLECTION_LATEST_PRICES = "latest_prices"
        private const val COLLECTION_PRICE_HISTORY = "price_history"
        private const val COLLECTION_PRICE_BACKUPS = "price_backups"
        private const val COLLECTION_ADMINS = "admins"
        private const val COLLECTION_USERS = "users"
        private const val SUBCOLLECTION_ALERTS = "alerts"
        private const val SUBCOLLECTION_USER_HISTORY = "price_history"
        private const val LATEST_PRICE_DOC_ID = "current"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("يجب تسجيل الدخول أولاً لإتمام العملية.")
    }

    fun observeAppConfig(): Flow<AppConfig> =
        db.collection(COLLECTION_APP_CONFIG).document(AppConfig.SETTINGS_DOC_ID)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    AppConfig()
                } else {
                    snapshot.toObject(
                        AppConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: AppConfig()
                }
            }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.GET, "$COLLECTION_APP_CONFIG/${AppConfig.SETTINGS_DOC_ID}")
                throw error
            }

    fun observeAppStats(): Flow<AppStatsDoc?> =
        db.collection(COLLECTION_APP_STATS).document(AppStatsDoc.GLOBAL_DOC_ID)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(
                        AppStatsDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.GET, "$COLLECTION_APP_STATS/${AppStatsDoc.GLOBAL_DOC_ID}")
                emit(null)
            }

    suspend fun syncDeviceInstallAndPresence(deviceId: String, isActive: Boolean): Result<AppStatsDoc> {
        val cleanId = deviceId.trim()
        val statsRef = db.collection(COLLECTION_APP_STATS).document(AppStatsDoc.GLOBAL_DOC_ID)
        val presenceRef = db.collection(COLLECTION_DEVICE_PRESENCE).document(cleanId)
        return try {
            require(cleanId.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$"))) { "معرف الجهاز غير صالح" }
            val resultDoc = db.runTransaction { tx ->
                val statsSnap = tx.get(statsRef)
                val presenceSnap = tx.get(presenceRef)

                val isNewInstall = !presenceSnap.exists()
                val wasActive = if (presenceSnap.exists()) {
                    presenceSnap.getBoolean("active") == true
                } else {
                    false
                }

                val currentTotal = (statsSnap.getLong("totalUsers") ?: 0L).coerceAtLeast(0L)
                val currentActive = (statsSnap.getLong("activeUsers") ?: 0L).coerceAtLeast(0L)

                val nextTotal = if (isNewInstall) currentTotal + 1L else currentTotal.coerceAtLeast(1L)
                val nextActive = when {
                    isActive && !wasActive -> currentActive + 1L
                    !isActive && wasActive -> (currentActive - 1L).coerceAtLeast(0L)
                    else -> currentActive
                }

                val presencePayload = mapOf(
                    "deviceId" to cleanId,
                    "registered" to true,
                    "active" to isActive,
                    "lastSeenAt" to FieldValue.serverTimestamp()
                )
                tx.set(presenceRef, presencePayload)

                val statsPayload = mapOf(
                    "totalUsers" to nextTotal,
                    "activeUsers" to nextActive,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(statsRef, statsPayload)

                AppStatsDoc(
                    id = AppStatsDoc.GLOBAL_DOC_ID,
                    totalUsers = nextTotal,
                    activeUsers = nextActive
                )
            }.await()
            Result.success(resultDoc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_APP_STATS/${AppStatsDoc.GLOBAL_DOC_ID}")
            Result.failure(e)
        }
    }

    suspend fun verifyAdminPasscode(rawPasscode: String, currentCoAdminEpoch: Long): Result<PasscodeLoginResult> {
        val clean = rawPasscode.trim()
        if (clean.length < 4) {
            return Result.failure(IllegalArgumentException("كلمة المرور قصيرة جداً"))
        }
        val hash = AdminPasscodeHasher.hashPasscode(clean)
        if (AdminPasscodeHasher.hashesEqual(hash, AdminPasscodeHasher.PRIMARY_ADMIN_HASH)) {
            return Result.success(
                PasscodeLoginResult(
                    tokenHash = hash,
                    isPrimaryAdmin = true,
                    adminLabel = "المشرف الرئيسي"
                )
            )
        }
        val path = "$COLLECTION_ADMIN_PASSCODES/$hash"
        return try {
            val snap = db.collection(COLLECTION_ADMIN_PASSCODES).document(hash).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("كلمة مرور المشرف غير صحيحة"))
            }
            val doc = snap.toObject(
                AdminPasscodeDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (doc == null || !doc.active || doc.epoch < currentCoAdminEpoch) {
                return Result.failure(IllegalArgumentException("تم إيقاف كلمة مرور المشرف هذه"))
            }
            Result.success(
                PasscodeLoginResult(
                    tokenHash = hash,
                    isPrimaryAdmin = false,
                    adminLabel = doc.label.ifBlank { "مشرف مساعد" }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createCoAdminPasscode(
        label: String,
        rawPasscode: String,
        epoch: Long,
        primaryAdminTokenHash: String
    ): Result<String> {
        val cleanLabel = label.trim().take(60)
        val cleanPass = rawPasscode.trim()
        if (cleanLabel.length < 2) {
            return Result.failure(IllegalArgumentException("أدخل اسم المشرف الإضافي"))
        }
        if (cleanPass.length < 4 || cleanPass.length > 64) {
            return Result.failure(IllegalArgumentException("كلمة المرور يجب أن تكون 4 أحرف على الأقل"))
        }
        val newHash = AdminPasscodeHasher.hashPasscode(cleanPass)
        if (newHash == AdminPasscodeHasher.PRIMARY_ADMIN_HASH) {
            return Result.failure(IllegalArgumentException("كلمة المرور مطابقة للمشرف الرئيسي بالفعل"))
        }
        val path = "$COLLECTION_ADMIN_PASSCODES/$newHash"
        return try {
            val batch = db.batch()
            if (auth.currentUser == null) {
                val proofRef = db.collection(COLLECTION_ADMIN_PROOF).document(PROOF_DOC_ID)
                batch.set(
                    proofRef,
                    mapOf(
                        "tokenHash" to primaryAdminTokenHash,
                        "nonce" to UUID.randomUUID().toString(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val passcodeRef = db.collection(COLLECTION_ADMIN_PASSCODES).document(newHash)
            batch.set(
                passcodeRef,
                mapOf(
                    "label" to cleanLabel,
                    "active" to true,
                    "epoch" to epoch.coerceAtLeast(1L),
                    "addedByLabel" to "المشرف الرئيسي",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newHash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeCoAdminPasscode(
        targetPassHash: String,
        primaryAdminTokenHash: String
    ): Result<Unit> {
        val path = "$COLLECTION_ADMIN_PASSCODES/$targetPassHash"
        return try {
            val batch = db.batch()
            if (auth.currentUser == null) {
                val proofRef = db.collection(COLLECTION_ADMIN_PROOF).document(PROOF_DOC_ID)
                batch.set(
                    proofRef,
                    mapOf(
                        "tokenHash" to primaryAdminTokenHash,
                        "nonce" to UUID.randomUUID().toString(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val passcodeRef = db.collection(COLLECTION_ADMIN_PASSCODES).document(targetPassHash)
            batch.update(passcodeRef, mapOf("active" to false))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeLatestPrice(): Flow<GoldMarketSnapshot?> = flow {
        val uid = requireUserId()
        val path = "$COLLECTION_LATEST_PRICES/$LATEST_PRICE_DOC_ID"
        emitAll(
            db.collection(COLLECTION_LATEST_PRICES).document(LATEST_PRICE_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        val doc = snapshot.toObject(
                            LatestPriceDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@map null
                        if (doc.gram24k <= 0.0 || doc.ounceUsd <= 0.0) return@map null
                        GoldMarketSnapshot(
                            ounceUsd = doc.ounceUsd,
                            usdToEgp = doc.usdToEgp,
                            ounceEgp = doc.ounceEgp,
                            gram24kGlobal = doc.gram24kGlobal,
                            gram24k = doc.gram24k,
                            gram21k = doc.gram21k,
                            gram18k = doc.gram18k,
                            gram14k = doc.gram14k,
                            pound21k = doc.pound21k,
                            changeAmount24k = doc.changeAmount24k,
                            changePercent24k = doc.changePercent24k,
                            ounceChangeUsd = doc.ounceChangeUsd,
                            ounceChangePercent = doc.ounceChangePercent,
                            sourceName = doc.sourceName,
                            sourceFetchTimeIso = doc.sourceFetchTimeIso,
                            fetchedAtMillis = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                            isStale = true,
                            localMarginApplied = doc.gram24k != doc.gram24kGlobal
                        )
                    }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeIsAdmin(uid: String, email: String?, emailVerified: Boolean): Flow<Boolean> {
        if (uid.isBlank()) return flowOf(false)
        if (email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && emailVerified) {
            return flowOf(true)
        }
        val path = "$COLLECTION_ADMINS/$uid"
        return db.collection(COLLECTION_ADMINS).document(uid)
            .snapshots()
            .map { it.exists() }
            .catch { error ->
                val fsError = unwrapFirestoreError(error)
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsError ?: error, OperationType.GET, path)
                }
                emit(false)
            }
    }

    fun observeUserAlerts(userId: String): Flow<List<PriceAlert>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "جلسة المستخدم غير متطابقة" }
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERTS"
        emitAll(
            db.collection(COLLECTION_USERS).document(userId)
                .collection(SUBCOLLECTION_ALERTS)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PriceAlert::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserPriceHistory(userId: String): Flow<List<PriceHistoryEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "جلسة المستخدم غير متطابقة" }
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_USER_HISTORY"
        emitAll(
            db.collection(COLLECTION_USERS).document(userId)
                .collection(SUBCOLLECTION_USER_HISTORY)
                .orderBy("recordedAtMillis", Query.Direction.DESCENDING)
                .limit(250)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PriceHistoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.recordedAtMillis }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePriceBackups(): Flow<List<PriceBackupDoc>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_PRICE_BACKUPS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PriceBackupDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, COLLECTION_PRICE_BACKUPS)
                    }
                    throw error
                }
        )
    }

    fun observeAdmins(): Flow<List<AdminUser>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_ADMINS)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AdminUser::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, COLLECTION_ADMINS)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAppConfig(
        config: AppConfig,
        adminTokenHash: String? = null
    ): Result<Unit> {
        val path = "$COLLECTION_APP_CONFIG/${AppConfig.SETTINGS_DOC_ID}"
        return try {
            val signedInUid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            require(signedInUid != null || !adminTokenHash.isNullOrBlank()) {
                "يرجى تسجيل دخول الإدارة أولاً لحفظ الإعدادات"
            }

            val safeInterval = config.refreshIntervalSeconds.coerceIn(15L, 300L)
            val safeSource = DataSourceType.fromRaw(config.dataSource).name
            val safeMarginPct = config.localMarginPercent.coerceIn(-20.0, 50.0)
            val safeMarginEgp = config.localMarginEgpPerGram.coerceIn(-2000.0, 5000.0)
            val safeWorkmanship = config.workmanshipPerGramEgp.coerceIn(0.0, 2000.0)
            val safeBuySpread = config.buySpreadEgp.coerceIn(0.0, 1000.0)
            val safeSellSpread = config.sellSpreadEgp.coerceIn(0.0, 1000.0)
            val allowedCodes = KaratCode.defaultVisibleCodes.toSet()
            val safeKarats = config.visibleKarats.filter { it in allowedCodes }.distinct().take(6)
            val safeName = config.managementName.trim().ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME }.take(100)
            val safeBackupHours = config.autoBackupIntervalHours.coerceIn(1L, 168L)
            val safeUnavailableMsg = config.pricesUnavailableMessage.trim()
                .ifBlank { AppConfig.DEFAULT_UNAVAILABLE_MESSAGE }.take(200)
            val safeStyle = AppStylePreset.fromRaw(config.stylePreset).name
            val safeVersion = config.latestAppVersion.trim().ifBlank { "1.0" }.take(30)
            val safeUpdateUrl = config.appUpdateUrl.trim().take(300)
            require(safeUpdateUrl.isEmpty() || SafeUrlValidator.isSafeHttpsUrl(safeUpdateUrl)) {
                "رابط التحديث يجب أن يبدأ بـ https:// ويكون لنطاق موثوق"
            }
            val safeUpdateNotes = config.appUpdateNotes.trim().take(400)

            val payload = mapOf(
                "refreshIntervalSeconds" to safeInterval,
                "dataSource" to safeSource,
                "localMarginPercent" to safeMarginPct,
                "localMarginEgpPerGram" to safeMarginEgp,
                "workmanshipPerGramEgp" to safeWorkmanship,
                "buySpreadEgp" to safeBuySpread,
                "sellSpreadEgp" to safeSellSpread,
                "visibleKarats" to safeKarats,
                "managementName" to safeName,
                "autoBackupIntervalHours" to safeBackupHours,
                "pricesUnavailable" to config.pricesUnavailable,
                "pricesUnavailableMessage" to safeUnavailableMsg,
                "stylePreset" to safeStyle,
                "latestAppVersion" to safeVersion,
                "appUpdateUrl" to safeUpdateUrl,
                "appUpdateNotes" to safeUpdateNotes,
                "forceAppUpdate" to config.forceAppUpdate,
                "remoteRefreshNonce" to config.remoteRefreshNonce.coerceAtLeast(0L),
                "coAdminEpoch" to config.coAdminEpoch.coerceAtLeast(1L),
                "updatedBy" to (signedInUid ?: "admin_passcode"),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            if (signedInUid == null && !adminTokenHash.isNullOrBlank()) {
                val proofRef = db.collection(COLLECTION_ADMIN_PROOF).document(PROOF_DOC_ID)
                batch.set(
                    proofRef,
                    mapOf(
                        "tokenHash" to adminTokenHash,
                        "nonce" to UUID.randomUUID().toString(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val configRef = db.collection(COLLECTION_APP_CONFIG).document(AppConfig.SETTINGS_DOC_ID)
            batch.set(configRef, payload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveLatestPrice(snapshot: GoldMarketSnapshot): Result<Unit> {
        val path = "$COLLECTION_LATEST_PRICES/$LATEST_PRICE_DOC_ID"
        return try {
            val uid = requireUserId()
            require(snapshot.ounceUsd > 0.0 && snapshot.usdToEgp > 0.0 && snapshot.gram24k > 0.0) {
                "الأسعار يجب أن تكون موجبة"
            }
            val payload = mapOf(
                "ounceUsd" to snapshot.ounceUsd,
                "usdToEgp" to snapshot.usdToEgp,
                "ounceEgp" to snapshot.ounceEgp,
                "gram24kGlobal" to snapshot.gram24kGlobal,
                "gram24k" to snapshot.gram24k,
                "gram21k" to snapshot.gram21k,
                "gram18k" to snapshot.gram18k,
                "gram14k" to snapshot.gram14k,
                "pound21k" to snapshot.pound21k,
                "changeAmount24k" to snapshot.changeAmount24k,
                "changePercent24k" to snapshot.changePercent24k,
                "ounceChangeUsd" to snapshot.ounceChangeUsd,
                "ounceChangePercent" to snapshot.ounceChangePercent,
                "sourceName" to snapshot.sourceName.ifBlank { "Live Feed" }.take(100),
                "sourceFetchTimeIso" to snapshot.sourceFetchTimeIso.ifBlank { "live" }.take(60),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_LATEST_PRICES).document(LATEST_PRICE_DOC_ID)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordAdminPriceHistory(snapshot: GoldMarketSnapshot): Result<Unit> {
        val entryId = "tick_${snapshot.fetchedAtMillis}_${UUID.randomUUID().toString().take(6)}"
        val path = "$COLLECTION_PRICE_HISTORY/$entryId"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "ounceUsd" to snapshot.ounceUsd,
                "usdToEgp" to snapshot.usdToEgp,
                "gram24k" to snapshot.gram24k,
                "gram21k" to snapshot.gram21k,
                "gram18k" to snapshot.gram18k,
                "gram14k" to snapshot.gram14k,
                "pound21k" to snapshot.pound21k,
                "sourceName" to snapshot.sourceName.ifBlank { "Live Feed" }.take(100),
                "recordedAtMillis" to snapshot.fetchedAtMillis.coerceAtLeast(1L),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_PRICE_HISTORY).document(entryId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordUserPriceHistory(userId: String, snapshot: GoldMarketSnapshot): Result<Unit> {
        val entryId = "tick_${snapshot.fetchedAtMillis}_${UUID.randomUUID().toString().take(6)}"
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_USER_HISTORY/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "جلسة المستخدم غير متطابقة" }
            val payload = mapOf(
                "userId" to userId,
                "ounceUsd" to snapshot.ounceUsd,
                "usdToEgp" to snapshot.usdToEgp,
                "gram24k" to snapshot.gram24k,
                "gram21k" to snapshot.gram21k,
                "gram18k" to snapshot.gram18k,
                "gram14k" to snapshot.gram14k,
                "pound21k" to snapshot.pound21k,
                "sourceName" to snapshot.sourceName.ifBlank { "Live Feed" }.take(100),
                "recordedAtMillis" to snapshot.fetchedAtMillis.coerceAtLeast(1L),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_USERS).document(userId)
                .collection(SUBCOLLECTION_USER_HISTORY).document(entryId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createPriceBackup(
        snapshot: GoldMarketSnapshot,
        config: AppConfig,
        backupType: String,
        label: String
    ): Result<Unit> {
        val backupId = "bak_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val path = "$COLLECTION_PRICE_BACKUPS/$backupId"
        return try {
            val uid = requireUserId()
            val safeType = if (backupType == "MANUAL") "MANUAL" else "AUTO"
            val payload = mapOf(
                "label" to label.trim().ifBlank { "نسخة احتياطية" }.take(100),
                "backupType" to safeType,
                "ounceUsd" to snapshot.ounceUsd,
                "usdToEgp" to snapshot.usdToEgp,
                "gram24k" to snapshot.gram24k,
                "gram21k" to snapshot.gram21k,
                "gram18k" to snapshot.gram18k,
                "gram14k" to snapshot.gram14k,
                "pound21k" to snapshot.pound21k,
                "refreshIntervalSeconds" to config.refreshIntervalSeconds.coerceIn(15L, 300L),
                "dataSource" to DataSourceType.fromRaw(config.dataSource).name,
                "localMarginPercent" to config.localMarginPercent,
                "localMarginEgpPerGram" to config.localMarginEgpPerGram,
                "workmanshipPerGramEgp" to config.workmanshipPerGramEgp.coerceAtLeast(0.0),
                "buySpreadEgp" to config.buySpreadEgp.coerceAtLeast(0.0),
                "sellSpreadEgp" to config.sellSpreadEgp.coerceAtLeast(0.0),
                "managementName" to config.managementName.trim().ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME }.take(100),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_PRICE_BACKUPS).document(backupId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addUserAlert(
        userId: String,
        karatCode: KaratCode,
        alertType: AlertType,
        direction: AlertDirection,
        thresholdValue: Double,
        baselinePrice: Double
    ): Result<Unit> {
        val alertId = "alert_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERTS/$alertId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "جلسة المستخدم غير متطابقة" }
            require(thresholdValue > 0.0) { "القيمة المستهدفة يجب أن تكون أكبر من صفر" }

            val payload = mapOf(
                "userId" to userId,
                "karatCode" to karatCode.code,
                "alertType" to alertType.name,
                "direction" to direction.name,
                "thresholdValue" to thresholdValue,
                "baselinePrice" to baselinePrice.coerceAtLeast(0.0),
                "enabled" to true,
                "triggered" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_USERS).document(userId)
                .collection(SUBCOLLECTION_ALERTS).document(alertId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAlertState(
        userId: String,
        alertId: String,
        enabled: Boolean,
        triggered: Boolean
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERTS/$alertId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "جلسة المستخدم غير متطابقة" }
            require(alertId.isNotBlank()) { "معرف التنبيه غير صالح" }
            db.collection(COLLECTION_USERS).document(userId)
                .collection(SUBCOLLECTION_ALERTS).document(alertId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "triggered" to triggered,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAlert(userId: String, alertId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUBCOLLECTION_ALERTS/$alertId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "جلسة المستخدم غير متطابقة" }
            require(alertId.isNotBlank()) { "معرف التنبيه غير صالح" }
            db.collection(COLLECTION_USERS).document(userId)
                .collection(SUBCOLLECTION_ALERTS).document(alertId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addAdminUser(targetUid: String, targetEmail: String): Result<Unit> {
        val cleanUid = targetUid.trim()
        val path = "$COLLECTION_ADMINS/$cleanUid"
        return try {
            val uid = requireUserId()
            require(cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                "معرف UID غير صالح"
            }
            val cleanEmail = targetEmail.trim().take(120)
            require(cleanEmail.length >= 3) { "البريد الإلكتروني غير صالح" }

            val payload = mapOf(
                "uid" to cleanUid,
                "email" to cleanEmail,
                "addedBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_ADMINS).document(cleanUid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeAdminUser(targetUid: String): Result<Unit> {
        val cleanUid = targetUid.trim()
        val path = "$COLLECTION_ADMINS/$cleanUid"
        return try {
            requireUserId()
            require(cleanUid.isNotBlank()) { "معرف UID مطلوب" }
            db.collection(COLLECTION_ADMINS).document(cleanUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
