package com.qianxian.MySidebar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.qianxian.MySidebar.data.SettingsTheme

val Purple = Color(0xFF6C5CE7)
val PurpleLight = Color(0xFF8B7CF8)
val Teal = Color(0xFF00D9C0)
val Background = Color(0xFF121212)
val Surface = Color(0xFF1E1E28)
val SurfaceVariant = Color(0xFF272733)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA0A0B0)
val Success = Color(0xFF2ECC71)
val Danger = Color(0xFFE74C3C)
val Warning = Color(0xFFF39C12)

/** 侧边栏与添加抽屉的明暗配色，随后台「颜色」设置即时生效。 */
data class SidebarThemeColors(
    val gradientTop: Color,
    val gradientBottom: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val iconBackground: Color,
    val iconFallback: Color,
    val label: Color,
    val divider: Color,
    val actionBackground: Color,
    val title: Color,
    val secondary: Color,
    val searchBackground: Color,
    val searchBorder: Color,
    val rowBackground: Color,
    val rowSelected: Color,
    val confirmBackground: Color,
    val confirmText: Color
)

/** AUTO 时依据系统当前深浅色解析为实际配色主题。 */
fun SettingsTheme.resolve(systemDark: Boolean): SettingsTheme = when (this) {
    SettingsTheme.AUTO -> if (systemDark) SettingsTheme.DARK else SettingsTheme.LIGHT
    SettingsTheme.LIGHT -> SettingsTheme.LIGHT
    SettingsTheme.DARK -> SettingsTheme.DARK
}

fun sidebarThemeColors(theme: SettingsTheme): SidebarThemeColors = if (theme == SettingsTheme.LIGHT) {
    SidebarThemeColors(
        gradientTop = Color(0xF2F4F4F8),
        gradientBottom = Color(0xF2E6E6F0),
        borderTop = Color(0x66000000),
        borderBottom = Purple.copy(alpha = 0.35f),
        iconBackground = Color.White.copy(alpha = 0.75f),
        iconFallback = Purple.copy(alpha = 0.60f),
        label = Color(0xFF5A5A70),
        divider = Purple,
        actionBackground = Color.White.copy(alpha = 0.72f),
        title = Color(0xFF1C1C28),
        secondary = Color(0xFF64647A),
        searchBackground = Color.White.copy(alpha = 0.90f),
        searchBorder = Color(0x33000000),
        rowBackground = Color.White.copy(alpha = 0.65f),
        rowSelected = Purple.copy(alpha = 0.14f),
        confirmBackground = Teal.copy(alpha = 0.90f),
        confirmText = Color(0xFF062421)
    )
} else {
    SidebarThemeColors(
        gradientTop = Color(0xEE28283C),
        gradientBottom = Color(0xF2141420),
        borderTop = Color(0x55FFFFFF),
        borderBottom = Teal.copy(alpha = 0.35f),
        iconBackground = Color.White.copy(alpha = 0.05f),
        iconFallback = Purple.copy(alpha = 0.55f),
        label = TextSecondary,
        divider = Purple,
        actionBackground = Color.White.copy(alpha = 0.06f),
        title = TextPrimary,
        secondary = TextSecondary,
        searchBackground = Color.White.copy(alpha = 0.04f),
        searchBorder = Color.White.copy(alpha = 0.35f),
        rowBackground = Color.White.copy(alpha = 0.03f),
        rowSelected = Purple.copy(alpha = 0.18f),
        confirmBackground = Teal.copy(alpha = 0.85f),
        confirmText = Color(0xFF062421)
    )
}

private val AppColors = darkColorScheme(
    primary = Purple,
    secondary = PurpleLight,
    tertiary = Teal,
    background = Background,
    surface = Surface,
    surfaceVariant = SurfaceVariant,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color(0xFF062421),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error = Danger
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp
    )
)

@Composable
fun MySidebarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColors,
        typography = AppTypography,
        content = content
    )
}
