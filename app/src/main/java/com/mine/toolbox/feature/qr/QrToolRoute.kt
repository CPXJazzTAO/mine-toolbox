package com.mine.toolbox.feature.qr

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mine.toolbox.R
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import com.mine.toolbox.feature.qr.domain.QrMatrix
import java.io.OutputStream

internal object QrPermissionClassifier {
    fun isPermanentDenial(requestedBefore: Boolean, shouldShowRationale: Boolean): Boolean =
        requestedBefore && !shouldShowRationale
}

internal object QrSaveCoordinator {
    fun writeIfCurrent(
        snapshot: QrGeneratedResult,
        current: QrGeneratedResult?,
        output: OutputStream,
        exporter: QrImageExporter,
    ): QrExportResult<Unit>? = if (snapshot === current) exporter.writePng(snapshot.matrix, output) else null
}

data class QrRouteSystemActions(
    val copy: (Context, String) -> Unit = QrSystemActions::copyText,
    val startActivity: (Context, Intent) -> Unit = { context, intent -> context.startActivity(intent) },
)

@Composable
fun QrToolRoute(
    routeActions: QrRouteSystemActions = QrRouteSystemActions(),
    exporter: QrImageExporter = remember { QrImageExporter() },
    qrViewModel: QrToolViewModel = viewModel(factory = remember {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                QrToolViewModel(DefaultQrProcessor()) as T
        }
    }),
    scanner: @Composable (Boolean, () -> Unit, (String) -> Unit, () -> Unit) -> Unit =
        { active, ready, result, error ->
            QrScannerView(active, ready, result, { error() })
        },
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by qrViewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var requestedBefore by remember { mutableStateOf(false) }
    var saveSnapshot by remember { mutableStateOf<QrGeneratedResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val permanent = !granted && QrPermissionClassifier.isPermanentDenial(
            requestedBefore,
            androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(context.findActivity(), Manifest.permission.CAMERA),
        )
        requestedBefore = true
        qrViewModel.onPermissionResult(granted, permanent)
    }
    val documentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val snapshot = saveSnapshot
        saveSnapshot = null
        if (uri != null && snapshot != null && qrViewModel.uiState.value.generated === snapshot) {
            val result = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()?.let {
                QrSaveCoordinator.writeIfCurrent(snapshot, qrViewModel.uiState.value.generated, it, exporter)
            }
            if (result !is QrExportResult.Success) errorMessage = context.getString(R.string.qr_action_failed)
        }
    }
    LaunchedEffect(errorMessage) { errorMessage?.let { snackbar.showSnackbar(it); errorMessage = null } }
    DisposableEffect(qrViewModel) { onDispose { qrViewModel.cancelWork() } }
    DisposableEffect(lifecycleOwner, qrViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (
                event == Lifecycle.Event.ON_RESUME &&
                qrViewModel.uiState.value.scanState == ScanState.PERMISSION_BLOCKED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            ) {
                qrViewModel.startScan(hasPermission = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    QrToolScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is QrToolAction.SelectTab -> qrViewModel.selectTab(action.tab)
                is QrToolAction.UpdateInput -> qrViewModel.updateInput(action.input)
                QrToolAction.Generate -> qrViewModel.generate()
                QrToolAction.CopyGenerated -> state.generated?.takeIf { it.text == state.input }?.let { routeActions.copy(context, it.text) }
                QrToolAction.SaveImage -> state.generated?.takeIf { it.text == state.input }?.let { saveSnapshot = it; documentLauncher.launch("qr-code.png") }
                QrToolAction.ShareImage -> state.generated?.takeIf { it.text == state.input }?.let {
                    when (val result = exporter.createShareFile(context, it.matrix)) {
                        is QrExportResult.Success -> routeActions.startActivity(context, Intent.createChooser(QrSystemActions.shareIntent(result.value), null))
                        is QrExportResult.Failure -> errorMessage = context.getString(R.string.qr_action_failed)
                    }
                }
                QrToolAction.StartScan, QrToolAction.RetryPermission -> {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    qrViewModel.startScan(granted)
                    if (!granted) permissionLauncher.launch(Manifest.permission.CAMERA)
                }
                QrToolAction.OpenSettings -> routeActions.startActivity(context, QrSystemActions.appSettingsIntent(context.packageName))
                QrToolAction.CopyScanned -> state.scanResult?.let { routeActions.copy(context, it.text) }
                QrToolAction.OpenScannedLink -> state.scanResult?.let { QrSystemActions.viewIntent(it.text) }?.let { routeActions.startActivity(context, it) }
                QrToolAction.ContinueScanning -> qrViewModel.continueScanning()
                QrToolAction.DismissScanResult -> qrViewModel.selectTab(QrTab.GENERATE)
            }
        },
        scannerContent = {
            scanner(state.cameraRequested, qrViewModel::onCameraReady, qrViewModel::onScanResult, qrViewModel::onCameraError)
        },
    )
    SnackbarHost(snackbar)
}

private tailrec fun Context.findActivity(): android.app.Activity = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> error("Activity context required")
}
