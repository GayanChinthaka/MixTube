package com.pokerlanka.mixtube.ui.screens.sync.linked

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.pokerlanka.mixtube.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LinkedEnterCodeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun typedCodeNeedsSixDigitsAndSubmitsThemWithoutSpaces() {
        var typed: String? = null
        composeRule.setContent {
            MaterialTheme {
                Column {
                    LinkedEnterCode(camera = false, onScanned = {}, onTyped = { typed = it }, onBack = {})
                }
            }
        }

        val link = composeRule.onNodeWithText(context.getString(R.string.linked_link))
        link.assertIsNotEnabled()

        composeRule.onNode(hasSetTextAction()).performTextInput("482 91")
        link.assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextInput("3")
        link.assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertEquals("482913", typed)
        }
    }
}
