@file:Suppress(
    "TooManyFunctions",
    "LongParameterList",
    "MaxLineLength",
    "ReturnCount",
    "MagicNumber",
    "SpreadOperator",
    "LongMethod",
    "CyclomaticComplexMethod",
)
@file:android.annotation.SuppressLint("InlinedApi")

package com.imageshare.app.ui

import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox
import dev.tracebox.api.public
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalResources

import android.content.ActivityNotFoundException
import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.verticalScroll
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.imageshare.app.AlphaConflictStrategy
import com.imageshare.app.ComparisonState
import com.imageshare.app.MainViewModel
import com.imageshare.app.EXTRA_SYSTEM_SHARE
import com.imageshare.app.ProcessingState
import com.imageshare.app.R
import com.imageshare.app.SaveStatus
import com.imageshare.app.processing.BatchOrchestrator
import com.imageshare.app.processing.PresetPipeline
import com.imageshare.core.io.SourceItem
import com.imageshare.core.io.RecentUriEntry
import com.imageshare.core.processing.EncodeFormat
import com.imageshare.core.io.rememberOpenDocumentLauncher
import com.imageshare.core.io.rememberPhotoPickerLauncher
import com.imageshare.feature.preset.MetadataPolicy
import com.imageshare.feature.preset.OutputFormat
import com.imageshare.feature.preset.Preset
import com.imageshare.feature.preset.ResizeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.imageshare.app.sharing.messagingPackages
import com.imageshare.app.sharing.AppShareConfiguration

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    launchTargetInterceptor: ((ComponentName) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val sources by viewModel.sources.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val processingState by viewModel.processingState.collectAsState()
    val selectedPreset by viewModel.selectedPreset.collectAsState()
    val effectivePreset by viewModel.effectivePreset.collectAsState()
    val customOverride by viewModel.customOverride.collectAsState()
    val runInBackground by viewModel.runInBackground.collectAsState()
    val autoProcessOnShare by viewModel.autoProcessOnShare.collectAsState()
    val topSharingTargets by viewModel.topSharingTargets.collectAsState()
    val recentsUris by viewModel.recentsUris.collectAsState()
    val shownComparison by viewModel.shownComparison.collectAsState()
    val pendingShareIntent by viewModel.pendingShareIntent.collectAsState()
    val destinationRequest by viewModel.destinationRequest.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var configuringTarget by remember { mutableStateOf<ResolveInfoEntry?>(null) }
    var appConfiguration by remember { mutableStateOf<AppShareConfiguration?>(null) }
    var showLicenses by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var smartChooserVisible by remember { mutableStateOf(false) }
    var shareTargets by remember { mutableStateOf(emptyList<ResolveInfoEntry>()) }
    val picker = rememberPhotoPickerLauncher(
        onResult = viewModel::onPickerResult,
        maxItems = Int.MAX_VALUE,
    )
    val safLauncher = rememberOpenDocumentLauncher(
        onResult = viewModel::onOpenDocumentResult,
    )
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onSaveDocumentResult(
            if (result.resultCode == Activity.RESULT_OK) result.data?.data else null,
        )
    }
    val postNotificationsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onPostNotificationsPermissionResult(granted)
    }

    fun dismissPendingShare() {
        smartChooserVisible = false
        shareTargets = emptyList()
        viewModel.onPendingShareDismissed()
    }
    fun completePendingShareHandoff() {
        smartChooserVisible = false
        shareTargets = emptyList()
        viewModel.onShareTargetLaunched()
    }
    fun showNoShareTargetSnackbar() {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(resources.getString(R.string.share_failed_no_target))
        }
    }

    LaunchedEffect(destinationRequest) {
        if (destinationRequest.isEmpty()) return@LaunchedEffect
        shareTargets = emptyList()
        val probe = Intent(if (destinationRequest.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
            .setType("image/*")
        shareTargets = withContext(Dispatchers.IO) { context.queryShareTargets(probe) }
        viewModel.updateAvailableSharingTargets(shareTargets.initialSlotOrder())
    }
    LaunchedEffect(destinationRequest, shareTargets, topSharingTargets) {
        if (destinationRequest.isNotEmpty() && shareTargets.isNotEmpty() && topSharingTargets.isNotEmpty()) {
            withFrameNanos { }
            viewModel.onDestinationChooserReady()
        }
    }
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.pendingShareIntent.collect { shareIntent ->
                if (shareIntent != null) {
                    val component = shareIntent.component
                    if (component != null) {
                        try {
                            Tracebox.log.performanceSuspend(DiagnosticEvents.HANDOFF, public(false)) {
                                var launchedComponent = component
                                val consumedByTest = launchTargetInterceptor?.invoke(component) == true
                                if (!consumedByTest) {
                                    val compatible = withContext(Dispatchers.IO) {
                                        context.queryShareTargets(Intent(shareIntent).setComponent(null)
                                            .setPackage(component.packageName), deduplicateApps = false)
                                    }
                                    launchedComponent = compatible.firstOrNull { it.componentName == component }?.componentName
                                        ?: compatible.firstOrNull()?.componentName ?: throw ActivityNotFoundException()
                                    context.startActivity(Intent(shareIntent).setComponent(launchedComponent))
                                }
                                viewModel.recordSharingTarget(launchedComponent)
                                completePendingShareHandoff()
                            }
                        } catch (error: ActivityNotFoundException) {
                            Tracebox.log.error(error, DiagnosticEvents.HANDOFF_FAILED)
                            viewModel.onDirectShareFailed()
                            showNoShareTargetSnackbar()
                        } catch (error: SecurityException) {
                            Tracebox.log.error(error, DiagnosticEvents.HANDOFF_FAILED)
                            viewModel.onDirectShareFailed()
                            showNoShareTargetSnackbar()
                        }
                    } else if (shareIntent.getBooleanExtra(EXTRA_SYSTEM_SHARE, false)) {
                        try {
                            Tracebox.log.performance(DiagnosticEvents.HANDOFF, public(true)) {
                                context.startActivity(Intent.createChooser(shareIntent, null))
                            }
                            dismissPendingShare()
                        } catch (error: ActivityNotFoundException) {
                            Tracebox.log.error(error, DiagnosticEvents.HANDOFF_FAILED)
                            dismissPendingShare()
                            showNoShareTargetSnackbar()
                        } catch (error: SecurityException) {
                            Tracebox.log.error(error, DiagnosticEvents.HANDOFF_FAILED)
                            dismissPendingShare()
                            showNoShareTargetSnackbar()
                        }
                    } else {
                        shareTargets = withContext(Dispatchers.IO) { context.queryShareTargets(shareIntent) }
                        viewModel.updateAvailableSharingTargets(shareTargets.initialSlotOrder())
                        smartChooserVisible = true
                    }
                }
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.saveDocumentEvents.collect { intent ->
            runCatching {
                saveDocumentLauncher.launch(intent)
            }.onFailure {
                snackbarHostState.showSnackbar(resources.getString(R.string.save_status_failed))
                viewModel.onSaveDocumentResult(null)
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.saveStatus.collect { status ->
            val message = when (status) {
                SaveStatus.Idle -> null
                SaveStatus.Cancelled -> resources.getString(R.string.save_status_cancelled)
                is SaveStatus.SingleDone -> resources.getString(
                    R.string.save_status_single_done,
                    fileSizeText(context, status.bytes),
                )
                is SaveStatus.BatchDone -> {
                    val count = status.result.succeeded.size
                    if (count > 0) {
                        resources.getQuantityString(R.plurals.save_status_batch_done, count, count)
                    } else {
                        resources.getString(R.string.save_status_failed)
                    }
                }
                is SaveStatus.Failed -> resources.getString(R.string.save_status_failed)
            }
            if (message != null) {
                snackbarHostState.showSnackbar(message)
                viewModel.onSaveStatusShown()
            }
        }
    }
    LaunchedEffect(processingState) {
        val cancelled = processingState as? ProcessingState.Cancelled ?: return@LaunchedEffect
        val count = cancelled.partial.size
        snackbarHostState.showSnackbar(
            resources.getQuantityString(R.plurals.batch_cancelled_partial, count, count),
        )
    }

    if (showDiagnostics) {
        DiagnosticsScreen(onBack = { showDiagnostics = false })
    } else if (showPrivacyPolicy) {
        PrivacyPolicyScreen(onBack = { showPrivacyPolicy = false })
    } else if (showLicenses) {
        LicensesScreen(onBack = { showLicenses = false })
    } else {
        PresetSheet(
            sources = sources,
            presets = presets,
            selectedPreset = selectedPreset,
            effectivePreset = effectivePreset,
            customOverride = customOverride,
            onCustomOverride = viewModel::onCustomOverride,
            runInBackground = runInBackground,
            onRunInBackgroundChanged = viewModel::onRunInBackgroundChanged,
            autoProcessOnShare = autoProcessOnShare,
            onAutoProcessOnShareChanged = viewModel::onAutoProcessOnShareChanged,
            processingState = processingState,
            shownComparison = shownComparison,
            onPresetSelected = viewModel::onPresetSelected,
            onPickFromGallery = {
                viewModel.onPickFromGallery()
                picker.launchMultiple()
            },
            onOpenDocuments = { safLauncher.launchMultiple() },
            onClearSources = viewModel::onClearSources,
            recentsUris = recentsUris,
            onRecentSelected = viewModel::onRecentSelected,
            onRecentRemoved = viewModel::onRecentRemoved,
            onProcessAndShare = {
                if (autoProcessOnShare) viewModel.onChooseDestination()
                else viewModel.onProcessAndShareRequestingNotificationsIfNeeded(
                    postNotificationsGranted = context.hasPostNotificationsPermission(),
                    requestPostNotifications = {
                        postNotificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            },
            onCancelBatch = viewModel::onCancelBatch,
            onShareReadyOutputs = viewModel::onShareReadyOutputs,
            onSaveCopy = viewModel::onSaveCopy,
            onExpandResult = viewModel::onExpandResult,
            onCloseComparison = viewModel::onCloseComparison,
            onAlphaConflictStrategy = viewModel::resolveAlphaConflicts,
            onOpenPrivacyPolicy = { showPrivacyPolicy = true },
            onOpenDiagnostics = { showDiagnostics = true },
            onOpenLicenses = { showLicenses = true },
            snackbarHostState = snackbarHostState,
        )
    }

    if (destinationRequest.isNotEmpty() || (smartChooserVisible && pendingShareIntent != null)) {
        val beforeProcessing = destinationRequest.isNotEmpty()
        SmartShareChooser(
            topTargets = topSharingTargets,
            allTargets = shareTargets,
            onTargetSelected = { componentName ->
                if (beforeProcessing) {
                    viewModel.onDestinationSelected(componentName)
                    return@SmartShareChooser
                }
                val shareIntent = pendingShareIntent ?: return@SmartShareChooser
                runCatching {
                    Tracebox.log.performance(DiagnosticEvents.HANDOFF, public(false)) {
                        val consumedByTest = launchTargetInterceptor?.invoke(componentName) == true
                        if (!consumedByTest) {
                            context.startActivity(Intent(shareIntent).setComponent(componentName))
                        }
                        viewModel.recordSharingTarget(componentName)
                        completePendingShareHandoff()
                    }
                }.onFailure { error ->
                    Tracebox.log.error(error, DiagnosticEvents.HANDOFF_FAILED)
                    dismissPendingShare()
                    error.handleShareLaunchFailure(::showNoShareTargetSnackbar)
                }
            },
            onMoreClicked = {
                if (beforeProcessing) {
                    viewModel.onDestinationChooserDismissed()
                    return@SmartShareChooser
                }
                val shareIntent = pendingShareIntent ?: return@SmartShareChooser
                runCatching {
                    Tracebox.log.performance(DiagnosticEvents.HANDOFF, public(true)) {
                        context.startActivity(Intent.createChooser(shareIntent, null))
                    }
                    // The system chooser does not report whether a target was ultimately used.
                    // Keep these outputs available if the user returns without completing a share.
                    dismissPendingShare()
                }.onFailure { error ->
                    Tracebox.log.error(error, DiagnosticEvents.HANDOFF_FAILED)
                    dismissPendingShare()
                    error.handleShareLaunchFailure(::showNoShareTargetSnackbar)
                }
            },
            onDismiss = {
                viewModel.onDestinationChooserDismissed()
                dismissPendingShare()
            },
            beforeProcessing = beforeProcessing,
            onSystemShare = if (beforeProcessing) { { viewModel.onDestinationSelected(null) } } else null,
            onConfigureTarget = if (beforeProcessing) { component ->
                configuringTarget = shareTargets.firstOrNull { it.componentName == component }
                appConfiguration = null
            } else null,
        )
    }
    LaunchedEffect(configuringTarget) {
        val target = configuringTarget ?: return@LaunchedEffect
        try {
            appConfiguration = viewModel.appConfiguration(target.componentName.packageName)
        } catch (_: java.io.IOException) {
            configuringTarget = null
            snackbarHostState.showSnackbar(resources.getString(R.string.save_status_failed))
        }
    }
    configuringTarget?.let { target ->
        appConfiguration?.let { configuration ->
            AppShareSettingsDialog(
                target = target, configuration = configuration, presets = presets,
                currentPreset = effectivePreset,
                onDismiss = { configuringTarget = null },
                onSave = { updated ->
                    coroutineScope.launch {
                        try {
                            viewModel.saveAppConfiguration(target.componentName.packageName, updated)
                            configuringTarget = null
                        } catch (_: java.io.IOException) {
                            snackbarHostState.showSnackbar(resources.getString(R.string.save_status_failed))
                        }
                    }
                },
            )
        }
    }
}

private fun Throwable.handleShareLaunchFailure(onActivityNotFound: () -> Unit) {
    if (this is ActivityNotFoundException || this is SecurityException) {
        onActivityNotFound()
    } else {
        throw this
    }
}

private fun List<ResolveInfoEntry>.initialSlotOrder(): List<ComponentName> = sortedWith(
    compareBy<ResolveInfoEntry> { if (it.componentName.packageName in messagingPackages) 0 else 1 }
        .thenBy { it.displayName.lowercase() }.thenBy { it.componentName.flattenToString() },
).map { it.componentName }

private fun android.content.Context.hasPostNotificationsPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Suppress("DEPRECATION")
private fun android.content.Context.queryShareTargets(intent: Intent, deduplicateApps: Boolean = true): List<ResolveInfoEntry> =
    Tracebox.log.performance(DiagnosticEvents.TARGET_QUERY) {
        packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                if (activityInfo.packageName == packageName || !activityInfo.exported || !activityInfo.enabled) return@mapNotNull null
                val requiredPermission = activityInfo.permission
                if (requiredPermission != null && checkSelfPermission(requiredPermission) != PackageManager.PERMISSION_GRANTED) {
                    return@mapNotNull null
                }
                ResolveInfoEntry(
                    componentName = ComponentName(activityInfo.packageName, activityInfo.name),
                    displayName = activityInfo.applicationInfo?.loadLabel(packageManager)?.toString()
                        ?: resolveInfo.loadLabel(packageManager)?.toString()
                        ?: activityInfo.loadLabel(packageManager)?.toString()
                        ?: activityInfo.packageName,
                    iconBitmap = null,
                )
            }
            .distinctBy { if (deduplicateApps) it.componentName.packageName else it.componentName.flattenToString() }
    }

internal fun android.graphics.drawable.Drawable.toBitmap(): Bitmap {
    if (this is BitmapDrawable && bitmap != null) return bitmap
    val width = intrinsicWidth.takeIf { it > 0 } ?: 48
    val height = intrinsicHeight.takeIf { it > 0 } ?: 48
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetSheet(
    sources: List<SourceItem>,
    presets: List<Preset>,
    selectedPreset: Preset?,
    effectivePreset: Preset? = selectedPreset,
    customOverride: MainViewModel.CustomOverride? = null,
    onCustomOverride: (MainViewModel.CustomOverride?) -> Unit = {},
    runInBackground: Boolean = false,
    onRunInBackgroundChanged: (Boolean) -> Unit = {},
    autoProcessOnShare: Boolean = false,
    onAutoProcessOnShareChanged: (Boolean) -> Unit = {},
    processingState: ProcessingState,
    shownComparison: ComparisonState? = null,
    onPresetSelected: (String) -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenDocuments: () -> Unit = {},
    onClearSources: () -> Unit = {},
    recentsUris: List<RecentUriEntry> = emptyList(),
    onRecentSelected: (Uri) -> Unit = {},
    onRecentRemoved: (Uri) -> Unit = {},
    onProcessAndShare: () -> Unit,
    onCancelBatch: () -> Unit,
    onShareReadyOutputs: () -> Unit = {},
    onSaveCopy: () -> Unit,
    onExpandResult: (PresetPipeline.Result.Success) -> Unit = {},
    onCloseComparison: () -> Unit = {},
    onAlphaConflictStrategy: (AlphaConflictStrategy) -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenLicenses: () -> Unit = {},
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val isProcessing = processingState is ProcessingState.Running
    val hasSuccessfulResult = when (processingState) {
        is ProcessingState.Done -> processingState.results.any { it is PresetPipeline.Result.Success }
        is ProcessingState.Cancelled -> processingState.partial.isNotEmpty()
        is ProcessingState.Failed -> processingState.partial.isNotEmpty()
        ProcessingState.Idle,
        ProcessingState.IntakeFailed,
        is ProcessingState.Running,
        -> false
    }
    val hasUnresolvedAlphaConflicts = (processingState as? ProcessingState.Done)
        ?.alphaConflictCount
        ?.let { it > 0 }
        ?: false
    val upscaleBlocked = customOverride != null &&
        !customOverride.allowUpscale &&
        sources.any { source -> wouldUpscale(source, customOverride.resize) }
    val coroutineScope = rememberCoroutineScope()
    var overflowMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.top_bar_title)) },
                    actions = {
                        IconButton(onClick = { overflowMenuExpanded = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.licenses_overflow_menu_a11y),
                            )
                        }
                        DropdownMenu(
                            expanded = overflowMenuExpanded,
                            onDismissRequest = { overflowMenuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.diagnostics_title)) },
                                onClick = {
                                    overflowMenuExpanded = false
                                    onOpenDiagnostics()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.privacy_policy_title)) },
                                onClick = {
                                    overflowMenuExpanded = false
                                    onOpenPrivacyPolicy()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.licenses_screen_title)) },
                                onClick = {
                                    overflowMenuExpanded = false
                                    onOpenLicenses()
                                },
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProcessButtons(
                        sources = sources,
                        processEnabled = sources.isNotEmpty() && !isProcessing && !upscaleBlocked,
                        isProcessing = isProcessing,
                        saveEnabled = hasSuccessfulResult,
                        shareEnabled = hasSuccessfulResult && !hasUnresolvedAlphaConflicts,
                        onProcessAndShare = onProcessAndShare,
                        onCancelBatch = onCancelBatch,
                        onShareReadyOutputs = onShareReadyOutputs,
                        onSaveCopy = onSaveCopy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .navigationBarsPadding(),
                    )
                }
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (sources.isEmpty()) {
                    EmptyState(
                        onPickFromGallery = onPickFromGallery,
                        onOpenDocuments = onOpenDocuments,
                        recentsUris = recentsUris,
                        onRecentSelected = onRecentSelected,
                        onRecentRemoved = onRecentRemoved,
                    )
                    StatusLine(processingState)
                } else {
                    SourcesSection(
                        sources = sources,
                        enabled = !isProcessing,
                        onAddImages = onPickFromGallery,
                        onClearSources = onClearSources,
                    )
                    PresetsSection(presets, selectedPreset, onPresetSelected, enabled = !isProcessing)
                    effectivePreset?.let { PresetSummary(it) }
                    selectedPreset?.let {
                        Text(stringResource(R.string.resize_section_title), style = MaterialTheme.typography.titleMedium)
                        CustomDimensionsCard(
                            sources = sources,
                            preset = it,
                            customOverride = customOverride,
                            onCustomOverride = onCustomOverride,
                            enabled = !isProcessing,
                        )
                    }
                    if (upscaleBlocked) {
                        Text(
                            text = stringResource(R.string.upscale_blocked_warning),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("upscale-warning"),
                        )
                    }
                    AdvancedSection(
                        runInBackground = runInBackground,
                        onRunInBackgroundChanged = onRunInBackgroundChanged,
                        autoProcessOnShare = autoProcessOnShare,
                        onAutoProcessOnShareChanged = onAutoProcessOnShareChanged,
                    )
                    StatusLine(processingState)
                    ResultSummary(
                        processingState = processingState,
                        effectiveMetadata = effectivePreset?.metadata ?: selectedPreset?.metadata ?: MetadataPolicy.StripAll,
                        onExpandResult = onExpandResult,
                    )
                }
            }
        }
    }

    if (shownComparison != null) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f),
        ) {
            ComparisonScreen(
                before = shownComparison.before,
                after = shownComparison.after,
                onClose = onCloseComparison,
            )
        }
    }

    val done = processingState as? ProcessingState.Done
    if (done != null && done.alphaConflictCount > 0) {
        val skippedMessage = quantityStringResource(
            R.plurals.alpha_skipped_count,
            done.alphaConflictCount,
            done.alphaConflictCount,
        )
        val onSkip = {
            onAlphaConflictStrategy(AlphaConflictStrategy.Skip)
            coroutineScope.launch { snackbarHostState.showSnackbar(skippedMessage) }
            Unit
        }
        AlphaConflictDialog(
            count = done.alphaConflictCount,
            onUseWhite = { onAlphaConflictStrategy(AlphaConflictStrategy.UseWhiteBackground) },
            onSwitchToPng = { onAlphaConflictStrategy(AlphaConflictStrategy.SwitchToPng) },
            onSkip = onSkip,
        )
    }
}

