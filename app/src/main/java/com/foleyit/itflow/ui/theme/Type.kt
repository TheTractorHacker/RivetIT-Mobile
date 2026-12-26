package com.foleyit.itflow.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.foleyit.itflow.R

/** IBM Plex Sans (SIL OFL, see docs/licenses). */
val PlexSans = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_bold, FontWeight.Bold),
)

val ITFlowTypography: Typography = Typography().run {
    fun TextStyle.plex() = copy(fontFamily = PlexSans)
    fun TextStyle.head() = copy(fontFamily = PlexSans, fontWeight = FontWeight.Bold)
    Typography(
        displayLarge = displayLarge.head(), displayMedium = displayMedium.head(), displaySmall = displaySmall.head(),
        headlineLarge = headlineLarge.head(), headlineMedium = headlineMedium.head(), headlineSmall = headlineSmall.head(),
        titleLarge = titleLarge.head(), titleMedium = titleMedium.plex(), titleSmall = titleSmall.plex(),
        bodyLarge = bodyLarge.plex(), bodyMedium = bodyMedium.plex(), bodySmall = bodySmall.plex(),
        labelLarge = labelLarge.plex(), labelMedium = labelMedium.plex(), labelSmall = labelSmall.plex(),
    )
}
