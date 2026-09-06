package com.imageshare.app.ui

import android.content.ComponentName
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.imageshare.app.sharing.AppShareConfiguration
import com.imageshare.feature.preset.DefaultPresets
import com.imageshare.feature.preset.MetadataPolicy
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppShareSettingsDialogTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun savesAppPresetAndOptionalSmartStrippingWithoutStartingShare() {
        var saved: AppShareConfiguration? = null
        composeRule.setContent {
            AppShareSettingsDialog(
                ResolveInfoEntry(ComponentName("com.whatsapp", "ShareActivity"), "WhatsApp", null),
                AppShareConfiguration(), DefaultPresets.ALL, DefaultPresets.SmallFile,
                onDismiss = {}, onSave = { saved = it },
            )
        }
        composeRule.onNodeWithText("Email").performScrollTo().performClick()
        composeRule.onNodeWithText("Smart strip: keep safe details, remove location and identifiers")
            .performScrollTo().performClick()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals(DefaultPresets.Email, saved?.preset)
        assertEquals(MetadataPolicy.PreserveSafe, saved?.metadata)
    }
}
