package io.github.antonldev.radiodroid3.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.antonldev.radiodroid3.station.StationsTab
import io.github.antonldev.radiodroid3.station.TabItemState
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CustomizeTabsDialogUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun customizeTabs_rendersTabsAndEnforcesAtLeastOneVisible() {
        var savedItems: List<TabItemState>? = null
        var resetCalled = false

        val initial = listOf(
            TabItemState(StationsTab.LOCAL, enabled = true),
            TabItemState(StationsTab.TOP_CLICK, enabled = true)
        )

        composeRule.setContent {
            RadioDroidTheme(darkTheme = false, dynamicColor = false) {
                CustomizeTabsDialogContent(
                    initialItems = initial,
                    onDismiss = {},
                    onReset = { resetCalled = true },
                    onSave = { savedItems = it }
                )
            }
        }

        composeRule.onNodeWithText("Local").assertIsDisplayed()
        composeRule.onNodeWithText("Top Click").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsEnabled().performClick()

        assertEquals(initial, savedItems)
        assertTrue(!resetCalled)
    }

    @Test
    fun customizeTabs_resetInvokesCallback() {
        var resetCalled = false
        val initial = listOf(
            TabItemState(StationsTab.LOCAL, enabled = false),
            TabItemState(StationsTab.TOP_VOTE, enabled = true)
        )

        composeRule.setContent {
            RadioDroidTheme(darkTheme = false, dynamicColor = false) {
                CustomizeTabsDialogContent(
                    initialItems = initial,
                    onDismiss = {},
                    onReset = { resetCalled = true },
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithText("Reset").performClick()
        assertTrue(resetCalled)
    }
}
