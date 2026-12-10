package com.pokerlanka.mixtube.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class MixTubeTypographyTest {
    private fun Typography.allRoles(): List<TextStyle> =
        listOf(
            displayLarge,
            displayMedium,
            displaySmall,
            headlineLarge,
            headlineMedium,
            headlineSmall,
            titleLarge,
            titleMedium,
            titleSmall,
            bodyLarge,
            bodyMedium,
            bodySmall,
            labelLarge,
            labelMedium,
            labelSmall,
            displayLargeEmphasized,
            displayMediumEmphasized,
            displaySmallEmphasized,
            headlineLargeEmphasized,
            headlineMediumEmphasized,
            headlineSmallEmphasized,
            titleLargeEmphasized,
            titleMediumEmphasized,
            titleSmallEmphasized,
            bodyLargeEmphasized,
            bodyMediumEmphasized,
            bodySmallEmphasized,
            labelLargeEmphasized,
            labelMediumEmphasized,
            labelSmallEmphasized,
        )

    @Test
    fun `every role and its emphasized form use the chosen family`() {
        val roles = mixTubeTypography(FontFamily.Serif).allRoles()
        assertThat(roles).hasSize(30)
        roles.forEach { assertThat(it.fontFamily).isEqualTo(FontFamily.Serif) }
    }

    @Test
    fun `display and headline small keep Material's metrics`() {
        val material = Typography()
        val mixtube = mixTubeTypography(MixTubeFontFamily)
        assertThat(mixtube.displaySmall).isEqualTo(material.displaySmall.copy(fontFamily = MixTubeFontFamily))
        assertThat(mixtube.headlineSmall).isEqualTo(material.headlineSmall.copy(fontFamily = MixTubeFontFamily))
        assertThat(mixtube.displaySmall.fontSize).isEqualTo(36.sp)
        assertThat(mixtube.headlineSmall.fontSize).isEqualTo(24.sp)
    }

    @Test
    fun `the system font scale keeps today's values`() {
        val mixtube = mixTubeTypography(MixTubeFontFamily)
        assertThat(mixtube.displayLarge.fontSize).isEqualTo(34.sp)
        assertThat(mixtube.displayLarge.fontWeight).isEqualTo(FontWeight.Bold)
        assertThat(mixtube.titleLarge.fontSize).isEqualTo(18.sp)
        assertThat(mixtube.bodyMedium.letterSpacing).isEqualTo(0.25.sp)
        assertThat(mixtube.labelSmall.fontSize).isEqualTo(11.sp)
        assertThat(mixtube.displayLargeEmphasized.fontWeight).isEqualTo(FontWeight.ExtraBold)
        assertThat(mixtube.bodyLargeEmphasized.fontWeight).isEqualTo(FontWeight.Medium)
        assertThat(Typography).isEqualTo(mixtube)
    }
}
