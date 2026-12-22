package io.github.kebasaa.littlewardrobes.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.kebasaa.littlewardrobes.R

/**
 * Fredoka (SIL Open Font License 1.1, `licenses/Fredoka-OFL.txt`), the round letters of names, headings and large
 * numbers. It is in the app and never downloaded. One file with all weights, from which these two are taken.
 */
@OptIn(ExperimentalTextApi::class)
private fun fredoka(weight: FontWeight) = Font(
    resId = R.font.fredoka,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), FontVariation.width(100f)),
)

val Fredoka = FontFamily(fredoka(FontWeight.Medium), fredoka(FontWeight.SemiBold))

private fun TextStyle.inFredoka(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) = copy(
    fontFamily = Fredoka,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
)

private val material = Typography()

/** Names, headings and large numbers in Fredoka, everything else in the phone's own font. */
internal val LittleWardrobesTypography = Typography(
    displayLarge = material.displayLarge.inFredoka(57, 64),
    displayMedium = material.displayMedium.inFredoka(50, 56),
    // A measured value on its own.
    displaySmall = material.displaySmall.inFredoka(44, 48),
    // A name on its card.
    headlineLarge = material.headlineLarge.inFredoka(30, 34),
    // A name in the header.
    headlineMedium = material.headlineMedium.inFredoka(26, 30),
    headlineSmall = material.headlineSmall.inFredoka(24, 30),
    titleLarge = material.titleLarge.inFredoka(22, 28),
    titleMedium = material.titleMedium.inFredoka(18, 24, FontWeight.Medium),
    titleSmall = material.titleSmall.inFredoka(16, 22, FontWeight.Medium),
    labelLarge = material.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
)
