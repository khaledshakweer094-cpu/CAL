package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.UserUsageStats
import com.example.data.model.AppConfig
import com.example.data.model.GoldMarketSnapshot
import com.example.data.model.KaratCode
import com.example.data.security.SafeUrlValidator
import com.example.ui.components.ArabicFormatters
import com.example.ui.components.GoldStatusPill
import com.example.ui.components.ManagementFooter
import com.example.ui.components.PriceTickerCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppSemanticColors
import com.example.ui.viewmodel.MarketUiState

@Composable
fun PricesHomeScreen(
    marketState: MarketUiState,
    appConfig: AppConfig,
    userUsageStats: UserUsageStats = UserUsageStats(),
    onRefreshNow: () -> Unit,
    onOpenAdmin: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snapshot = marketState.snapshot
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    val hasAppUpdate = isRemoteVersionNewer(
        remoteVersion = appConfig.latestAppVersion,
        currentVersion = BuildConfig.VERSION_NAME
    )

    fun triggerAppUpdateAction() {
        val url = appConfig.appUpdateUrl.trim()
        if (SafeUrlValidator.isSafeHttpsUrl(url)) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
                context.startActivity(intent)
            }
        } else {
            onRefreshNow()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeroMarketHeader(
                    marketState = marketState,
                    userUsageStats = userUsageStats,
                    hidePriceChips = appConfig.pricesUnavailable,
                    onRefreshNow = onRefreshNow,
                    onOpenAdmin = onOpenAdmin,
                    onSharePrices = {
                        snapshot?.let { snap ->
                            val shareText = buildShareText(snap, appConfig)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "مشاركة أسعار الذهب"))
                        }
                    }
                )
            }

            if (hasAppUpdate) {
                item {
                    AppUpdateNoticeCard(
                        latestVersion = appConfig.latestAppVersion,
                        notes = appConfig.appUpdateNotes,
                        isForced = appConfig.forceAppUpdate,
                        hasUrl = SafeUrlValidator.isSafeHttpsUrl(appConfig.appUpdateUrl),
                        onUpdateClick = { triggerAppUpdateAction() }
                    )
                }
            }

            if (appConfig.pricesUnavailable) {
                item {
                    NoPricesNowCard(
                        message = appConfig.pricesUnavailableMessage.ifBlank { AppConfig.DEFAULT_UNAVAILABLE_MESSAGE },
                        onRefreshNow = onRefreshNow,
                        onOpenAdmin = onOpenAdmin
                    )
                }
            } else {
                if (snapshot != null && snapshot.isStale) {
                    item {
                        StaleCacheBanner(
                            lastTimeText = ArabicFormatters.formatDateTime(snapshot.fetchedAtMillis),
                            errorDetail = marketState.errorMessage
                        )
                    }
                } else if (marketState.errorMessage != null && snapshot == null) {
                    item {
                        ErrorEmptyStateCard(
                            errorMessage = marketState.errorMessage,
                            onRetry = onRefreshNow
                        )
                    }
                }

                if (marketState.isLoading && snapshot == null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = colors.primary)
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "جاري جلب أسعار الذهب الحية وسعر الصرف...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.secondary
                                )
                            }
                        }
                    }
                }

                if (snapshot != null) {
                    item {
                        TransparencyBanner(snapshot = snapshot, config = appConfig)
                    }

                    val visibleSet = appConfig.visibleKarats.toSet()
                    val updateText = ArabicFormatters.formatTime(snapshot.fetchedAtMillis)

                    if (KaratCode.K21.code in visibleSet) {
                        item {
                            PriceTickerCard(
                                title = "ذهب عيار 21",
                                badgeLabel = "21K • الأكثر تداولاً",
                                priceText = ArabicFormatters.formatMoney(snapshot.gram21k),
                                unitLabel = "ج.م / جرام",
                                changeAmount = snapshot.changeAmount24k * (21.0 / 24.0),
                                changePercent = snapshot.changePercent24k,
                                lastUpdatedText = updateText,
                                noteText = buildKaratBuySellNote(
                                    config = appConfig,
                                    sellPrice = snapshot.gram21k,
                                    buyPrice = snapshot.buyGram21k,
                                    defaultNote = "سعر الصاغة الفوري بدون إضافة مصنعية أو ضريبة"
                                ),
                                isFeatured = true,
                                isStale = snapshot.isStale
                            )
                        }
                    }

                    if (KaratCode.K24.code in visibleSet) {
                        item {
                            PriceTickerCard(
                                title = "ذهب عيار 24",
                                badgeLabel = "24K",
                                priceText = ArabicFormatters.formatMoney(snapshot.gram24k),
                                unitLabel = "ج.م / جرام",
                                changeAmount = snapshot.changeAmount24k,
                                changePercent = snapshot.changePercent24k,
                                lastUpdatedText = updateText,
                                noteText = buildKaratBuySellNote(
                                    config = appConfig,
                                    sellPrice = snapshot.gram24k,
                                    buyPrice = snapshot.buyGram24k,
                                    defaultNote = "السعر الأساسي للجرام (نقاء 999.9) بدون مصنعية"
                                ),
                                isFeatured = false,
                                isStale = snapshot.isStale
                            )
                        }
                    }

                    if (KaratCode.K18.code in visibleSet) {
                        item {
                            PriceTickerCard(
                                title = "ذهب عيار 18",
                                badgeLabel = "18K",
                                priceText = ArabicFormatters.formatMoney(snapshot.gram18k),
                                unitLabel = "ج.م / جرام",
                                changeAmount = snapshot.changeAmount24k * (18.0 / 24.0),
                                changePercent = snapshot.changePercent24k,
                                lastUpdatedText = updateText,
                                noteText = buildKaratBuySellNote(
                                    config = appConfig,
                                    sellPrice = snapshot.gram18k,
                                    buyPrice = snapshot.buyGram18k,
                                    defaultNote = "سعر الصاغة الفوري بدون مصنعية"
                                ),
                                isStale = snapshot.isStale
                            )
                        }
                    }

                    if (KaratCode.K14.code in visibleSet) {
                        item {
                            PriceTickerCard(
                                title = "ذهب عيار 14",
                                badgeLabel = "14K",
                                priceText = ArabicFormatters.formatMoney(snapshot.gram14k),
                                unitLabel = "ج.م / جرام",
                                changeAmount = snapshot.changeAmount24k * (14.0 / 24.0),
                                changePercent = snapshot.changePercent24k,
                                lastUpdatedText = updateText,
                                noteText = buildKaratBuySellNote(
                                    config = appConfig,
                                    sellPrice = snapshot.gram14k,
                                    buyPrice = snapshot.buyGram14k,
                                    defaultNote = "سعر الصاغة الفوري بدون مصنعية"
                                ),
                                isStale = snapshot.isStale
                            )
                        }
                    }

                    if (KaratCode.POUND.code in visibleSet) {
                        item {
                            val poundNote = buildPoundNote(appConfig, snapshot)
                            PriceTickerCard(
                                title = "الجنيه الذهب عيار 21",
                                badgeLabel = "8 جم",
                                priceText = ArabicFormatters.formatMoney(snapshot.pound21k),
                                unitLabel = "ج.م",
                                changeAmount = snapshot.changeAmount24k * (21.0 / 24.0) * 8.0,
                                changePercent = snapshot.changePercent24k,
                                lastUpdatedText = updateText,
                                noteText = poundNote,
                                isFeatured = true,
                                isStale = snapshot.isStale
                            )
                        }
                    }

                    if (KaratCode.OUNCE.code in visibleSet) {
                        item {
                            PriceTickerCard(
                                title = "أوقية الذهب العالمية",
                                badgeLabel = "XAU • 31.1035 جم",
                                priceText = ArabicFormatters.formatMoney(snapshot.ounceUsd),
                                unitLabel = "دولار أمريكي",
                                secondaryPriceText = "${ArabicFormatters.formatMoney(snapshot.ounceEgp, 0)} ج.م",
                                changeAmount = snapshot.ounceChangeUsd,
                                changePercent = snapshot.ounceChangePercent,
                                lastUpdatedText = updateText,
                                noteText = "تُعادل ${ArabicFormatters.formatMoney(snapshot.ounceEgp, 0)} ج.م بالسوق المحلي (31.1035 جم عيار 24) • دولار البنك: ${ArabicFormatters.formatMoney(snapshot.usdToEgp)} ج.م",
                                isStale = snapshot.isStale
                            )
                        }
                    }
                }
            }

            item {
                ManagementFooter(managementName = appConfig.managementName)
            }
        }
    }
}

