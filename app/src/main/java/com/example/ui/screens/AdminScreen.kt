package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.UserUsageStats
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.AppConfig
import com.example.data.model.DataSourceType
import com.example.data.model.KaratCode
import com.example.data.model.SavedCoAdminEntry
import com.example.data.security.SafeUrlValidator
import com.example.ui.components.ManagementFooter
import com.example.ui.theme.AppStylePreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppSemanticColors
import com.example.ui.viewmodel.AdminSessionState

@Composable
fun AdminScreen(
    adminSession: AdminSessionState,
    isAdmin: Boolean,
    appConfig: AppConfig,
    userUsageStats: UserUsageStats,
    connectionStatus: ApiConnectionStatus,
    savedCoAdmins: List<SavedCoAdminEntry>,
    onBack: () -> Unit,
    onLoginWithPasscode: (String) -> Unit,
    onLogout: () -> Unit,
    onTogglePricesUnavailable: (Boolean, String) -> Unit,
    onSelectStylePreset: (AppStylePreset) -> Unit,
    onPublishAppUpdate: (String, String, String, Boolean) -> Unit,
    onTriggerRemotePriceUpdate: () -> Unit,
    onCreateCoAdmin: (String, String) -> Unit,
    onRevokeCoAdmin: (SavedCoAdminEntry) -> Unit,
    onRevokeAllCoAdmins: () -> Unit,
    onSaveConfig: (AppConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    var passcodeInput by remember { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }

    var unavailableMessageText by remember { mutableStateOf(appConfig.pricesUnavailableMessage) }
    var updateVersionText by remember { mutableStateOf(appConfig.latestAppVersion) }
    var updateUrlText by remember { mutableStateOf(appConfig.appUpdateUrl) }
    var updateNotesText by remember { mutableStateOf(appConfig.appUpdateNotes) }
    var forceUpdateToggle by remember { mutableStateOf(appConfig.forceAppUpdate) }

    var newCoAdminLabel by remember { mutableStateOf("") }
    var newCoAdminPasscode by remember { mutableStateOf("") }
    var showCoAdminPass by remember { mutableStateOf(false) }

    var refreshSecondsText by remember { mutableStateOf(appConfig.refreshIntervalSeconds.toString()) }
    var selectedSource by remember { mutableStateOf(appConfig.dataSourceEnum()) }
    var localMarginPctText by remember { mutableStateOf(appConfig.localMarginPercent.toString()) }
    var localMarginEgpText by remember { mutableStateOf(appConfig.localMarginEgpPerGram.toString()) }
    var workmanshipText by remember { mutableStateOf(appConfig.workmanshipPerGramEgp.toString()) }
    var buySpreadText by remember { mutableStateOf(appConfig.buySpreadEgp.toString()) }
    var sellSpreadText by remember { mutableStateOf(appConfig.sellSpreadEgp.toString()) }
    var managementNameText by remember { mutableStateOf(appConfig.managementName) }
    var visibleKarats by remember { mutableStateOf(appConfig.visibleKarats.toSet()) }

    LaunchedEffect(appConfig) {
        unavailableMessageText = appConfig.pricesUnavailableMessage
        updateVersionText = appConfig.latestAppVersion
        updateUrlText = appConfig.appUpdateUrl
        updateNotesText = appConfig.appUpdateNotes
        forceUpdateToggle = appConfig.forceAppUpdate
        refreshSecondsText = appConfig.refreshIntervalSeconds.toString()
        selectedSource = appConfig.dataSourceEnum()
        localMarginPctText = appConfig.localMarginPercent.toString()
        localMarginEgpText = appConfig.localMarginEgpPerGram.toString()
        workmanshipText = appConfig.workmanshipPerGramEgp.toString()
        buySpreadText = appConfig.buySpreadEgp.toString()
        sellSpreadText = appConfig.sellSpreadEgp.toString()
        managementNameText = appConfig.managementName
        visibleKarats = appConfig.visibleKarats.toSet()
    }

    val hasAdminAccess = isAdmin || adminSession.isLoggedIn

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "العودة للأسعار",
                            tint = colors.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = colors.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "لوحة تحكم الإدارة",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (hasAdminAccess) {
                                "متصل: ${adminSession.adminLabel.ifBlank { "مشرف" }}"
                            } else {
                                "دخول بكلمة مرور الإدارة"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondary
                        )
                    }
                }

                if (hasAdminAccess) {
                    OutlinedButton(
                        onClick = {
                            passcodeInput = ""
                            onLogout()
                        },
                        border = BorderStroke(1.dp, semantic.bearish.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("admin_logout_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "تسجيل الخروج",
                            tint = semantic.bearish
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("خروج", color = semantic.bearish)
                    }
                }
            }

            if (!hasAdminAccess) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Filled.Lock, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تسجيل دخول المشرف",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "أدخل كلمة مرور الإدارة الرئيسية أو كلمة مرور أحد المشرفين الإضافيين للتحكم في الأسعار والستايل والتحديثات.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondary
                        )
                        OutlinedTextField(
                            value = passcodeInput,
                            onValueChange = { passcodeInput = it },
                            label = { Text("كلمة مرور الإدارة") },
                            singleLine = true,
                            visualTransformation = if (showPasscode) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            trailingIcon = {
                                IconButton(onClick = { showPasscode = !showPasscode }) {
                                    Icon(
                                        imageVector = if (showPasscode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showPasscode) "إخفاء كلمة المرور" else "إظهار كلمة المرور",
                                        tint = colors.secondary
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_passcode_input")
                        )
                        if (!adminSession.errorMessage.isNullOrBlank()) {
                            Text(
                                text = adminSession.errorMessage,
                                color = semantic.bearish,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            onClick = { onLoginWithPasscode(passcodeInput) },
                            enabled = passcodeInput.isNotBlank() && !adminSession.isVerifying,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = semantic.onAccentButton
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_login_button")
                        ) {
                            if (adminSession.isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = semantic.onAccentButton,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(imageVector = Icons.Filled.Key, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("دخول لوحة الإدارة", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                // Live user & connection status overview
                ApiAndUsersOverviewCard(
                    connectionStatus = connectionStatus,
                    stats = userUsageStats
                )

                // 1. Toggle "لا يوجد أسعار الآن" screen for all users
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(
                        1.dp,
                        if (appConfig.pricesUnavailable) semantic.warning else colors.primary.copy(alpha = 0.45f)
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PauseCircleOutline,
                                    contentDescription = null,
                                    tint = if (appConfig.pricesUnavailable) semantic.warning else colors.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "إظهار شاشة «لا يوجد أسعار الآن»",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (appConfig.pricesUnavailable) "مفعّلة حالياً عند جميع المستخدمين" else "الأسعار المباشرة ظاهرة للجميع",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (appConfig.pricesUnavailable) semantic.warning else semantic.bullish
                                    )
                                }
                            }
                            Switch(
                                checked = appConfig.pricesUnavailable,
                                onCheckedChange = { checked ->
                                    onTogglePricesUnavailable(checked, unavailableMessageText)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = semantic.onAccentButton,
                                    checkedTrackColor = colors.primary
                                ),
                                modifier = Modifier.testTag("admin_no_prices_switch")
                            )
                        }

                        OutlinedTextField(
                            value = unavailableMessageText,
                            onValueChange = { unavailableMessageText = it },
                            label = { Text("رسالة شاشة التوقف الظاهرة للمستخدمين") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = {
                                onTogglePricesUnavailable(appConfig.pricesUnavailable, unavailableMessageText)
                            },
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تحديث نص الرسالة وحالتها", color = colors.onPrimaryContainer)
                        }
                    }
                }

                // 2. Live App Style Selector (instant across all users)
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.outline),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Filled.Palette, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "تغيير استايل التطبيق (يظهر فوراً للجميع)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "اختر المظهر المناسب وسيتم تطبيقه مباشرة على كل الأجهزة المفتوحة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondary
                                )
                            }
                        }

                        val activePreset = AppStylePreset.fromRaw(appConfig.stylePreset)
                        AppStylePreset.entries.forEach { preset ->
                            val selected = preset == activePreset
                            Surface(
                                color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) colors.primary else colors.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectStylePreset(preset) }
                                    .testTag("style_preset_${preset.name}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(preset.previewSurface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(preset.previewPrimary)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = preset.arabicTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = preset.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "الاستايل الحالي",
                                            tint = colors.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Remote App & Price Updates Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.outline),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Filled.SystemUpdate, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "تحديث التطبيق والأسعار عن بُعد",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = onTriggerRemotePriceUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = semantic.onAccentButton
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_remote_refresh_button")
                        ) {
                            Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("تحديث الأسعار لدى جميع المستخدمين الآن", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))

                        Text(
                            text = "نشر تحديث إصدار جديد للتطبيق (الإصدار المثبت حالياً: ${BuildConfig.VERSION_NAME})",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondary
                        )

                        OutlinedTextField(
                            value = updateVersionText,
                            onValueChange = { updateVersionText = it },
                            label = { Text("رقم الإصدار الجديد (مثال: 1.1)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val updateUrlTrimmed = updateUrlText.trim()
                        val updateUrlInvalid = updateUrlTrimmed.isNotEmpty() && !SafeUrlValidator.isSafeHttpsUrl(updateUrlTrimmed)
                        OutlinedTextField(
                            value = updateUrlText,
                            onValueChange = { updateUrlText = it },
                            label = { Text("رابط تحميل التحديث الآمن https:// (اختياري)") },
                            isError = updateUrlInvalid,
                            supportingText = if (updateUrlInvalid) {
                                { Text("يجب أن يبدأ الرابط بـ https:// ولنطاق موثوق", color = semantic.bearish) }
                            } else null,
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = updateNotesText,
                            onValueChange = { updateNotesText = it },
                            label = { Text("ملاحظات التحديث للمستخدمين") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تمييز التحديث كمطلوب للجميع", color = colors.secondary)
                            Switch(
                                checked = forceUpdateToggle,
                                onCheckedChange = { forceUpdateToggle = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = semantic.onAccentButton,
                                    checkedTrackColor = colors.primary
                                )
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                onPublishAppUpdate(
                                    updateVersionText,
                                    updateUrlText,
                                    updateNotesText,
                                    forceUpdateToggle
                                )
                            },
                            enabled = !updateUrlInvalid,
                            border = BorderStroke(1.dp, colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("admin_publish_update_button")
                        ) {
                            Icon(imageVector = Icons.Filled.SystemUpdate, contentDescription = null, tint = colors.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("نشر إشعار تحديث التطبيق", color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 4. Co-Admin Passcodes Management (Primary Admin only)
                if (adminSession.isPrimaryAdmin) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f)),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Filled.PersonAdd, contentDescription = null, tint = colors.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "كلمات مرور المشرفين الإضافيين",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "أنشئ كلمة مرور لمشرف آخر للدخول معك إلى لوحة الإدارة",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.secondary
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = newCoAdminLabel,
                                onValueChange = { newCoAdminLabel = it },
                                label = { Text("اسم المشرف الإضافي (مثال: أحمد - الفرع)") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.primary,
                                    unfocusedBorderColor = colors.outline,
                                    focusedTextColor = colors.onSurface,
                                    unfocusedTextColor = colors.onSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_coadmin_label_input")
                            )

                            OutlinedTextField(
                                value = newCoAdminPasscode,
                                onValueChange = { newCoAdminPasscode = it },
                                label = { Text("كلمة مرور المشرف الجديد (4 أحرف/أرقام فأكثر)") },
                                singleLine = true,
                                visualTransformation = if (showCoAdminPass) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                trailingIcon = {
                                    IconButton(onClick = { showCoAdminPass = !showCoAdminPass }) {
                                        Icon(
                                            imageVector = if (showCoAdminPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "إظهار أو إخفاء",
                                            tint = colors.secondary
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.primary,
                                    unfocusedBorderColor = colors.outline,
                                    focusedTextColor = colors.onSurface,
                                    unfocusedTextColor = colors.onSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_coadmin_pass_input")
                            )

                            Button(
                                onClick = {
                                    if (newCoAdminLabel.isNotBlank() && newCoAdminPasscode.trim().length >= 4) {
                                        onCreateCoAdmin(newCoAdminLabel, newCoAdminPasscode)
                                        newCoAdminLabel = ""
                                        newCoAdminPasscode = ""
                                    }
                                },
                                enabled = newCoAdminLabel.isNotBlank() && newCoAdminPasscode.trim().length >= 4,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = semantic.onAccentButton
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("admin_create_coadmin_button")
                            ) {
                                Icon(imageVector = Icons.Filled.PersonAdd, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إنشاء كلمة مرور لمشرف آخر", fontWeight = FontWeight.Bold)
                            }

                            if (savedCoAdmins.isNotEmpty()) {
                                HorizontalDivider(color = colors.outline.copy(alpha = 0.45f))
                                savedCoAdmins.forEach { entry ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.label,
                                                color = colors.onSurface,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "صالح منذ الجيل #${entry.epoch}",
                                                color = colors.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        IconButton(onClick = { onRevokeCoAdmin(entry) }) {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = "إيقاف المشرف",
                                                tint = semantic.bearish
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onRevokeAllCoAdmins,
                                border = BorderStroke(1.dp, semantic.bearish.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("إيقاف جميع كلمات مرور المشرفين الإضافيين", color = semantic.bearish)
                            }
                        }
                    }
                }

                // 5. Market Settings & Margins
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.outline),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "إعدادات السوق والتحديث والعرض",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "فترة التحديث التلقائي (ثانية)",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("30", "60", "120").forEach { sec ->
                                FilterChip(
                                    selected = refreshSecondsText == sec,
                                    onClick = { refreshSecondsText = sec },
                                    label = { Text("$sec ثانية") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primaryContainer,
                                        selectedLabelColor = colors.onPrimaryContainer
                                    )
                                )
                            }
                        }
                        AdminDecimalField(
                            value = refreshSecondsText,
                            onValueChange = { refreshSecondsText = it },
                            label = "فترة التحديث المخصصة (15 إلى 300 ثانية)",
                            isInteger = true
                        )

                        DataSourceType.entries.forEach { source ->
                            val selected = selectedSource == source
                            Surface(
                                onClick = { selectedSource = source },
                                color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) colors.primary else colors.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = source.arabicLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = source.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.secondary
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdminDecimalField(
                                value = localMarginPctText,
                                onValueChange = { localMarginPctText = it },
                                label = "هامش محلي (%)",
                                modifier = Modifier.weight(1f)
                            )
                            AdminDecimalField(
                                value = localMarginEgpText,
                                onValueChange = { localMarginEgpText = it },
                                label = "فرق ج.م / جرام",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdminDecimalField(
                                value = workmanshipText,
                                onValueChange = { workmanshipText = it },
                                label = "المصنعية الافتراضية",
                                modifier = Modifier.weight(1f)
                            )
                            AdminDecimalField(
                                value = buySpreadText,
                                onValueChange = { buySpreadText = it },
                                label = "هامش الشراء",
                                modifier = Modifier.weight(1f)
                            )
                            AdminDecimalField(
                                value = sellSpreadText,
                                onValueChange = { sellSpreadText = it },
                                label = "هامش البيع",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = managementNameText,
                            onValueChange = { managementNameText = it },
                            label = { Text("اسم الإدارة الظاهر أسفل الشاشة") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "إظهار أو إخفاء العيارات",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurface
                        )
                        KaratCode.entries.forEach { karat ->
                            val isVisible = karat.code in visibleKarats
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(karat.arabicTitle, color = colors.secondary)
                                Switch(
                                    checked = isVisible,
                                    onCheckedChange = { checked ->
                                        visibleKarats = if (checked) {
                                            visibleKarats + karat.code
                                        } else {
                                            (visibleKarats - karat.code).ifEmpty { setOf(KaratCode.K21.code) }
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = semantic.onAccentButton,
                                        checkedTrackColor = colors.primary
                                    )
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val updated = appConfig.copy(
                                    refreshIntervalSeconds = (refreshSecondsText.toLongOrNull() ?: 30L).coerceIn(15L, 300L),
                                    dataSource = selectedSource.name,
                                    localMarginPercent = (localMarginPctText.toDoubleOrNull() ?: 0.0).coerceIn(-20.0, 50.0),
                                    localMarginEgpPerGram = (localMarginEgpText.toDoubleOrNull() ?: 0.0).coerceIn(-2000.0, 5000.0),
                                    workmanshipPerGramEgp = (workmanshipText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 2000.0),
                                    buySpreadEgp = (buySpreadText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1000.0),
                                    sellSpreadEgp = (sellSpreadText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1000.0),
                                    visibleKarats = KaratCode.entries.map { it.code }.filter { it in visibleKarats },
                                    managementName = managementNameText.trim().ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME },
                                    pricesUnavailableMessage = unavailableMessageText.trim().ifBlank { AppConfig.DEFAULT_UNAVAILABLE_MESSAGE },
                                    latestAppVersion = updateVersionText.trim().ifBlank { BuildConfig.VERSION_NAME },
                                    appUpdateUrl = updateUrlText.trim(),
                                    appUpdateNotes = updateNotesText.trim(),
                                    forceAppUpdate = forceUpdateToggle
                                )
                                onSaveConfig(updated)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = semantic.onAccentButton
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("admin_save_button")
                        ) {
                            Icon(imageVector = Icons.Filled.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("حفظ وتطبيق الإعدادات للجميع", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            ManagementFooter(managementName = appConfig.managementName)
        }
    }
}

@Composable
private fun ApiAndUsersOverviewCard(
    connectionStatus: ApiConnectionStatus,
    stats: UserUsageStats
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current
    val bg = if (connectionStatus.isConnected) semantic.bullishBg else semantic.bearishBg
    val accent = if (connectionStatus.isConnected) semantic.bullish else semantic.bearish

    Card(
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (connectionStatus.isConnected) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = accent
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (connectionStatus.isConnected) "حالة التحديث المباشر: متصل" else "حالة التحديث المباشر: غير متصل",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "إجمالي المستخدمين: ${stats.usersCount} • النشط الآن: ${stats.activeNowCount} • الاستجابة: ${connectionStatus.latencyMs} ms",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface,
                fontFamily = JetBrainsMonoFontFamily
            )
            if (!connectionStatus.lastError.isNullOrBlank()) {
                Text(
                    text = "آخر خطأ: ${connectionStatus.lastError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.bearish
                )
            }
        }
    }
}

@Composable
private fun AdminDecimalField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isInteger: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            val regex = if (isInteger) Regex("^\\d*$") else Regex("^-?\\d*\\.?\\d{0,2}$")
            if (input.isEmpty() || input == "-" || input.matches(regex)) {
                onValueChange(input)
            }
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isInteger) KeyboardType.Number else KeyboardType.Decimal
        ),
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.outline,
            focusedTextColor = colors.onSurface,
            unfocusedTextColor = colors.onSurface
        ),
        modifier = modifier.fillMaxWidth()
    )
}
