package com.imageshare.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.imageshare.app.R
import com.imageshare.app.sharing.AppShareConfiguration
import com.imageshare.app.sharing.resolveAppSharePreset
import com.imageshare.feature.preset.MetadataPolicy
import com.imageshare.feature.preset.Preset

@Composable
fun AppShareSettingsDialog(
    target: ResolveInfoEntry,
    configuration: AppShareConfiguration,
    presets: List<Preset>,
    currentPreset: Preset?,
    onDismiss: () -> Unit,
    onSave: (AppShareConfiguration) -> Unit,
) {
    var draft by remember(target.componentName, configuration) { mutableStateOf(configuration) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.smart_share_configure_app, target.displayName)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.app_config_explanation))
                FilterChip(selected = draft.preset == null && !draft.useGlobalPreset,
                    onClick = { draft = draft.copy(preset = null, useGlobalPreset = false) },
                    label = { Text(stringResource(R.string.app_config_automatic)) })
                FilterChip(selected = draft.useGlobalPreset,
                    onClick = { draft = draft.copy(preset = null, useGlobalPreset = true) },
                    label = { Text(stringResource(R.string.app_config_global)) })
                currentPreset?.let { current ->
                    FilterChip(selected = draft.preset == current,
                        onClick = { draft = draft.copy(preset = current, useGlobalPreset = false) },
                        label = { Text(stringResource(R.string.app_config_save_current)) })
                }
                presets.forEach { preset ->
                    FilterChip(selected = draft.preset == preset,
                        onClick = { draft = draft.copy(preset = preset, useGlobalPreset = false) },
                        label = { Text(preset.displayName) })
                }
                Text(stringResource(R.string.app_config_metadata))
                FilterChip(selected = draft.metadata == null,
                    onClick = { draft = draft.copy(metadata = null) },
                    label = { Text(stringResource(R.string.app_config_metadata_inherit)) })
                listOf(
                    MetadataPolicy.StripAll to R.string.metadata_strip_all,
                    MetadataPolicy.PreserveSafe to R.string.app_config_smart_strip,
                    MetadataPolicy.PreserveAll to R.string.metadata_preserve_all,
                ).forEach { (policy, label) ->
                    FilterChip(selected = draft.metadata == policy,
                        onClick = { draft = draft.copy(metadata = policy) },
                        label = { Text(stringResource(label)) })
                }
                currentPreset?.let { global ->
                    PresetSummary(resolveAppSharePreset(target.componentName.packageName, global, draft))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text(stringResource(R.string.app_config_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.app_config_cancel)) } },
    )
}
