package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AlertDirection
import com.example.data.model.AlertType
import com.example.data.model.AppConfig
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.data.model.PriceAlert
import com.example.ui.components.ArabicFormatters
import com.example.ui.components.ManagementFooter
import com.example.ui.theme.BearishRed
import com.example.ui.theme.BullishGreen
import com.example.ui.theme.CardBorderDark
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun AlertsScreen(
    alerts: List<PriceAlert>,
    snapshot: GoldMarketSnapshot?,
    appConfig: AppConfig,
    onAddAlert: (KaratCode, AlertType, AlertDirection, Double) -> Unit,
    onToggleAlert: (PriceAlert, Boolean) -> Unit,
    onDeleteAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    var selectedKarat by remember { mutableStateOf(KaratCode.K21) }
    var selectedType by remember { mutableStateOf(AlertType.TARGET_PRICE) }
    var selectedDirection by remember { mutableStateOf(AlertDirection.ABOVE) }
    var thresholdText by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = GoldPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "إشعارات وتنبيهات الأسعار",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GoldBright,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "تنبيه فوري عند تغير السعر بنسبة محددة أو الوصول لسعر مستهدف",
                        style = MaterialTheme.typography.bodySmall,
                        color = SilverAccent
                    )
                }
            }

            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    color = WarningAmberBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تفعيل إذن الإشعارات",
                                style = MaterialTheme.typography.titleSmall,
                                color = WarningAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "لإرسال تنبيهات فورية على الهاتف عند تحقق شروط السعر",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            border = BorderStroke(1.dp, WarningAmber)
                        ) {
                            Text("سماح", color = WarningAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                border = BorderStroke(1.dp, CardBorderDark),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "إنشاء تنبيه جديد",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KaratCode.entries.forEach { karat ->
                            val selected = selectedKarat == karat
                            FilterChip(
                                selected = selected,
                                onClick = { selectedKarat = karat },
                                label = { Text(karat.arabicTitle) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = GoldBright,
                                    containerColor = ElevatedSlate,
                                    labelColor = SilverAccent
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AlertType.entries.forEach { type ->
                            val selected = selectedType == type
                            FilterChip(
                                selected = selected,
                                onClick = { selectedType = type },
                                label = { Text(type.arabicLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = GoldBright,
                                    containerColor = ElevatedSlate,
                                    labelColor = SilverAccent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AlertDirection.entries.forEach { dir ->
                            val selected = selectedDirection == dir
                            FilterChip(
                                selected = selected,
                                onClick = { selectedDirection = dir },
                                label = { Text(dir.arabicLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = GoldBright,
                                    containerColor = ElevatedSlate,
                                    labelColor = SilverAccent
                                )
                            )
                        }
                    }

                    val currentPriceHint = snapshot?.priceForKarat(selectedKarat)?.let {
                        "السعر الحالي: ${ArabicFormatters.formatMoney(it)}"
                    } ?: ""
                    val inputLabel = if (selectedType == AlertType.TARGET_PRICE) {
                        "السعر المستهدف ($currentPriceHint)"
                    } else {
                        "نسبة التغير المطلوبة % (مثلاً 1.5)"
                    }

                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                thresholdText = input
                            }
                        },
                        label = { Text(inputLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldPrimary,
                            unfocusedBorderColor = CardBorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alert_threshold_input")
                    )

                    val threshold = thresholdText.toDoubleOrNull() ?: 0.0
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            if (threshold > 0.0) {
                                onAddAlert(selectedKarat, selectedType, selectedDirection, threshold)
                                thresholdText = ""
                            }
                        },
                        enabled = threshold > 0.0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = ObsidianBlack
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_alert_button")
                    ) {
                        Icon(imageVector = Icons.Filled.AddAlert, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("إضافة التنبيه", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(
                text = "التنبيهات المسجلة (${alerts.size})",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            if (alerts.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    border = BorderStroke(1.dp, CardBorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لا توجد تنبيهات نشطة حالياً. أضف تنبيهاً ليصلك إشعار عند تحرك الذهب.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SilverAccent,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                alerts.forEach { alert ->
                    val karat = KaratCode.fromCode(alert.karatCode)
                    val type = AlertType.fromRaw(alert.alertType)
                    val dir = AlertDirection.fromRaw(alert.direction)
                    val suffix = if (type == AlertType.PERCENT_CHANGE) "%" else if (karat == KaratCode.OUNCE) "$" else "ج.م"

                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                        border = BorderStroke(
                            1.dp,
                            if (alert.triggered) BullishGreen.copy(alpha = 0.6f) else CardBorderDark
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${karat.arabicTitle} • ${dir.arabicLabel}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GoldBright,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${type.arabicLabel}: ${ArabicFormatters.formatMoney(alert.thresholdValue)} $suffix",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                if (alert.triggered) {
                                    Text(
                                        text = "تم التحقق وإرسال التنبيه ✓",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BullishGreen
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = alert.enabled,
                                    onCheckedChange = { onToggleAlert(alert, it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ObsidianBlack,
                                        checkedTrackColor = GoldPrimary
                                    )
                                )
                                IconButton(onClick = { onDeleteAlert(alert.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "حذف التنبيه",
                                        tint = BearishRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ManagementFooter(managementName = appConfig.managementName)
        }
    }
}