@Composable
private fun AdvancedSection(
    runInBackground: Boolean,
    onRunInBackgroundChanged: (Boolean) -> Unit,
    autoProcessOnShare: Boolean,
    onAutoProcessOnShareChanged: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.advanced_section_title), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = runInBackground,
                    role = Role.Switch,
                    onValueChange = onRunInBackgroundChanged,
                )
                .semantics(mergeDescendants = true) { }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.run_in_background), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.run_in_background_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Switch(checked = runInBackground, onCheckedChange = null)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = autoProcessOnShare,
                    role = Role.Switch,
                    onValueChange = onAutoProcessOnShareChanged,
                )
                .semantics(mergeDescendants = true) {
                    stateDescription = if (autoProcessOnShare) "On" else "Off"
                }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.auto_process_on_share), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.auto_process_on_share_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Switch(checked = autoProcessOnShare, onCheckedChange = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmptyState(
    onPickFromGallery: () -> Unit,
    onOpenDocuments: () -> Unit,
    recentsUris: List<RecentUriEntry>,
    onRecentSelected: (Uri) -> Unit,
    onRecentRemoved: (Uri) -> Unit,
) {
    val pickLabel = stringResource(R.string.pick_from_gallery)
    val openDocumentsLabel = stringResource(R.string.open_documents_button)
    val openDocumentsTooltip = stringResource(R.string.open_documents_tooltip)
    val emptyStateDescription = stringResource(R.string.empty_state_description)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = emptyStateDescription },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_add_photo_alternate),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(80.dp)
                .padding(bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.empty_state_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.empty_state_hint),
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onPickFromGallery,
            modifier = Modifier.semantics { contentDescription = pickLabel },
        ) {
            Text(pickLabel)
        }
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(openDocumentsTooltip) } },
            state = rememberTooltipState(),
        ) {
            Box {
                OutlinedButton(
                    onClick = onOpenDocuments,
                    modifier = Modifier
                        .testTag("open-documents-button"),
                ) {
                    Text(openDocumentsLabel)
                }
            }
        }
        if (recentsUris.isNotEmpty()) {
            RecentsSection(
                recentsUris = recentsUris,
                onRecentSelected = onRecentSelected,
                onRecentRemoved = onRecentRemoved,
            )
        }
    }
}

