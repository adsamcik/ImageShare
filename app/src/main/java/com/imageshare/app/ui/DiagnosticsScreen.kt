package com.imageshare.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.imageshare.app.R
import com.imageshare.app.diagnostics.DiagnosticEvents
import dev.tracebox.Tracebox
import dev.tracebox.ui.compose.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiagnosticsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.diagnostics_title)) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.privacy_policy_back_a11y))
            }
        })
    }) { padding ->
        val handle = Tracebox.current()
        if (handle == null) {
            Text(stringResource(R.string.diagnostics_unavailable), Modifier.padding(padding))
        } else {
            TraceboxDiagnosticsScreen(
                handle = handle,
                modifier = Modifier.padding(padding),
                configuration = TraceboxDiagnosticsUiConfiguration(
                    showHeading = false,
                    primaryAction = TraceboxPrimaryAction.SHARE,
                    packageActions = TraceboxPackageActions(upload = false),
                    advancedControls = TraceboxAdvancedControls(
                        logcatMirroring = false,
                        captureKinds = DiagnosticEvents.defaultPolicy.captures,
                    ),
                    defaultPolicy = DiagnosticEvents.defaultPolicy,
                ),
            )
        }
    }
}
