package com.imageshare.app.sharing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.imageshare.app.work.toWorkerJson
import com.imageshare.app.work.withWorkerOverride
import com.imageshare.feature.preset.AlphaFallback
import com.imageshare.feature.preset.DefaultPresets
import com.imageshare.feature.preset.MetadataPolicy
import com.imageshare.feature.preset.OutputFormat
import com.imageshare.feature.preset.Preset
import com.imageshare.feature.preset.ResizeMode
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/** Null preset means automatic defaults. A saved preset is a complete, immutable snapshot. */
data class AppShareConfiguration(
    val preset: Preset? = null,
    val metadata: MetadataPolicy? = null,
    val useGlobalPreset: Boolean = false,
)

class AppShareSettings(private val dataStore: DataStore<Preferences>) {
    suspend fun get(packageName: String): AppShareConfiguration {
        val json = dataStore.data.first()[key(packageName)] ?: return AppShareConfiguration()
        return runCatching {
            val value = JSONObject(json)
            AppShareConfiguration(
                preset = value.optJSONObject("preset")?.let {
                    DefaultPresets.SmallFile.withWorkerOverride(it.toString()).copy(
                        id = value.getString("presetId"),
                        displayName = value.getString("presetName"),
                        builtIn = value.optBoolean("presetBuiltIn", true),
                    )
                },
                metadata = MetadataPolicy.entries.firstOrNull { it.name == value.optString("metadata") },
                useGlobalPreset = value.optBoolean("useGlobalPreset", false),
            )
        }.getOrDefault(AppShareConfiguration())
    }

    suspend fun set(packageName: String, configuration: AppShareConfiguration) {
        dataStore.edit { prefs ->
            if (configuration == AppShareConfiguration()) {
                prefs.remove(key(packageName))
            } else {
                prefs[key(packageName)] = JSONObject().apply {
                    put("useGlobalPreset", configuration.useGlobalPreset)
                    put("metadata", configuration.metadata?.name)
                    configuration.preset?.let {
                        put("preset", JSONObject(it.toWorkerJson()))
                        put("presetId", it.id)
                        put("presetName", it.displayName)
                        put("presetBuiltIn", it.builtIn)
                    }
                }.toString()
            }
        }
    }

    suspend fun resolve(packageName: String, global: Preset, preferGlobal: Boolean = false): Preset {
        val configuration = get(packageName)
        return resolveAppSharePreset(packageName, global,
            if (preferGlobal && configuration.preset == null) configuration.copy(useGlobalPreset = true)
            else configuration)
    }

    private fun key(packageName: String) = stringPreferencesKey("share_config_$packageName")
}

// Product defaults, not claims about receiver upload limits. JPEG is broadly compatible and
// avoids slow target-size searches; transparent images fall back to PNG without a dialog.
internal val messagingPackages = setOf(
    "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web",
    "org.thoughtcrime.securesms", "com.facebook.orca", "com.viber.voip", "jp.naver.line.android",
    "com.discord", "com.google.android.apps.messaging", "com.samsung.android.messaging",
)

internal fun resolveAppSharePreset(
    packageName: String,
    global: Preset,
    configuration: AppShareConfiguration,
): Preset {
    val base = configuration.preset ?: if (configuration.useGlobalPreset || packageName !in messagingPackages) {
        global
    } else {
        val compact = packageName in setOf("com.google.android.apps.messaging", "com.samsung.android.messaging")
        global.copy(
            format = OutputFormat.JPEG,
            resize = ResizeMode.LongEdge(if (compact) 1280 else 2048),
            quality = if (compact) 75 else 85,
            alphaFallback = AlphaFallback.SwitchToPng,
            targetSizeBytes = null,
        )
    }
    return configuration.metadata?.let { base.copy(metadata = it) } ?: base
}
