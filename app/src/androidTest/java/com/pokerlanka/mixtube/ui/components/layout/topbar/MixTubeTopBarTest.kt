package com.pokerlanka.mixtube.ui.components.layout.topbar

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.platform.app.InstrumentationRegistry
import com.pokerlanka.mixtube.R
import org.junit.Rule
import org.junit.Test

/**
 * Guards the rule that fixes the "settings disappears when Home is disabled" bug: a top bar with
 * no back affordance is a root destination and must offer the shell's Settings action.
 */
class MixTubeTopBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun setBar(content: @Composable () -> Unit) {
        composeRule.setContent {
            MaterialTheme {
                ProvideMixTubeGlobalActions(
                    onOpenSettings = {},
                    content = content,
                )
            }
        }
    }

    @Test
    fun rootDestinationShowsSettings() {
        setBar { MixTubeTopBar(title = "Library") }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.settings))
            .assertIsDisplayed()
    }

    @Test
    fun detailDestinationHidesSettings() {
        setBar { MixTubeTopBar(title = "Buffer", onBack = {}) }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.settings))
            .assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.btn_back))
            .assertIsDisplayed()
    }

    @Test
    fun brandedLeadingSlotStillCountsAsARootDestination() {
        setBar { MixTubeTopBar(title = "MIXTUBE", leading = {}) }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.settings))
            .assertIsDisplayed()
    }

    @Test
    fun searchBarNeverShowsShellActions() {
        setBar {
            MixTubeSearchTopBar(
                query = "",
                onQueryChange = {},
                onClose = {},
                placeholder = "Search settings",
                autoFocus = false,
            )
        }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.settings))
            .assertDoesNotExist()
    }
}
