package com.pokerlanka.mixtube.data.local

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PrivacyGateTest {
    private fun gate(
        incognitoMode: Boolean,
        historyPaused: Boolean = false,
    ) = PrivacyGate(
        incognitoModeActive = { incognitoMode },
        watchHistoryPaused = { historyPaused },
    )

    @Test
    fun `searches are saved while Incognito is off`() =
        runTest {
            assertThat(gate(incognitoMode = false).allowsSearchHistory()).isTrue()
        }

    @Test
    fun `Incognito keeps searches out of history`() =
        runTest {
            assertThat(gate(incognitoMode = true).allowsSearchHistory()).isFalse()
        }

    @Test
    fun `paused watch history does not change what Incognito does to searches`() =
        runTest {
            assertThat(gate(incognitoMode = false, historyPaused = true).allowsSearchHistory()).isTrue()
            assertThat(gate(incognitoMode = true, historyPaused = true).allowsSearchHistory()).isFalse()
        }

    @Test
    fun `the gate reports both settings as they are`() =
        runTest {
            val gate = gate(incognitoMode = true, historyPaused = true)

            assertThat(gate.isIncognitoModeActive()).isTrue()
            assertThat(gate.isWatchHistoryPaused()).isTrue()
        }
}
