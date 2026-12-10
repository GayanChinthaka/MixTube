package com.pokerlanka.mixtube.data.stats

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.data.local.PrivacyGate
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RecapEntryTest {
    private fun gate(
        incognitoMode: Boolean,
        historyPaused: Boolean,
    ) = PrivacyGate(
        incognitoModeActive = { incognitoMode },
        watchHistoryPaused = { historyPaused },
    )

    @Test
    fun `everything is recorded when nothing is paused`() =
        runTest {
            RecapEntry.entries.forEach { assertThat(it.allowed(gate(incognitoMode = false, historyPaused = false))).isTrue() }
        }

    @Test
    fun `Incognito keeps searches, actions and views out`() =
        runTest {
            val gate = gate(incognitoMode = true, historyPaused = false)

            assertThat(RecapEntry.ACTIVITY.allowed(gate)).isFalse()
            assertThat(RecapEntry.VIEW.allowed(gate)).isFalse()
        }

    @Test
    fun `paused watch history keeps views out but still counts searches`() =
        runTest {
            val gate = gate(incognitoMode = false, historyPaused = true)

            assertThat(RecapEntry.VIEW.allowed(gate)).isFalse()
            assertThat(RecapEntry.ACTIVITY.allowed(gate)).isTrue()
        }

    @Test
    fun `forgetting stored data always goes through`() =
        runTest {
            assertThat(RecapEntry.FORGET.allowed(gate(incognitoMode = true, historyPaused = true))).isTrue()
        }
}
