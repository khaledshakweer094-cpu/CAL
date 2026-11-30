package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class AppStylePreset(
    val arabicTitle: String,
    val subtitle: String,
    val previewPrimary: Color,
    val previewSurface: Color
) {
    EMERALD_GOLD(
        arabicTitle = "الزمرد والذهب الملكي",
        subtitle = "أخضر زمردي داكن مع ذهب دافئ",
        previewPrimary = Color(0xFFF0BE6F),
        previewSurface = Color(0xFF0D2320)
    ),
    OBSIDIAN_GOLD(
        arabicTitle = "الأسود والذهب الكلاسيكي",
        subtitle = "أوبسيديان داكن مع لمعان ذهبي نقي",
        previewPrimary = Color(0xFFFFCA57),
        previewSurface = Color(0xFF17161B)
    ),
    ROYAL_NAVY(
        arabicTitle = "الأزرق الملكي والذهب",
        subtitle = "كحلي ليلي فاخر مع لمسات ذهبية",
        previewPrimary = Color(0xFFF3C66E),
        previewSurface = Color(0xFF121E36)
    ),
    BURGUNDY_GOLD(
        arabicTitle = "العنابي الملكي",
        subtitle = "عنابي فخم مع ذهب عتيق",
        previewPrimary = Color(0xFFF4C57A),
        previewSurface = Color(0xFF28121B)
    ),
    PEARL_LIGHT(
        arabicTitle = "اللؤلؤي النهاري",
        subtitle = "خلفية عاجية فاتحة مريحة للعين",
        previewPrimary = Color(0xFFB37B1A),
        previewSurface = Color(0xFFFFFBF2)
    );

    companion object {
        fun fromRaw(raw: String?): AppStylePreset =
            entries.firstOrNull { it.name == raw } ?: EMERALD_GOLD
    }
}

@Immutable
data class AppSemanticColors(
    val isDark: Boolean,
    val featuredGradientStart: Color,
    val featuredGradientEnd: Color,
    val cardGradientStart: Color,
    val cardGradientEnd: Color,
    val onAccentButton: Color,
    val bullish: Color,
    val bullishBg: Color,
    val bearish: Color,
    val bearishBg: Color,
    val warning: Color,
    val warningBg: Color
)

private val EmeraldSemantic = AppSemanticColors(
    isDark = true,
    featuredGradientStart = Color(0xFF1A3129),
    featuredGradientEnd = CharcoalSurface,
    cardGradientStart = ElevatedSlate,
    cardGradientEnd = CharcoalSurface,
    onAccentButton = ObsidianBlack,
    bullish = BullishGreen,
    bullishBg = BullishGreenBg,
    bearish = BearishRed,
    bearishBg = BearishRedBg,
    warning = WarningAmber,
    warningBg = WarningAmberBg
)

private val ObsidianSemantic = AppSemanticColors(
    isDark = true,
    featuredGradientStart = Color(0xFF262116),
    featuredGradientEnd = Color(0xFF141318),
    cardGradientStart = Color(0xFF1E1D24),
    cardGradientEnd = Color(0xFF141318),
    onAccentButton = Color(0xFF0B0A0E),
    bullish = Color(0xFF4ADE80),
    bullishBg = Color(0xFF102A1B),
    bearish = Color(0xFFFB7185),
    bearishBg = Color(0xFF33141D),
    warning = Color(0xFFFBBF24),
    warningBg = Color(0xFF2C1E08)
)

private val RoyalNavySemantic = AppSemanticColors(
    isDark = true,
    featuredGradientStart = Color(0xFF1B2B4B),
    featuredGradientEnd = Color(0xFF101A2F),
    cardGradientStart = Color(0xFF172542),
    cardGradientEnd = Color(0xFF101A2F),
    onAccentButton = Color(0xFF091122),
    bullish = Color(0xFF34D399),
    bullishBg = Color(0xFF0E2C28),
    bearish = Color(0xFFFB7185),
    bearishBg = Color(0xFF311423),
    warning = Color(0xFFFBBF24),
    warningBg = Color(0xFF2C200B)
)

