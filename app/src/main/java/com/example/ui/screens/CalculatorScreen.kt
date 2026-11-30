package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.calc.GoldPriceCalculator
import com.example.data.model.AppConfig
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.ui.components.ArabicFormatters
import com.example.ui.components.ManagementFooter
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppSemanticColors

@Composable
fun CalculatorScreen(
    snapshot: GoldMarketSnapshot?,
    appConfig: AppConfig,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    var selectedKarat by remember { mutableStateOf(KaratCode.K21) }
    var weightText by remember { mutableStateOf("10") }
    var workmanshipText by remember {
        mutableStateOf(
            if (appConfig.workmanshipPerGramEgp > 0.0) appConfig.workmanshipPerGramEgp.toString() else "0"
        )
    }
    var includeSellSpread by remember { mutableStateOf(false) }

    val weightValue = weightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val workmanshipPerGram = workmanshipText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val spreadPerGram = if (includeSellSpread) appConfig.sellSpreadEgp else 0.0

    val breakdown = remember(snapshot, selectedKarat, weightValue, workmanshipPerGram, spreadPerGram) {
        snapshot?.let {
            GoldPriceCalculator.calculateQuote(
                snapshot = it,
                karat = selectedKarat,
                quantityOrGrams = weightValue,
                manualWorkmanshipPerGram = workmanshipPerGram,
                spreadPerGram = spreadPerGram
            )
        }
    }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Calculate,
                    contentDescription = null,
                    tint = colors.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "حاسبة الذهب والمصنعية",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "احسب قيمة الذهب الصافي والمصنعية بدقة وشارك التسعيرة",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KaratCode.calculatorKarats.forEach { karat ->
                    val selected = selectedKarat == karat
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedKarat = karat
                            if (karat == KaratCode.POUND && weightText == "10") {
                                weightText = "1"
                            }
                        },
                        label = {
                            Text(if (karat == KaratCode.POUND) "جنيه ذهب (8 جم)" else karat.arabicTitle)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primaryContainer,
                            selectedLabelColor = colors.onPrimaryContainer,
                            containerColor = colors.surface,
                            labelColor = colors.secondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = colors.primary,
                            borderColor = colors.outline
                        ),
                        modifier = Modifier.testTag("calc_karat_${karat.code}")
                    )
                }
            }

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
                    val weightLabel = if (selectedKarat == KaratCode.POUND) {
                        "عدد الجنيهات الذهب (كل جنيه = 8 جم عيار 21)"
                    } else {
                        "الوزن بالجرام"
                    }

                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,3}$"))) {
                                weightText = input
                            }
                        },
                        label = { Text(weightLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.outline,
                            focusedTextColor = colors.onSurface,
                            unfocusedTextColor = colors.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_weight_input")
                    )

                    val quickPresets = if (selectedKarat == KaratCode.POUND) {
                        listOf("1", "2", "5", "10")
                    } else {
                        listOf("1", "5", "10", "21", "50", "100")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPresets.forEach { preset ->
                            FilterChip(
                                selected = weightText == preset,
                                onClick = { weightText = preset },
                                label = {
                                    Text(if (selectedKarat == KaratCode.POUND) "$preset جنيه" else "$preset جم")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryContainer,
                                    selectedLabelColor = colors.onPrimaryContainer,
                                    containerColor = colors.surfaceVariant,
                                    labelColor = colors.secondary
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = workmanshipText,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                workmanshipText = input
                            }
                        },
                        label = { Text("المصنعية اليدوية (جنيه لكل جرام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.outline,
                            focusedTextColor = colors.onSurface,
                            unfocusedTextColor = colors.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_workmanship_input")
                    )

                    if (appConfig.sellSpreadEgp > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "إضافة هامش البيع المحدد (${ArabicFormatters.formatMoney(appConfig.sellSpreadEgp)} ج.م/جم)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.secondary
                            )
                            Switch(
                                checked = includeSellSpread,
                                onCheckedChange = { includeSellSpread = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = semantic.onAccentButton,
                                    checkedTrackColor = colors.primary
                                )
                            )
                        }
                    }
                }
            }

            if (breakdown != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.primaryContainer.copy(alpha = 0.65f)),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.65f)),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "ملخص التسعيرة",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )

                        BreakdownRow(
                            label = "سعر الجرام (${selectedKarat.arabicTitle})",
                            value = "${ArabicFormatters.formatMoney(breakdown.unitPricePerGramEgp)} ج.م"
                        )
                        BreakdownRow(
                            label = "الوزن الفعلي المحسوب",
                            value = "${ArabicFormatters.formatMoney(breakdown.weightGrams)} جرام"
                        )
                        BreakdownRow(
                            label = "قيمة الذهب الصافي",
                            value = "${ArabicFormatters.formatMoney(breakdown.rawGoldValueEgp)} ج.م"
                        )
                        BreakdownRow(
                            label = "إجمالي المصنعية",
                            value = "${ArabicFormatters.formatMoney(breakdown.totalWorkmanshipEgp)} ج.م"
                        )
                        if (breakdown.spreadAdjustmentEgp > 0.0) {
                            BreakdownRow(
                                label = "هامش البيع",
                                value = "${ArabicFormatters.formatMoney(breakdown.spreadAdjustmentEgp)} ج.م"
                            )
                        }

                        HorizontalDivider(color = colors.primary.copy(alpha = 0.35f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "الإجمالي النهائي",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${ArabicFormatters.formatMoney(breakdown.finalTotalEgp)} ج.م",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onPrimaryContainer,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                val text = buildString {
                                    appendLine("تسعيرة ذهب — مصوغات السيده زينب")
                                    appendLine("العيار: ${selectedKarat.arabicTitle}")
                                    appendLine("الوزن: ${ArabicFormatters.formatMoney(breakdown.weightGrams)} جرام")
                                    appendLine("سعر الجرام: ${ArabicFormatters.formatMoney(breakdown.unitPricePerGramEgp)} ج.م")
                                    appendLine("قيمة الذهب: ${ArabicFormatters.formatMoney(breakdown.rawGoldValueEgp)} ج.م")
                                    appendLine("المصنعية: ${ArabicFormatters.formatMoney(breakdown.totalWorkmanshipEgp)} ج.م")
                                    appendLine("الإجمالي النهائي: ${ArabicFormatters.formatMoney(breakdown.finalTotalEgp)} ج.م")
                                    appendLine("تنبيه: الأسعار المعروضة ما هي إلا أسعار استرشادية وليست رسمية.")
                                    appendLine(appConfig.managementName)
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, text)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "مشاركة التسعيرة"))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = semantic.onAccentButton
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("calc_share_button")
                        ) {
                            Icon(imageVector = Icons.Filled.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مشاركة التسعيرة مع العميل", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "يرجى انتظار تحميل السعر الحالي لتشغيل الحاسبة بدقة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            ManagementFooter(managementName = appConfig.managementName)
        }
    }
}

@Composable
private fun BreakdownRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold
        )
    }
}