@Composable
private fun RecentsSection(
    recentsUris: List<RecentUriEntry>,
    onRecentSelected: (Uri) -> Unit,
    onRecentRemoved: (Uri) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.recents_section_title), style = MaterialTheme.typography.titleMedium)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .testTag("recents-list"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(recentsUris) { index, entry ->
                RecentUriChip(
                    entry = entry,
                    index = index + 1,
                    onSelected = { onRecentSelected(entry.uri) },
                    onRemoved = { onRecentRemoved(entry.uri) },
                )
            }
        }
    }
}

@Composable
private fun RecentUriChip(
    entry: RecentUriEntry,
    index: Int,
    onSelected: () -> Unit,
    onRemoved: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val imageRequest = remember(entry.uri) {
        ImageRequest.Builder(context)
            .data(entry.uri)
            .size(120, 120)
            .precision(Precision.INEXACT)
            .crossfade(true)
            .build()
    }
    val chipDescription = entry.displayName?.let { displayName ->
        stringResource(R.string.recents_chip_a11y, displayName)
    } ?: stringResource(R.string.recents_chip_a11y_indexed, index)
    val chipActionLabel = stringResource(R.string.recents_chip_action_label)
    val removeDescription = stringResource(R.string.recents_remove_a11y)
    val displayName = entry.displayName ?: stringResource(R.string.unnamed_image)

    Column(
        modifier = Modifier
            .width(88.dp)
            .heightIn(min = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.width(88.dp),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = chipDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(72.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(
                        onClickLabel = chipActionLabel,
                        onClick = { onSelected() },
                    )
                    .semantics { role = Role.Button },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .size(32.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.Center),
                ) {}
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = removeDescription,
                            onClick = onRemoved,
                        )
                        .semantics {
                            role = Role.Button
                            contentDescription = removeDescription
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Text(
            text = displayName,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .width(88.dp)
                .padding(top = 4.dp),
        )
    }
}

@Composable
private fun SourcesSection(
    sources: List<SourceItem>,
    enabled: Boolean,
    onAddImages: () -> Unit,
    onClearSources: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.sources_title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onAddImages,
                    enabled = enabled,
                    modifier = Modifier.testTag("add-images-button"),
                ) {
                    Text(stringResource(R.string.add_images))
                }
                TextButton(
                    onClick = onClearSources,
                    enabled = enabled,
                    modifier = Modifier.testTag("clear-sources-button"),
                ) {
                    Text(stringResource(R.string.clear_sources))
                }
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                // CRITICAL: this cap is load-bearing because PresetSheet's parent Column
                // is vertically scrollable and gives nested LazyColumn infinite max height.
                .heightIn(max = 180.dp)
                .testTag("source-list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sources) { source ->
                SourceRow(source)
            }
        }
    }
}
@Composable
private fun SourceRow(source: SourceItem) {
    val name = source.displayName ?: stringResource(R.string.unnamed_image)
    val description = "$name, ${accessibleDimensionsText(source)}, ${accessibleFileSizeText(source.sizeBytes)}"
    val details = stringResource(R.string.source_detail_summary, dimensionsText(source), fileSizeText(source.sizeBytes))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(name)
        Text(details)
    }
}