@Composable
private fun HeroMarketHeader(
    marketState: MarketUiState,
    userUsageStats: UserUsageStats,
    hidePriceChips: Boolean,
    onRefreshNow: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSharePrices: () -> Unit
) {
    val snapshot = marketState.snapshot
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (semantic.isDark) 0.35f else 0.14f,
                modifier = Modifier
                    .matchParentSize()
                    .clip(MaterialTheme.shapes.large)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                colors.background.copy(alpha = if (semantic.isDark) 0.90f else 0.92f),
                                colors.surface.copy(alpha = if (semantic.isDark) 0.65f else 0.78f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "السيده زينب",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "مصوغات السيده زينب • أسعار الذهب في مصر",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GoldStatusPill(
                            isStale = snapshot?.isStale == true,
                            isRefreshing = marketState.isRefreshing,
                            hasError = marketState.errorMessage != null,
                            countdownSeconds = marketState.secondsUntilRefresh
                        )
                        Surface(
                            color = colors.surfaceVariant.copy(alpha = 0.9f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
                        ) {
                            IconButton(
                                onClick = onOpenAdmin,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AdminPanelSettings,
                                    contentDescription = "لوحة الإدارة",
                                    tint = colors.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (snapshot != null && !hidePriceChips) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniSpotChip(
                            label = "دولار البنك",
                            value = "${ArabicFormatters.formatMoney(snapshot.usdToEgp)} ج.م",
                            modifier = Modifier.weight(1f)
                        )
                        MiniSpotChip(
                            label = "الأوقية عالمياً",
                            value = "$${ArabicFormatters.formatMoney(snapshot.ounceUsd)}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    UserStatsCardsRow(stats = userUsageStats)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "آخر تحديث: ${ArabicFormatters.formatDateTime(snapshot.fetchedAtMillis)} بتوقيت القاهرة",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondary
                    )
                } else {
                    UserStatsCardsRow(stats = userUsageStats)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (hidePriceChips) {
                            "تم إيقاف عرض الأسعار مؤقتاً من الإدارة"
                        } else {
                            "في انتظار تحميل الأسعار الحية..."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRefreshNow,
                        enabled = !marketState.isRefreshing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = semantic.onAccentButton
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("refresh_now_button")
                    ) {
                        if (marketState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = semantic.onAccentButton,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "تحديث الآن",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "تحديث الآن",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onSharePrices,
                        enabled = snapshot != null && !hidePriceChips,
                        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("share_prices_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "مشاركة الأسعار",
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "مشاركة",
                            color = colors.onPrimaryContainer,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoPricesNowCard(
    message: String,
    onRefreshNow: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.55f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("no_prices_screen_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = colors.primaryContainer,
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
            ) {
                Icon(
                    imageVector = Icons.Filled.PauseCircleOutline,
                    contentDescription = "لا يوجد أسعار الآن",
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(44.dp)
                )
            }
            Text(
                text = "لا يوجد أسعار الآن",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRefreshNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = semantic.onAccentButton
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تحديث الحالة", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenAdmin,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.6f)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = "دخول الإدارة",
                        tint = colors.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("الإدارة", color = colors.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun AppUpdateNoticeCard(
    latestVersion: String,
    notes: String,
    isForced: Boolean,
    hasUrl: Boolean,
    onUpdateClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current

    Card(
        colors = CardDefaults.cardColors(containerColor = semantic.bullishBg),
        border = BorderStroke(1.dp, semantic.bullish.copy(alpha = 0.65f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_update_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = "تحديث متاح",
                    tint = semantic.bullish
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isForced) {
                        "تحديث جديد متاح للتطبيق (الإصدار $latestVersion)"
                    } else {
                        "يتوفر تحديث جديد (الإصدار $latestVersion)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            if (notes.isNotBlank()) {
                Text(
                    text = notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Button(
                onClick = onUpdateClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = semantic.onAccentButton
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("app_update_action_button")
            ) {
                Text(
                    text = if (hasUrl) "تحميل التحديث الآن" else "مزامنة التحديث الآن",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MiniSpotChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.88f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CurrencyExchange,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurface,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun UserStatsCardsRow(
    stats: UserUsageStats,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        UsersCountCard(
            usersCount = stats.usersCount,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        ActiveUsersCard(
            activeNowCount = stats.activeNowCount,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun UsersCountCard(
    usersCount: Long,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.90f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f)),
        modifier = modifier.testTag("users_count_box")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = colors.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = "عدد المستخدمين",
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
                Text(
                    text = "عدد المستخدمين",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$usersCount",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onPrimaryContainer,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "مستخدم",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveUsersCard(
    activeNowCount: Long,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.90f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, semantic.bullish.copy(alpha = 0.45f)),
        modifier = modifier.testTag("active_users_box")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = semantic.bullishBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, semantic.bullish.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = "عدد النشط على التطبيق",
                        tint = semantic.bullish,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
                Text(
                    text = "عدد النشط على التطبيق",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(semantic.bullish)
                )
                Text(
                    text = "$activeNowCount",
                    style = MaterialTheme.typography.titleLarge,
                    color = semantic.bullish,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "نشط الآن",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StaleCacheBanner(
    lastTimeText: String,
    errorDetail: String?
) {
    val semantic = LocalAppSemanticColors.current
    val colors = MaterialTheme.colorScheme
    Surface(
        color = semantic.warningBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "تنبيه سعر قديم",
                tint = semantic.warning,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "تنبيه: سعر محفوظ قديم (غير لحظي)",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.warning,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "انقطع الاتصال أو تعذر جلب السعر الحي. الأسعار المعروضة هي آخر قراءة محفوظة بتاريخ $lastTimeText" +
                        (if (!errorDetail.isNullOrBlank()) "\nالسبب: $errorDetail" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
private fun ErrorEmptyStateCard(
    errorMessage: String,
    onRetry: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalAppSemanticColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = semantic.bearishBg),
        border = BorderStroke(1.dp, semantic.bearish.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = "فشل الاتصال",
                tint = semantic.bearish,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "تعذر جلب الأسعار الحية حالياً",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "$errorMessage\nحفاظاً على المصداقية، لا يتم عرض أي أسعار وهمية أو ثابتة.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = semantic.onAccentButton),
                modifier = Modifier.height(48.dp)
            ) {
                Text("إعادة المحاولة", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TransparencyBanner(
    snapshot: GoldMarketSnapshot,
    config: AppConfig
) {
    val colors = MaterialTheme.colorScheme
    val msg = if (config.hasLocalAdjustment()) {
        "الأسعار المعروضة مُعدّلة وفق إعدادات الإدارة (${ArabicFormatters.formatMoney(snapshot.gram24k)} ج.م لعيار 24) وبدون مصنعية."
    } else {
        "الأسعار المعروضة فورية بدون إضافة مصنعية أو ضريبة أو دمغة."
    }

    Surface(
        color = colors.secondaryContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("indicative_prices_disclaimer")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.indicative_prices_disclaimer),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondary
                )
            }
        }
    }
}

private fun buildKaratBuySellNote(
    config: AppConfig,
    sellPrice: Double,
    buyPrice: Double,
    defaultNote: String
): String {
    val buyPart = if (buyPrice > 0.0) {
        "بيع: ${ArabicFormatters.formatMoney(sellPrice)} • شراء: ${ArabicFormatters.formatMoney(buyPrice)} ج.م"
    } else null
    val spreadPart = if (config.buySpreadEgp > 0.0 || config.sellSpreadEgp > 0.0) {
        "هامش الشراء: ${ArabicFormatters.formatMoney(config.buySpreadEgp)} • البيع: ${ArabicFormatters.formatMoney(config.sellSpreadEgp)} ج.م"
    } else null
    return listOfNotNull(buyPart, spreadPart).joinToString(" | ").ifBlank { defaultNote }
}

private fun buildPoundNote(config: AppConfig, snapshot: GoldMarketSnapshot): String {
    val base = if (snapshot.buyPound21k > 0.0) {
        "الوزن: 8 جم عيار 21 • بيع: ${ArabicFormatters.formatMoney(snapshot.pound21k)} • شراء: ${ArabicFormatters.formatMoney(snapshot.buyPound21k)} ج.م"
    } else {
        "الوزن: 8 جرام عيار 21 • السعر الأساسي لا يشمل المصنعية"
    }
    return if (config.hasSpreadOrWorkmanship() && config.workmanshipPerGramEgp > 0.0) {
        "$base (المصنعية الافتراضية: ${ArabicFormatters.formatMoney(config.workmanshipPerGramEgp)} ج.م/جم)"
    } else {
        base
    }
}

private fun buildShareText(snapshot: GoldMarketSnapshot, config: AppConfig): String {
    val status = if (snapshot.isStale) " (آخر سعر محفوظ)" else " (سعر لحظي)"
    return buildString {
        appendLine("نشرة أسعار الذهب — مصوغات السيده زينب$status")
        appendLine(
            "عيار 21: ${ArabicFormatters.formatMoney(snapshot.gram21k)} ج.م" +
                if (snapshot.buyGram21k > 0.0) " (شراء: ${ArabicFormatters.formatMoney(snapshot.buyGram21k)})" else ""
        )
        appendLine(
            "عيار 24: ${ArabicFormatters.formatMoney(snapshot.gram24k)} ج.م" +
                if (snapshot.buyGram24k > 0.0) " (شراء: ${ArabicFormatters.formatMoney(snapshot.buyGram24k)})" else ""
        )
        appendLine(
            "عيار 18: ${ArabicFormatters.formatMoney(snapshot.gram18k)} ج.م" +
                if (snapshot.buyGram18k > 0.0) " (شراء: ${ArabicFormatters.formatMoney(snapshot.buyGram18k)})" else ""
        )
        appendLine(
            "عيار 14: ${ArabicFormatters.formatMoney(snapshot.gram14k)} ج.م" +
                if (snapshot.buyGram14k > 0.0) " (شراء: ${ArabicFormatters.formatMoney(snapshot.buyGram14k)})" else ""
        )
        appendLine(
            "الجنيه الذهب (8 جم عيار 21): ${ArabicFormatters.formatMoney(snapshot.pound21k)} ج.م" +
                if (snapshot.buyPound21k > 0.0) " (شراء: ${ArabicFormatters.formatMoney(snapshot.buyPound21k)})" else ""
        )
        appendLine("الأوقية: $${ArabicFormatters.formatMoney(snapshot.ounceUsd)} (${ArabicFormatters.formatMoney(snapshot.ounceEgp, 0)} ج.م بالسوق المحلي)")
        appendLine("دولار البنك: ${ArabicFormatters.formatMoney(snapshot.usdToEgp)} ج.م")
        appendLine("الوقت: ${ArabicFormatters.formatDateTime(snapshot.fetchedAtMillis)}")
        appendLine("تنبيه: الأسعار المعروضة ما هي إلا أسعار استرشادية وليست رسمية.")
        appendLine(config.managementName.ifBlank { AppConfig.DEFAULT_MANAGEMENT_NAME })
    }
}

internal fun isRemoteVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
    val cleanRemote = remoteVersion.trim()
    val cleanCurrent = currentVersion.trim()
    if (cleanRemote.isBlank() || cleanRemote == cleanCurrent) return false

    val remoteParts = cleanRemote.split('.', '-', '_').map { it.toIntOrNull() }
    val currentParts = cleanCurrent.split('.', '-', '_').map { it.toIntOrNull() }
    if (remoteParts.any { it == null } || currentParts.any { it == null }) {
        return cleanRemote != cleanCurrent
    }

    val maxLen = maxOf(remoteParts.size, currentParts.size)
    for (i in 0 until maxLen) {
        val r = remoteParts.getOrNull(i) ?: 0
        val c = currentParts.getOrNull(i) ?: 0
        if (r != c) return r > c
    }
    return false
}
