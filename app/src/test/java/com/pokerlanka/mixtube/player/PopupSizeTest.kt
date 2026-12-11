package com.pokerlanka.mixtube.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PopupSizeTest {
    private val screenWidth = 1080
    private val screenHeight = 2400
    private val density = 2.625f

    @Test
    fun `a 16 by 9 video keeps its shape at three quarters of the screen width, capped at 420dp`() {
        val (width, height) = popupSize(screenWidth, screenHeight, density, 16f / 9f)

        assertThat(width).isEqualTo((screenWidth * 0.72f).toInt())
        assertThat(height).isEqualTo((width / (16f / 9f)).toInt())
    }

    @Test
    fun `a portrait video is never taller than half the screen`() {
        val (width, height) = popupSize(screenWidth, screenHeight, density, 9f / 16f)

        assertThat(height).isAtMost(screenHeight / 2)
        assertThat(width.toFloat() / height).isWithin(0.01f).of(9f / 16f)
    }

    @Test
    fun `an unknown aspect ratio falls back to a sane one`() {
        val (width, height) = popupSize(screenWidth, screenHeight, density, Float.NaN)

        assertThat(width).isGreaterThan(0)
        assertThat(height).isGreaterThan(0)
    }
}