@Composable
private fun PresetsSection(
    presets: List<Preset>,
    selectedPreset: Preset?,
    onPresetSelected: (String) -> Unit,
    enabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.preset_title), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .testTag("preset-chips"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { preset ->
                val isSelected = preset.id == selectedPreset?.id
                val selectedState = stringResource(R.string.chip_state_selected)
                val notSelectedState = stringResource(R.string.chip_state_not_selected)
                FilterChip(
                    selected = isSelected,
                    onClick = { onPresetSelected(preset.id) },
                    enabled = enabled,
                    label = { Text(preset.displayName) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics(mergeDescendants = true) {
                            stateDescription = if (isSelected) selectedState else notSelectedState
                        },
                )
            }
        }
    }
}

@Composable
internal fun PresetSummary(preset: Preset) {
    val description = stringResource(
        R.string.selected_preset_content_description,
        preset.displayName,
        presetSummaryText(preset, accessible = true),
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(presetSummaryText(preset))
            Text(stringResource(R.string.metadata_summary, preset.metadata.displayText()))
        }
    }
}

@Composable
private fun StatusLine(processingState: ProcessingState) {
    when (processingState) {
        ProcessingState.Idle -> return
        ProcessingState.IntakeFailed -> {
            val text = stringResource(R.string.status_intake_failed)
            Text(text = text, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = text })
        }
        is ProcessingState.Running -> BatchProgressStatus(processingState.progress)
        is ProcessingState.Done -> {
            val text = stringResource(
                R.string.status_done,
                processingState.results.count { it is PresetPipeline.Result.Success },
                processingState.results.count { it is PresetPipeline.Result.Failure },
            )
            Text(text = text, modifier = Modifier.semantics { contentDescription = text })
        }
        is ProcessingState.Cancelled -> {
            val text = quantityStringResource(
                R.plurals.batch_cancelled_partial,
                processingState.partial.size,
                processingState.partial.size,
            )
            Text(text = text, modifier = Modifier.semantics { contentDescription = text })
        }
        is ProcessingState.Failed -> {
            val text = stringResource(R.string.status_background_failed)
            Text(text = text, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { contentDescription = text })
        }
    }
}

