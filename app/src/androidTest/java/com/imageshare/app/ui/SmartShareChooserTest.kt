package com.imageshare.app.ui

import android.content.ComponentName
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.imageshare.app.sharing.SharingTarget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SmartShareChooserTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fillingEmptySlotsDoesNotMoveExistingShortcuts() {
        val apps = (0..4).map { component("app-$it") }
        var top by mutableStateOf(apps.take(2).map { SharingTarget(it, 1, 1L) })
        composeRule.setContent {
            SmartShareChooser(topTargets = top,
                allTargets = apps.mapIndexed { index, app -> ResolveInfoEntry(app, "App $index", null) },
                onTargetSelected = {}, onMoreClicked = {}, onDismiss = {})
        }
        val first = composeRule.onNodeWithContentDescription("Share to App 0, 1 previous shares")
        val second = composeRule.onNodeWithContentDescription("Share to App 1, 1 previous shares")
        val firstBounds = first.fetchSemanticsNode().boundsInRoot
        val secondBounds = second.fetchSemanticsNode().boundsInRoot
        composeRule.runOnIdle { top = apps.map { SharingTarget(it, 1, 1L) } }
        assertEquals(firstBounds, first.fetchSemanticsNode().boundsInRoot)
        assertEquals(secondBounds, second.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun showsRecentTargetsAndAlphabeticalAppsAndSelectsTopTarget() {
        val alpha = component("alpha")
        val beta = component("beta")
        val gamma = component("gamma")
        val delta = component("delta")
        val epsilon = component("epsilon")
        var selected: ComponentName? = null

        composeRule.setContent {
            SmartShareChooser(
                topTargets = listOf(
                    SharingTarget(beta, 12, 4L),
                    SharingTarget(gamma, 5, 3L),
                    SharingTarget(alpha, 2, 2L),
                    SharingTarget(delta, 1, 1L),
                    SharingTarget(epsilon, 1, 1L),
                ),
                allTargets = listOf(
                    ResolveInfoEntry(gamma, "Gamma Mail", null),
                    ResolveInfoEntry(alpha, "Alpha Chat", null),
                    ResolveInfoEntry(beta, "Beta Share", null),
                    ResolveInfoEntry(delta, "Delta Notes", null),
                    ResolveInfoEntry(epsilon, "Epsilon Chat", null),
                ),
                onTargetSelected = { selected = it },
                onMoreClicked = {},
                onDismiss = {},
            )
        }

        composeRule.onNodeWithText("Share with").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share to Beta Share, 12 previous shares").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share to Gamma Mail, 5 previous shares").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share to Alpha Chat, 2 previous shares").assertIsDisplayed()
        composeRule.onNodeWithText("All apps").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Share to Epsilon Chat, 1 previous shares").assertIsDisplayed()
        composeRule.onAllNodesWithText("Alpha Chat").assertCountEquals(2)
        composeRule.onAllNodesWithText("Beta Share").assertCountEquals(2)

        composeRule.onNodeWithContentDescription("Share to Beta Share, 12 previous shares").performClick()

        assertEquals(beta, selected)
    }

    @Test
    fun hidesRecentTargetsThatAreNoLongerAvailable() {
        val installed = component("installed")
        val missing = component("missing")

        composeRule.setContent {
            SmartShareChooser(
                topTargets = listOf(
                    SharingTarget(missing, 12, 4L),
                    SharingTarget(installed, 5, 3L),
                ),
                allTargets = listOf(ResolveInfoEntry(installed, "Installed Share", null)),
                onTargetSelected = {},
                onMoreClicked = {},
                onDismiss = {},
            )
        }

        composeRule.onAllNodesWithText("Installed Share").assertCountEquals(2)
        composeRule.onAllNodesWithText("com.example.missing").assertCountEquals(0)
    }

    private fun component(name: String) = ComponentName("com.example.$name", "com.example.$name.ShareActivity")
}
