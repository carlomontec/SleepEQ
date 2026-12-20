package com.carlomontec.sleepeq.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.carlomontec.sleepeq.R

val IosevkaFamily = FontFamily(
    Font(R.font.iosevka_light, FontWeight.Light),
    Font(R.font.iosevka_regular, FontWeight.Normal),
    Font(R.font.iosevka_regular, FontWeight.Medium)
)

val SleepEqTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = IosevkaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        letterSpacing = 0.6.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = IosevkaFamily,
        fontWeight = FontWeight.Light,
        fontSize = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = IosevkaFamily,
        fontWeight = FontWeight.Light,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp
    )
)