@Composable
private fun BatchProgressStatus(progress: BatchOrchestrator.BatchProgress) {
    val fraction = if (progress.total == 0) 1f else progress.completed.toFloat() / progress.total.toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                // CRITICAL: this cap is load-bearing because PresetSheet's parent Column
                // is vertically scrollable and gives nested LazyColumn infinite max height.
                .heightIn(max = 200.dp)
                .testTag("batch-progress-list"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(progress.items) { item ->
                BatchProgressRow(item)
            }
        }
    }
}

@Composable
private fun BatchProgressRow(item: BatchOrchestrator.BatchProgress.Item) {
    val name = item.source.displayName ?: stringResource(R.string.unnamed_image)
    val status = itemStatusText(item.state)
    val color = when (item.state) {
        BatchOrchestrator.ItemState.Pending,
        BatchOrchestrator.ItemState.Cancelled,
        -> MaterialTheme.colorScheme.outline
        is BatchOrchestrator.ItemState.Running -> MaterialTheme.colorScheme.primary
        is BatchOrchestrator.ItemState.Done -> MaterialTheme.colorScheme.secondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "$name, $status" },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(name, modifier = Modifier.weight(1f))
        Text(
            text = status,
            color = color,
            fontStyle = if (item.state == BatchOrchestrator.ItemState.Cancelled) FontStyle.Italic else FontStyle.Normal,
        )
    }
}

