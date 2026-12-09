package com.zolie.app.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.zolie.app.R

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold)
)

val KantumruyProFontFamily = FontFamily(
    Font(R.font.kantumruy_pro_regular, FontWeight.Normal),
    Font(R.font.kantumruy_pro_medium, FontWeight.Medium),
    Font(R.font.kantumruy_pro_semibold, FontWeight.SemiBold),
    Font(R.font.kantumruy_pro_bold, FontWeight.Bold),
    Font(R.font.kantumruy_pro_bold, FontWeight.ExtraBold)
)

private val StableLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

fun zolieTypography(isKhmer: Boolean): Typography {
    val family = if (isKhmer) KantumruyProFontFamily else InterFontFamily

    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 36.sp,
            lineHeight = 48.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.5).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        displayMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = 44.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.5).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 38.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.4).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 34.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.3).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 30.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.2).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 26.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.2).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = if (isKhmer) 0.sp else (-0.1).sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
            lineHeightStyle = StableLineHeightStyle
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            letterSpacing = if (isKhmer) 0.sp else 0.1.sp,
            lineHeightStyle = StableLineHeightStyle
        )
    )
}