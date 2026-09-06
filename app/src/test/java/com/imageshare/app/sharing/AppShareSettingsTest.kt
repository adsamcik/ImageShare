package com.imageshare.app.sharing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.imageshare.feature.preset.AlphaFallback
import com.imageshare.feature.preset.DefaultPresets
import com.imageshare.feature.preset.MetadataPolicy
import com.imageshare.feature.preset.OutputFormat
import com.imageshare.feature.preset.ResizeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppShareSettingsTest {
    @Test fun messagingDefaultsUseSinglePassAndRetainGlobalPrivacyChoice() {
        messagingPackages.forEach { app ->
            val preset = resolveAppSharePreset(app, DefaultPresets.Email.copy(metadata = MetadataPolicy.PreserveSafe),
                AppShareConfiguration())
            assertEquals(OutputFormat.JPEG, preset.format)
            assertEquals(AlphaFallback.SwitchToPng, preset.alphaFallback)
            assertEquals(MetadataPolicy.PreserveSafe, preset.metadata)
            assertNull(preset.targetSizeBytes)
        }
    }

    @Test fun unknownAppsAndExplicitGlobalChoiceUseConfiguredPreset() {
        val global = DefaultPresets.Email
        assertEquals(global, resolveAppSharePreset("com.example.other", global, AppShareConfiguration()))
        assertEquals(global, resolveAppSharePreset("com.whatsapp", global, AppShareConfiguration(useGlobalPreset = true)))
    }

    @Test fun savesFullSnapshotAndMetadataPerPackageAcrossRestart() = runTest {
        val store = MemoryStore()
        val settings = AppShareSettings(store)
        val snapshot = DefaultPresets.SocialUpload.copy(resize = ResizeMode.Exact(640, 480), quality = 81, builtIn = false)
        val configuration = AppShareConfiguration(snapshot, MetadataPolicy.StripAll)
        settings.set("com.whatsapp", configuration)
        val restarted = AppShareSettings(store)
        assertEquals(configuration, restarted.get("com.whatsapp"))
        assertEquals(snapshot.copy(metadata = MetadataPolicy.StripAll), restarted.resolve("com.whatsapp", DefaultPresets.Email))
        assertEquals(AppShareConfiguration(), restarted.get("org.thoughtcrime.securesms"))
        restarted.set("com.whatsapp", AppShareConfiguration())
        assertEquals(AppShareConfiguration(), restarted.get("com.whatsapp"))
    }

    @Test fun newInstallUsesOneTapAndExplicitOptOutIsPreserved() = runTest {
        val store = MemoryStore()
        val settings = AutoProcessOnShareSettings(store)
        assertEquals(true, settings.isEnabled())
        settings.setEnabled(false)
        assertEquals(false, AutoProcessOnShareSettings(store).isEnabled())
    }

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
}