private val BurgundySemantic = AppSemanticColors(
    isDark = true,
    featuredGradientStart = Color(0xFF3A1A26),
    featuredGradientEnd = Color(0xFF230F17),
    cardGradientStart = Color(0xFF2F1520),
    cardGradientEnd = Color(0xFF230F17),
    onAccentButton = Color(0xFF16070D),
    bullish = Color(0xFF34D399),
    bullishBg = Color(0xFF102C23),
    bearish = Color(0xFFFDA4AF),
    bearishBg = Color(0xFF3E1320),
    warning = Color(0xFFFBBF24),
    warningBg = Color(0xFF321E0A)
)

private val PearlLightSemantic = AppSemanticColors(
    isDark = false,
    featuredGradientStart = Color(0xFFFFF3D6),
    featuredGradientEnd = Color(0xFFFFFBF2),
    cardGradientStart = Color(0xFFFFFFFF),
    cardGradientEnd = Color(0xFFF9F3E6),
    onAccentButton = Color.White,
    bullish = Color(0xFF0F7B4F),
    bullishBg = Color(0xFFE1F6EC),
    bearish = Color(0xFFC42748),
    bearishBg = Color(0xFFFDE8EC),
    warning = Color(0xFFA16207),
    warningBg = Color(0xFFFEF3C7)
)

val LocalAppSemanticColors = staticCompositionLocalOf { EmeraldSemantic }

