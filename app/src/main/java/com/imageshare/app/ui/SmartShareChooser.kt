@file:Suppress("LongParameterList", "LongMethod", "MatchingDeclarationName", "MaxLineLength", "MagicNumber")

package com.imageshare.app.ui

import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox

import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.imageshare.app.R
import com.imageshare.app.sharing.SharingTarget

data class ResolveInfoEntry(
    val componentName: ComponentName,
    val displayName: String,
    val iconBitmap: ImageBitmap?,
)

@Composable
fun SmartShareChooser(
    topTargets: List<SharingTarget>,
    allTargets: List<ResolveInfoEntry>,
    onTargetSelected: (ComponentName) -> Unit,
    onMoreClicked: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    beforeProcessing: Boolean = false,
    onConfigureTarget: ((ComponentName) -> Unit)? = null,
    onSystemShare: (() -> Unit)? = null,
) {
    val displayNames = remember(allTargets) { allTargets.associate { it.componentName to it.displayName } }
    val availableComponents = remember(allTargets) { allTargets.map { it.componentName }.toSet() }
    val recentTargets = remember(topTargets, availableComponents) {
        topTargets.filter { it.componentName in availableComponents }.take(5)
    }
    val sortedTargets = remember(allTargets) { allTargets.sortedBy { it.displayName.lowercase() } }
    val moreOptionsContentDescription = stringResource(
        if (beforeProcessing) R.string.smart_share_review_settings else R.string.smart_share_more_options_a11y,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 8.dp).testTag("smart-share-chooser"),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.smart_share_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (beforeProcessing) Text(stringResource(R.string.smart_share_one_tap_hint))
                if (recentTargets.isNotEmpty()) {
                    Text(stringResource(R.string.smart_share_recently_used), style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        recentTargets.forEach { target ->
                            val displayName = displayNames[target.componentName] ?: target.componentName.packageName
                            val targetDescription = stringResource(
                                R.string.smart_share_target_previous_a11y,
                                displayName,
                                target.count,
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .combinedClickable(
                                        onClick = { onTargetSelected(target.componentName) },
                                        onLongClick = onConfigureTarget?.let { configure -> { configure(target.componentName) } },
                                    )
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = targetDescription
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                TargetIcon(allTargets.first { it.componentName == target.componentName })
                                Text(displayName, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        // Reserve all five columns so learning another app cannot move existing icons.
                        repeat(5 - recentTargets.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                Text(stringResource(R.string.smart_share_all_apps), style = MaterialTheme.typography.titleSmall)
                LazyColumn(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .testTag("smart-share-all-apps"),
                ) {
                    items(
                        sortedTargets,
                        key = { it.componentName.flattenToString() },
                    ) { target ->
                        ShareTargetRow(target = target, onTargetSelected = onTargetSelected,
                            onConfigureTarget = onConfigureTarget)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onMoreClicked,
                modifier = Modifier.semantics {
                    contentDescription = moreOptionsContentDescription
                },
            ) {
                Text(stringResource(if (beforeProcessing) R.string.smart_share_review_settings else R.string.smart_share_more))
            }
        },
        dismissButton = {
            onSystemShare?.let { share ->
                TextButton(onClick = share) { Text(stringResource(R.string.smart_share_system)) }
            }
        },
    )
}

@Composable
private fun ShareTargetRow(
    target: ResolveInfoEntry,
    onTargetSelected: (ComponentName) -> Unit,
    onConfigureTarget: ((ComponentName) -> Unit)?,
) {
    val targetContentDescription = stringResource(R.string.smart_share_target_a11y, target.displayName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("smart-share-all-app-row")
            .clickable { onTargetSelected(target.componentName) }
            .semantics(mergeDescendants = true) {
                contentDescription = targetContentDescription
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TargetIcon(target)
        Spacer(Modifier.width(12.dp))
        Text(target.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        onConfigureTarget?.let { configure ->
            IconButton(onClick = { configure(target.componentName) }) {
                Icon(Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.smart_share_configure_app, target.displayName))
            }
        }
    }
}

/** Only visible rows load icons; package discovery never waits for every installed app icon. */
@Composable
private fun TargetIcon(target: ResolveInfoEntry) {
    val context = LocalContext.current
    val icon by produceState(target.iconBitmap, target.componentName) {
        if (value == null) value = withContext(Dispatchers.IO) {
            runCatching {
                Tracebox.log.performance(DiagnosticEvents.ICON) {
                    context.packageManager.getApplicationIcon(target.componentName.packageName).toBitmap().asImageBitmap()
                }
            }.getOrNull()
        }
    }
    icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(32.dp)) }
        ?: Spacer(Modifier.size(32.dp))
}
