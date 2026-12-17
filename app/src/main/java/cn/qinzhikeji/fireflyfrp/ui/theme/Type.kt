package cn.qinzhikeji.fireflyfrp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 仅 4 档字号：22 / 16 / 14 / 12，最小 12sp；深色模式字重下调一档。 */
fun appTypography(dark: Boolean): Typography {
    val titleWeight = if (dark) FontWeight.Medium else FontWeight.SemiBold
    val mediumWeight = if (dark) FontWeight.Normal else FontWeight.Medium
    return Typography(
        headlineSmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = titleWeight,
            fontSize = 22.sp,
            lineHeight = 30.sp,
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = titleWeight,
            fontSize = 22.sp,
            lineHeight = 30.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = titleWeight,
            fontSize = 16.sp,
            lineHeight = 24.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = mediumWeight,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = mediumWeight,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = mediumWeight,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = mediumWeight,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
    )
}