@Composable
private fun itemStatusText(state: BatchOrchestrator.ItemState): String = when (state) {
    BatchOrchestrator.ItemState.Pending -> stringResource(R.string.batch_item_queued)
    is BatchOrchestrator.ItemState.Running -> stringResource(R.string.batch_item_running, stringForStep(state.step))
    is BatchOrchestrator.ItemState.Done -> stringResource(R.string.batch_item_done)
    BatchOrchestrator.ItemState.Cancelled -> stringResource(R.string.batch_item_cancelled)
}

@Composable
private fun ResultSummary(
    processingState: ProcessingState,
    effectiveMetadata: MetadataPolicy,
    onExpandResult: (PresetPipeline.Result.Success) -> Unit,
) {
    val done = processingState as? ProcessingState.Done ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        done.results.forEach { result ->
            when (result) {
                is PresetPipeline.Result.Success -> BeforeAfterCard(
                    result = result,
                    effectiveMetadata = effectiveMetadata,
                    onExpandTapped = { onExpandResult(result) },
                )
                is PresetPipeline.Result.Failure -> Card(modifier = Modifier.fillMaxWidth()) {
                    FailureResult(result)
                }
            }
        }
    }
}

@Composable
private fun FailureResult(result: PresetPipeline.Result.Failure) {
    val message = stringResource(
        R.string.failure_result_summary,
        result.before.displayName ?: stringResource(R.string.image_fallback),
        result.cause.message ?: result.cause::class.java.simpleName,
    )
    Row(
        modifier = Modifier
            .padding(12.dp)
            .semantics(mergeDescendants = true) { contentDescription = message },
    ) {
        Text(stringResource(R.string.warning_indicator), color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.width(8.dp))
        Text(message, color = MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProcessButtons(
    sources: List<SourceItem>,
    processEnabled: Boolean,
    isProcessing: Boolean,
    saveEnabled: Boolean,
    shareEnabled: Boolean,
    onProcessAndShare: () -> Unit,
    onCancelBatch: () -> Unit,
    onShareReadyOutputs: () -> Unit = {},
    onSaveCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val processDescription = stringResource(R.string.process_and_share_description)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sources.isNotEmpty()) {
            val totalBytes = sources.mapNotNull { it.sizeBytes }.sum()
            val summaryText = if (totalBytes > 0L) {
                quantityStringResource(
                    R.plurals.process_summary,
                    sources.size,
                    sources.size,
                    fileSizeText(totalBytes),
                )
            } else {
                quantityStringResource(
                    R.plurals.process_summary_unknown_size,
                    sources.size,
                    sources.size,
                )
            }
            Text(
                text = summaryText,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onProcessAndShare,
                enabled = processEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("process-share-button")
                    .semantics { contentDescription = processDescription },
            ) {
                Text(stringResource(R.string.process_and_share))
            }
            if (isProcessing) {
                val cancelDescription = stringResource(R.string.cancel_batch_description)
                OutlinedButton(
                    onClick = onCancelBatch,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cancel-batch-button")
                        .semantics { contentDescription = cancelDescription },
                ) {
                    Text(stringResource(R.string.cancel_batch))
                }
            }
        }
        val shareReadyDescription = stringResource(R.string.share_ready_description)
        if (shareEnabled) {
            Button(
                onClick = onShareReadyOutputs,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share-ready-button")
                    .semantics { contentDescription = shareReadyDescription },
            ) {
                Text(stringResource(R.string.share_ready))
            }
        }
        val saveCopyDescription = stringResource(R.string.save_copy_description)
        val saveCopyDisabledHint = stringResource(R.string.save_copy_disabled_no_results)
        val saveCopyA11yDescription = if (saveEnabled) {
            saveCopyDescription
        } else {
            "$saveCopyDescription. $saveCopyDisabledHint."
        }
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
                PlainTooltip {
                    Text(
                        if (saveEnabled) {
                            saveCopyDescription
                        } else {
                            saveCopyDisabledHint
                        },
                    )
                }
            },
            state = rememberTooltipState(),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onSaveCopy,
                    enabled = saveEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = saveCopyA11yDescription },
                ) {
                    Text(stringResource(R.string.save_copy))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlphaConflictDialog(
    count: Int,
    onUseWhite: () -> Unit,
    onSwitchToPng: () -> Unit,
    onSkip: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(stringResource(R.string.alpha_conflict_title)) },
        text = { Text(quantityStringResource(R.plurals.alpha_conflict_count, count, count)) },
        confirmButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onUseWhite) {
                    Text(stringResource(R.string.alpha_use_white))
                }
                TextButton(onClick = onSwitchToPng) {
                    Text(stringResource(R.string.alpha_switch_png))
                }
                TextButton(onClick = onSkip) {
                    Text(stringResource(R.string.alpha_skip))
                }
            }
        },
    )
}