private fun colorSchemeFor(preset: AppStylePreset): ColorScheme = when (preset) {
    AppStylePreset.EMERALD_GOLD -> darkColorScheme(
        primary = GoldPrimary,
        onPrimary = ObsidianBlack,
        primaryContainer = GoldContainer,
        onPrimaryContainer = GoldBright,
        secondary = SilverAccent,
        onSecondary = ObsidianBlack,
        secondaryContainer = SilverContainer,
        onSecondaryContainer = TextPrimary,
        tertiary = BullishGreen,
        onTertiary = ObsidianBlack,
        background = ObsidianBlack,
        onBackground = TextPrimary,
        surface = CharcoalSurface,
        onSurface = TextPrimary,
        surfaceVariant = ElevatedSlate,
        onSurfaceVariant = TextSecondary,
        outline = CardBorderDark,
        outlineVariant = CardBorderDark.copy(alpha = 0.65f),
        error = BearishRed,
        onError = TextPrimary,
        errorContainer = BearishRedBg,
        onErrorContainer = TextPrimary
    )
    AppStylePreset.OBSIDIAN_GOLD -> darkColorScheme(
        primary = Color(0xFFFFCA57),
        onPrimary = Color(0xFF0B0A0E),
        primaryContainer = Color(0xFF2D2512),
        onPrimaryContainer = Color(0xFFFFE7A8),
        secondary = Color(0xFFDCD8CE),
        onSecondary = Color(0xFF0B0A0E),
        secondaryContainer = Color(0xFF23222A),
        onSecondaryContainer = Color(0xFFFAF8F5),
        tertiary = Color(0xFF4ADE80),
        onTertiary = Color(0xFF0B0A0E),
        background = Color(0xFF0A0A0D),
        onBackground = Color(0xFFFAF8F5),
        surface = Color(0xFF141318),
        onSurface = Color(0xFFFAF8F5),
        surfaceVariant = Color(0xFF1E1D24),
        onSurfaceVariant = Color(0xFFB5B0A4),
        outline = Color(0xFF39342B),
        outlineVariant = Color(0xFF39342B).copy(alpha = 0.65f),
        error = Color(0xFFFB7185),
        onError = Color.White,
        errorContainer = Color(0xFF33141D),
        onErrorContainer = Color.White
    )
    AppStylePreset.ROYAL_NAVY -> darkColorScheme(
        primary = Color(0xFFF3C66E),
        onPrimary = Color(0xFF091122),
        primaryContainer = Color(0xFF2A261A),
        onPrimaryContainer = Color(0xFFFFE5AE),
        secondary = Color(0xFFCDE0F7),
        onSecondary = Color(0xFF091122),
        secondaryContainer = Color(0xFF1A2B4C),
        onSecondaryContainer = Color(0xFFF4F8FF),
        tertiary = Color(0xFF34D399),
        onTertiary = Color(0xFF091122),
        background = Color(0xFF081020),
        onBackground = Color(0xFFF4F8FF),
        surface = Color(0xFF101A2F),
        onSurface = Color(0xFFF4F8FF),
        surfaceVariant = Color(0xFF172542),
        onSurfaceVariant = Color(0xFFA1B6D4),
        outline = Color(0xFF2B416E),
        outlineVariant = Color(0xFF2B416E).copy(alpha = 0.65f),
        error = Color(0xFFFB7185),
        onError = Color.White,
        errorContainer = Color(0xFF311423),
        onErrorContainer = Color.White
    )
    AppStylePreset.BURGUNDY_GOLD -> darkColorScheme(
        primary = Color(0xFFF4C57A),
        onPrimary = Color(0xFF16070D),
        primaryContainer = Color(0xFF332117),
        onPrimaryContainer = Color(0xFFFFE6B8),
        secondary = Color(0xFFF1D8DF),
        onSecondary = Color(0xFF16070D),
        secondaryContainer = Color(0xFF381926),
        onSecondaryContainer = Color(0xFFFFF7F8),
        tertiary = Color(0xFF34D399),
        onTertiary = Color(0xFF16070D),
        background = Color(0xFF15080D),
        onBackground = Color(0xFFFFF7F8),
        surface = Color(0xFF230F17),
        onSurface = Color(0xFFFFF7F8),
        surfaceVariant = Color(0xFF2F1520),
        onSurfaceVariant = Color(0xFFCFAAB5),
        outline = Color(0xFF5A2A3B),
        outlineVariant = Color(0xFF5A2A3B).copy(alpha = 0.65f),
        error = Color(0xFFFDA4AF),
        onError = Color(0xFF15080D),
        errorContainer = Color(0xFF3E1320),
        onErrorContainer = Color.White
    )
    AppStylePreset.PEARL_LIGHT -> lightColorScheme(
        primary = Color(0xFFB37B1A),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFCEBC8),
        onPrimaryContainer = Color(0xFF6B4605),
        secondary = Color(0xFF475569),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFEDE6D8),
        onSecondaryContainer = Color(0xFF1E1A14),
        tertiary = Color(0xFF0F7B4F),
        onTertiary = Color.White,
        background = Color(0xFFF7F2E7),
        onBackground = Color(0xFF1E1A14),
        surface = Color(0xFFFFFBF2),
        onSurface = Color(0xFF1E1A14),
        surfaceVariant = Color(0xFFF1E9D8),
        onSurfaceVariant = Color(0xFF5E5547),
        outline = Color(0xFFD8C9AE),
        outlineVariant = Color(0xFFD8C9AE).copy(alpha = 0.7f),
        error = Color(0xFFC42748),
        onError = Color.White,
        errorContainer = Color(0xFFFDE8EC),
        onErrorContainer = Color(0xFF7D1027)
    )
}

private fun semanticFor(preset: AppStylePreset): AppSemanticColors = when (preset) {
    AppStylePreset.EMERALD_GOLD -> EmeraldSemantic
    AppStylePreset.OBSIDIAN_GOLD -> ObsidianSemantic
    AppStylePreset.ROYAL_NAVY -> RoyalNavySemantic
    AppStylePreset.BURGUNDY_GOLD -> BurgundySemantic
    AppStylePreset.PEARL_LIGHT -> PearlLightSemantic
}

object ColorTokens {
    val SubtleBorder = CardBorderDark.copy(alpha = 0.65f)
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun AsaarLahzeyaTheme(
    stylePreset: String = AppStylePreset.EMERALD_GOLD.name,
    content: @Composable () -> Unit
) {
    val preset = AppStylePreset.fromRaw(stylePreset)
    val scheme = colorSchemeFor(preset)
    val semantic = semanticFor(preset)

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAppSemanticColors provides semantic
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
