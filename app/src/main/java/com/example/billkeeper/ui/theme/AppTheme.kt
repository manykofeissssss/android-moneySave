package com.example.billkeeper.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils

val EXPENSE_CATEGORIES = listOf("餐饮", "交通", "购物", "娱乐", "住房", "日用", "医疗", "教育", "其他")
val INCOME_SOURCES = listOf("工资", "兼职", "投资", "理财", "红包", "报销", "其他")
val DefaultLedgerSeed = 0xFF17634F.toInt()

private val LedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private val LedgerTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(letterSpacing = 0.sp)
    )
}

@Composable
fun BillKeeperTheme(
    darkTheme: Boolean,
    themeSeedArgb: Int?,
    backgroundColorArgb: Int?,
    content: @Composable () -> Unit
) {
    val scheme = remember(darkTheme, themeSeedArgb, backgroundColorArgb) {
        ledgerScheme(darkTheme, themeSeedArgb ?: DefaultLedgerSeed, backgroundColorArgb)
    }
    MaterialTheme(colorScheme = scheme, typography = LedgerTypography, shapes = LedgerShapes, content = content)
}

private fun ledgerScheme(dark: Boolean, seed: Int, backgroundArgb: Int?): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val paper = if (dark) Color(0xFF191C1C) else Color.White
    val ink = if (dark) Color(0xFFF1F4F3) else Color(0xFF18201F)
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(seed, it) }
    // Keep the selected hue, including achromatic themes. Bright yellows need more contrast on paper.
    val primary = if (!dark && seed == DefaultLedgerSeed) Color(seed)
        else readableTone(hsl[0], hsl[1], dark)
    val secondary = readableTone((hsl[0] + 26f) % 360f, hsl[1] * 0.72f, dark)
    val surface = lerp(paper, primary, if (dark) 0.026f else 0f)
    val background = backgroundArgb?.let { Color(it) } ?: if (dark) Color(0xFF101313) else lerp(surface, primary, 0.052f)
    val tint = lerp(surface, primary, if (dark) 0.17f else 0.105f)
    val secondaryTint = lerp(surface, secondary, if (dark) 0.22f else 0.13f)
    val muted = lerp(ink, surface, if (dark) 0.26f else 0.33f)
    return base.copy(
        primary = primary, onPrimary = primary.contrastingInk(),
        primaryContainer = tint, onPrimaryContainer = lerp(primary, ink, 0.33f),
        inversePrimary = if (dark) Color(seed) else lerp(primary, Color.White, 0.6f),
        secondary = secondary, onSecondary = secondary.contrastingInk(),
        secondaryContainer = secondaryTint, onSecondaryContainer = lerp(secondary, ink, 0.4f),
        tertiary = secondary, onTertiary = secondary.contrastingInk(),
        tertiaryContainer = secondaryTint, onTertiaryContainer = ink,
        surface = surface, onSurface = ink, surfaceTint = primary,
        surfaceVariant = lerp(surface, ink, 0.08f), onSurfaceVariant = muted,
        surfaceContainerLowest = paper, surfaceContainerLow = lerp(surface, primary, 0.048f),
        surfaceContainer = lerp(surface, primary, 0.075f),
        surfaceContainerHigh = lerp(surface, primary, 0.095f),
        surfaceContainerHighest = lerp(surface, primary, 0.14f),
        surfaceBright = if (dark) lerp(surface, ink, 0.14f) else surface,
        surfaceDim = lerp(surface, ink, 0.1f),
        background = background, onBackground = background.contrastingInk(),
        outline = lerp(surface, ink, 0.47f), outlineVariant = lerp(surface, ink, 0.115f),
        inverseSurface = ink, inverseOnSurface = surface
    )
}

private fun Color.contrastingInk() = if (luminance() > 0.179f) Color.Black else Color.White

private fun readableTone(hue: Float, saturation: Float, dark: Boolean): Color {
    val hsl = floatArrayOf(hue, saturation.coerceAtMost(0.85f), if (dark) 0.71f else 0.36f)
    var color = Color(ColorUtils.HSLToColor(hsl))
    while (if (dark) color.luminance() < 0.38f else color.luminance() > 0.145f) {
        hsl[2] += if (dark) 0.02f else -0.02f
        color = Color(ColorUtils.HSLToColor(hsl))
    }
    return color
}

@Composable
fun LedgerPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(content = content)
    }
}

@Composable
fun LedgerIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(36.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun LedgerCategoryIcon(category: String, isIncome: Boolean) {
    val icon = when (category) {
        "餐饮" -> Icons.Outlined.Restaurant
        "交通" -> Icons.Outlined.DirectionsBus
        "购物" -> Icons.Outlined.ShoppingBag
        "娱乐" -> Icons.Outlined.SportsEsports
        "住房" -> Icons.Outlined.Home
        "日用" -> Icons.Outlined.LocalMall
        "医疗" -> Icons.Outlined.MedicalServices
        "教育" -> Icons.Outlined.School
        "工资" -> Icons.Outlined.WorkOutline
        "兼职" -> Icons.Outlined.Schedule
        "投资" -> Icons.AutoMirrored.Outlined.ShowChart
        "理财" -> Icons.Outlined.Savings
        "红包" -> Icons.Outlined.CardGiftcard
        "报销" -> Icons.AutoMirrored.Outlined.ReceiptLong
        else -> if (isIncome) Icons.Outlined.AccountBalanceWallet else Icons.Outlined.Category
    }
    LedgerIcon(icon)
}

@Composable
fun ledgerAmountColor(isIncome: Boolean): Color =
    if (isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

@Composable
fun ledgerCategoryColor(category: String, isIncome: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    val categories = if (isIncome) INCOME_SOURCES else EXPENSE_CATEGORIES
    val index = categories.indexOf(category)
    if (index < 0) return colors.outline
    return remember(colors.primary, index) {
        val hsl = FloatArray(3).also { ColorUtils.colorToHSL(colors.primary.toArgb(), it) }
        // Stay near the theme hue and vary lightness to distinguish adjacent categories.
        val dark = colors.surface.luminance() < 0.5f
        val offset = floatArrayOf(0f, 34f, -52f, 74f, -24f, 12f, -86f, 55f, -8f)
        hsl[0] = (hsl[0] + 360f + offset[index % offset.size]) % 360f
        hsl[1] = (hsl[1] * 0.76f).coerceAtMost(0.56f)
        hsl[2] = (if (dark) 0.44f else 0.36f) + (index % 3) * 0.115f
        if (hsl[1] < 0.05f) hsl[2] = 0.22f + (index * 5 % 9) * 0.075f
        if (index == 0) colors.primary else Color(ColorUtils.HSLToColor(hsl))
    }
}
