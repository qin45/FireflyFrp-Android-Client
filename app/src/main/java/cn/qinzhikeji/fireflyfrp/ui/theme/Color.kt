package cn.qinzhikeji.fireflyfrp.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class ExtraColors(
    val border: Color,
    val hairline: Color,
    val secondaryText: Color,
    val chipBg: Color,
    val chipText: Color,
    val success: Color,
    val danger: Color,
    val otherStatus: Color,
)

val LightExtraColors = ExtraColors(
    border = Color(0xFFE3E5E8),
    hairline = Color(0xFFEAECEF),
    secondaryText = Color(0xFF6E7681),
    chipBg = Color(0xFFF2F3F5),
    chipText = Color(0xFF57606A),
    success = Color(0xFF1A7F37),
    danger = Color(0xFFC62828),
    otherStatus = Color(0xFF6E7681),
)

val DarkExtraColors = ExtraColors(
    border = Color(0xFF2D2E33),
    hairline = Color(0xFF26272B),
    secondaryText = Color(0xFF9BA1AA),
    chipBg = Color(0xFF25262A),
    chipText = Color(0xFFB8BDC6),
    success = Color(0xFF3FB950),
    danger = Color(0xFFF07373),
    otherStatus = Color(0xFF9BA1AA),
)

val LocalExtraColors = staticCompositionLocalOf { LightExtraColors }

val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2F6FED),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEEF3FE),
    onPrimaryContainer = Color(0xFF1F2328),
    secondary = Color(0xFF2F6FED),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEF3FE),
    onSecondaryContainer = Color(0xFF1F3A78),
    tertiary = Color(0xFF2F6FED),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF1F2328),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F2328),
    surfaceVariant = Color(0xFFF2F3F5),
    onSurfaceVariant = Color(0xFF6E7681),
    outline = Color(0xFFE3E5E8),
    outlineVariant = Color(0xFFEAECEF),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDECEC),
    onErrorContainer = Color(0xFF8C1D18),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFF6F7F9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF6F7F9),
    surfaceContainerHighest = Color(0xFFF2F3F5),
)

val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF6E9BFF),
    onPrimary = Color(0xFF0B1B33),
    primaryContainer = Color(0xFF1D2B45),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF6E9BFF),
    onSecondary = Color(0xFF0B1B33),
    secondaryContainer = Color(0xFF1D2B45),
    onSecondaryContainer = Color(0xFFDCE7FF),
    tertiary = Color(0xFF6E9BFF),
    onTertiary = Color(0xFF0B1B33),
    background = Color(0xFF141518),
    onBackground = Color(0xFFE6E7EA),
    surface = Color(0xFF1D1E22),
    onSurface = Color(0xFFE6E7EA),
    surfaceVariant = Color(0xFF25262A),
    onSurfaceVariant = Color(0xFF9BA1AA),
    outline = Color(0xFF2D2E33),
    outlineVariant = Color(0xFF26272B),
    error = Color(0xFFF07373),
    onError = Color(0xFF2A0909),
    errorContainer = Color(0xFF3A1D1E),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceBright = Color(0xFF2A2B30),
    surfaceDim = Color(0xFF141518),
    surfaceContainerLowest = Color(0xFF141518),
    surfaceContainerLow = Color(0xFF1A1B1F),
    surfaceContainer = Color(0xFF1D1E22),
    surfaceContainerHigh = Color(0xFF25262A),
    surfaceContainerHighest = Color(0xFF2A2B30),
)
