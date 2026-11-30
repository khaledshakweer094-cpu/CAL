package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConfig
import com.example.data.model.ChartPoint
import com.example.data.model.ChartTimeframe
import com.example.data.model.KaratCode
import com.example.ui.components.ArabicFormatters
import com.example.ui.components.ManagementFooter
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppSemanticColors
import com.example.ui.viewmodel.ChartUiState
import kotlin.math.roundToInt

@Composable
fun ChartsScreen(
    chartState: ChartUiState,
    appConfig: AppConfig,
    onSelectKarat: (KaratCode) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onReloadChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        if (chartState.points.isEmpty() && !chartState.isLoading) {
            onReloadChart()
        }
    }

    var selectedPointIndex by remember(chartState.points) { mutableStateOf<Int?>(null) }
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "الرسوم البيانية للذهب",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "حركة الأسعار الفعلية وأعلى وأقل سعر خلال الفترة",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                }
                IconButton(
                    onClick = onReloadChart,
                    modifier = Modifier.testTag("reload_chart_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "تحديث الرسم البياني",
                        tint = colors.primary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KaratCode.entries.forEach { karat ->
                    val selected = chartState.selectedKarat == karat
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectKarat(karat) },
                        label = { Text(karat.arabicTitle) },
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
                        modifier = Modifier.testTag("chart_karat_chip_${karat.code}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChartTimeframe.entries.forEach { timeframe ->
                    val selected = chartState.selectedTimeframe == timeframe
                    Surface(
                        onClick = { onSelectTimeframe(timeframe) },
                        color = if (selected) colors.primary else colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("chart_timeframe_${timeframe.name}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = timeframe.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) semantic.onAccentButton else colors.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            val unit = if (chartState.selectedKarat == KaratCode.OUNCE) "$" else "ج.م"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatSummaryBox(
                    label = "أعلى سعر",
                    value = if (chartState.highPrice > 0) "${ArabicFormatters.formatMoney(chartState.highPrice)} $unit" else "--",
                    accentColor = semantic.bullish,
                    modifier = Modifier.weight(1f)
                )
                StatSummaryBox(
                    label = "أقل سعر",
                    value = if (chartState.lowPrice > 0) "${ArabicFormatters.formatMoney(chartState.lowPrice)} $unit" else "--",
                    accentColor = semantic.bearish,
                    modifier = Modifier.weight(1f)
                )
                StatSummaryBox(
                    label = "التغير",
                    value = if (chartState.points.size >= 2) ArabicFormatters.formatPercent(chartState.changePercent) else "--",
                    accentColor = if (chartState.changePercent >= 0) semantic.bullish else semantic.bearish,
                    modifier = Modifier.weight(1f)
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, colors.outline),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val activePoint = selectedPointIndex?.let { chartState.points.getOrNull(it) }
                        ?: chartState.points.lastOrNull()

                    if (activePoint != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = chartState.selectedKarat.arabicTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.secondary
                                )
                                Text(
                                    text = "${ArabicFormatters.formatMoney(activePoint.value)} $unit",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onPrimaryContainer,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = ArabicFormatters.formatDateTime(activePoint.timestampMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    when {
                        chartState.isLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = colors.primary)
                            }
                        }
                        chartState.points.size >= 2 -> {
                            InteractiveGoldLineChart(
                                points = chartState.points,
                                selectedIndex = selectedPointIndex,
                                onSelectIndex = { selectedPointIndex = it },
                                lineColor = colors.onPrimaryContainer,
                                primaryColor = colors.primary,
                                gridColor = colors.outline,
                                backgroundColor = colors.background,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (chartState.usingLocalFallback) {
                                    "يتم العرض من السجل المحفوظ (${chartState.points.size} نقطة) • اسحب على الرسم لمعاينة السعر"
                                } else {
                                    "بيانات سوقية حقيقية (${chartState.points.size} نقطة) • اسحب على الرسم لمعاينة السعر"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                        contentDescription = null,
                                        tint = colors.primary.copy(alpha = 0.6f)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = chartState.errorMessage ?: "لا تتوفر نقاط كافية للفترة المحددة",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.secondary
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = onReloadChart,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.primary,
                                            contentColor = semantic.onAccentButton
                                        )
                                    ) {
                                        Text("إعادة تحميل البيانات", fontWeight = FontWeight.Bold)
                                    }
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

@Composable
private fun StatSummaryBox(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = accentColor,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InteractiveGoldLineChart(
    points: List<ChartPoint>,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    lineColor: Color,
    primaryColor: Color,
    gridColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .pointerInput(points) {
                detectTapGestures { offset ->
                    if (points.size >= 2 && size.width > 0) {
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val idx = (ratio * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                        onSelectIndex(idx)
                    }
                }
            }
            .pointerInput(points) {
                detectDragGestures(
                    onDragEnd = { onSelectIndex(null) },
                    onDragCancel = { onSelectIndex(null) }
                ) { change, _ ->
                    if (points.size >= 2 && size.width > 0) {
                        val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val idx = (ratio * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                        onSelectIndex(idx)
                    }
                }
            }
    ) {
        if (points.size < 2) return@Canvas

        val minVal = points.minOf { it.value }
        val maxVal = points.maxOf { it.value }
        val range = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0

        val topPad = 14f
        val bottomPad = 14f
        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(10f)
        val stepX = size.width / (points.size - 1).toFloat()

        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        for (i in 0..3) {
            val y = topPad + (chartHeight / 3f) * i
            drawLine(
                color = gridColor.copy(alpha = 0.7f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5f,
                pathEffect = dashEffect
            )
        }

        val linePath = Path()
        val fillPath = Path()
        val offsets = ArrayList<Offset>(points.size)

        points.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val normalizedY = ((pt.value - minVal) / range).toFloat()
            val y = topPad + chartHeight * (1f - normalizedY)
            offsets.add(Offset(x, y))
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(offsets.last().x, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.32f),
                    primaryColor.copy(alpha = 0.02f)
                )
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )

        val focusOffset = selectedIndex?.let { offsets.getOrNull(it) } ?: offsets.last()
        drawLine(
            color = primaryColor.copy(alpha = 0.55f),
            start = Offset(focusOffset.x, 0f),
            end = Offset(focusOffset.x, size.height),
            strokeWidth = 2f,
            pathEffect = dashEffect
        )
        drawCircle(
            color = backgroundColor,
            radius = 9f,
            center = focusOffset
        )
        drawCircle(
            color = lineColor,
            radius = 6f,
            center = focusOffset
        )
    }
}