@Composable
private fun stringForStep(step: PresetPipeline.Step): String = when (step) {
    PresetPipeline.Step.Decoding -> stringResource(R.string.step_decoding)
    PresetPipeline.Step.Resizing -> stringResource(R.string.step_resizing)
    PresetPipeline.Step.Encoding -> stringResource(R.string.step_encoding)
    PresetPipeline.Step.ApplyingMetadata -> stringResource(R.string.step_applying_metadata)
    PresetPipeline.Step.Storing -> stringResource(R.string.step_storing)
}

@Composable
private fun presetSummaryText(preset: Preset, accessible: Boolean = false): String {
    return stringResource(
        R.string.preset_summary,
        stringResource(R.string.format_summary, formatLabel(preset.format, accessible)),
        resizeText(preset.resize, accessible),
    )
}

@Composable
private fun resizeText(resize: ResizeMode, accessible: Boolean = false): String = when (resize) {
    is ResizeMode.LongEdge -> if (accessible) {
        stringResource(R.string.long_edge_summary_accessible, resize.pixels)
    } else {
        stringResource(R.string.long_edge_summary, resize.pixels)
    }
    is ResizeMode.Exact -> if (accessible) {
        stringResource(R.string.exact_resize_summary_accessible, resize.width, resize.height)
    } else {
        stringResource(R.string.exact_resize_summary, resize.width, resize.height)
    }
    is ResizeMode.Percentage -> stringResource(R.string.percentage_resize_summary, resize.pct)
    ResizeMode.Original -> stringResource(R.string.original_size_summary)
}

