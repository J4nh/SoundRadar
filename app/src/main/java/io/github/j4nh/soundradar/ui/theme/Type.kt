package io.github.j4nh.soundradar.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Typography = Typography()

/**
 * Style for the big speed number. Tabular figures keep the digits from shifting sideways while
 * the number animates.
 */
val SpeedNumberStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Black,
    fontFeatureSettings = "tnum",
    letterSpacing = (-2).sp,
)

/** Small all-caps labels (units, stat titles). */
val CapsLabelStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    letterSpacing = 1.5.sp,
)
