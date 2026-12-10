package com.pokerlanka.mixtube.ui.startup

import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.R
import org.junit.Test

class SplashThemesTest {
    @Test
    fun `every tone has a valid starting splash theme`() {
        assertThat(splashThemeFor(SplashTone.LIGHT)).isEqualTo(R.style.Theme_MixTube_Starting_Light)
        assertThat(splashThemeFor(SplashTone.DARK)).isEqualTo(R.style.Theme_MixTube_Starting_Dark)
        assertThat(splashThemeFor(SplashTone.BLACK)).isEqualTo(R.style.Theme_MixTube_Starting_Black)
    }

    @Test
    fun `the tone follows the theme background`() {
        assertThat(splashTone(Color.Black)).isEqualTo(SplashTone.BLACK)
        assertThat(splashTone(Color(0xFF0F0F0F))).isEqualTo(SplashTone.DARK)
        assertThat(splashTone(Color.White)).isEqualTo(SplashTone.LIGHT)
    }
}