@Composable
private fun MetadataPolicy.displayText(): String = when (this) {
    MetadataPolicy.StripAll -> stringResource(R.string.metadata_strip_all)
    MetadataPolicy.PreserveSafe -> stringResource(R.string.metadata_preserve_safe)
    MetadataPolicy.PreserveAll -> stringResource(R.string.metadata_preserve_all)
}

@Composable
private fun formatLabel(format: OutputFormat, accessible: Boolean = false): String = when (format) {
    OutputFormat.JPEG -> stringResource(if (accessible) R.string.output_format_jpeg_accessible else R.string.output_format_jpeg)
    OutputFormat.PNG -> stringResource(if (accessible) R.string.output_format_png_accessible else R.string.output_format_png)
    OutputFormat.WEBP_LOSSY -> {
        stringResource(if (accessible) R.string.output_format_webp_lossy_accessible else R.string.output_format_webp_lossy)
    }
    OutputFormat.WEBP_LOSSLESS -> {
        stringResource(if (accessible) R.string.output_format_webp_lossless_accessible else R.string.output_format_webp_lossless)
    }
}

@Composable
private fun formatLabel(format: EncodeFormat, accessible: Boolean = false): String = when (format) {
    EncodeFormat.JPEG -> stringResource(if (accessible) R.string.output_format_jpeg_accessible else R.string.output_format_jpeg)
    EncodeFormat.PNG -> stringResource(if (accessible) R.string.output_format_png_accessible else R.string.output_format_png)
    EncodeFormat.WEBP_LOSSY -> {
        stringResource(if (accessible) R.string.output_format_webp_lossy_accessible else R.string.output_format_webp_lossy)
    }
    EncodeFormat.WEBP_LOSSLESS -> {
        stringResource(if (accessible) R.string.output_format_webp_lossless_accessible else R.string.output_format_webp_lossless)
    }
    EncodeFormat.HEIF -> stringResource(if (accessible) R.string.output_format_heif_accessible else R.string.output_format_heif)
    EncodeFormat.AVIF -> stringResource(if (accessible) R.string.output_format_avif_accessible else R.string.output_format_avif)
}

@Composable
private fun quantityStringResource(id: Int, quantity: Int, vararg formatArgs: Any): String {
    val resources = LocalContext.current.resources
    return resources.getQuantityString(id, quantity, *formatArgs)
}
