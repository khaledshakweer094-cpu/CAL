package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppSemanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object ArabicFormatters {
    private val cairoTimeZone: TimeZone = TimeZone.getTimeZone("Africa/Cairo")

    fun formatMoney(value: Double, decimals: Int = 2): String {
        val pattern = "%,.${decimals}f"
        return String.format(Locale.US, pattern, value)
    }

    fun formatPercent(value: Double): String {
        val sign = if (value > 0) "+" else if (value < 0) "-" else ""
        return "$sign${String.format(Locale.US, "%.2f", abs(value))}%"
    }

    fun formatDelta(value: Double): String {
        val sign = if (value > 0) "+" else if (value < 0) "-" else ""
        return "$sign${String.format(Locale.US, "%,.2f", abs(value))}"
    }

    fun formatTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "--:--"
        val sdf = SimpleDateFormat("hh:mm:ss a", Locale.US).apply {
            timeZone = cairoTimeZone
        }
        return sdf.format(Date(epochMillis))
            .replace("AM", "ص")
            .replace("PM", "م")
    }

    fun formatDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "غير متاح"
        val sdf = SimpleDateFormat("dd/MM • hh:mm a", Locale.US).apply {
            timeZone = cairoTimeZone
        }
        return sdf.format(Date(epochMillis))
            .replace("AM", "ص")
            .replace("PM", "م")
    }
}

@Composable
fun GoldStatusPill(
    isStale: Boolean,
    isRefreshing: Boolean,
    hasError: Boolean,
    countdownSeconds: Int
) {
    val semantic = LocalAppSemanticColors.current
    val bgColor by animateColorAsState(
        targetValue = when {
            isStale || hasError -> semantic.warningBg
            else -> semantic.bullishBg
        },
        label = "status_bg"
    )
    val accentColor = when {
        isStale || hasError -> semantic.warning
        else -> semantic.bullish
    }
    val text = when {
        isRefreshing -> "جاري التحديث الآن..."
        isStale -> "سعر محفوظ قديم (غير لحظي)"
        hasError -> "تعذر التحديث اللحظي"
        else -> "التحديث بعد ${countdownSeconds}ث"
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    strokeWidth = 1.8.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accentColor, CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PriceTickerCard(
    title: String,
    badgeLabel: String,
    priceText: String,
    unitLabel: String,
    changeAmount: Double,
    changePercent: Double,
    lastUpdatedText: String,
    noteText: String? = null,
    secondaryPriceText: String? = null,
    isFeatured: Boolean = false,
    isStale: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    val borderColor = if (isFeatured) colors.primary.copy(alpha = 0.65f) else colors.outline
    val gradientColors = if (isFeatured) {
        listOf(semantic.featuredGradientStart, semantic.featuredGradientEnd)
    } else {
        listOf(semantic.cardGradientStart, semantic.cardGradientEnd)
    }

    val isUp = changeAmount > 0.005 || changePercent > 0.005
    val isDown = changeAmount < -0.005 || changePercent < -0.005
    val trendColor = when {
        isUp -> semantic.bullish
        isDown -> semantic.bearish
        else -> colors.secondary
    }
    val trendBg = when {
        isUp -> semantic.bullishBg
        isDown -> semantic.bearishBg
        else -> colors.secondaryContainer
    }
    val trendIcon = when {
        isUp -> Icons.Filled.ArrowDropUp
        isDown -> Icons.Filled.ArrowDropDown
        else -> Icons.Filled.Remove
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(16.dp)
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
                    Surface(
                        color = if (isFeatured) colors.primaryContainer else colors.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isFeatured) colors.primary.copy(alpha = 0.5f) else colors.outline
                        )
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isFeatured) colors.onPrimaryContainer else colors.secondary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = trendBg,
                    shape = RoundedCornerShape(50)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = trendIcon,
                            contentDescription = if (isUp) "ارتفاع" else if (isDown) "انخفاض" else "ثبات",
                            tint = trendColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${ArabicFormatters.formatDelta(changeAmount)} (${ArabicFormatters.formatPercent(changePercent)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = trendColor,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = priceText,
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (isStale) semantic.warning else colors.onPrimaryContainer,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }

                if (secondaryPriceText != null) {
                    Text(
                        text = secondaryPriceText,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            if (noteText != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = noteText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = colors.outline.copy(alpha = 0.55f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "آخر تحديث: $lastUpdatedText",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                if (isStale) {
                    Text(
                        text = "غير لحظي",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.warning,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun ManagementFooter(
    managementName: String,
    modifier: Modifier = Modifier
) {
    val label = managementName.ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME }
    val colors = MaterialTheme.colorScheme
    val primary = colors.primary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalDivider(
            color = primary.copy(alpha = 0.25f),
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.indicative_prices_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .testTag("footer_indicative_disclaimer")
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = primary,
            fontWeight = FontWeight.Bold
        )
    }
}
