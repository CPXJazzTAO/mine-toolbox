package com.mine.toolbox.feature.qr

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mine.toolbox.R
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object QrPermissionClassifier {
    fun isPermanentDenial(requestedBefore: Boolean, shouldShowRationale: Boolean): Boolean =
        requestedBefore && !shouldShowRationale
}

internal enum class QrRouteError { SYSTEM_ACTION_FAILED, EXPORT_FAILED }

internal class QrRouteSession : ViewModel() {
    private var completedPermissionRequest = false
    private var permissionRequestInFlight = false
    private var permissionHandler: ((Boolean, Boolean) -> Unit)? = null
    private var documentHandler: ((Uri?) -> Unit)? = null
    private var pendingPermission: Pair<Boolean, Boolean>? = null
    private var pendingDocument: Uri? = null
    private var hasPendingDocument = false

    fun attach(
        onPermissionRequestPending: () -> Unit,
        onPermissionResult: (granted: Boolean, requestedBefore: Boolean) -> Unit,
        onDocumentResult: (Uri?) -> Unit,
    ) {
        permissionHandler = onPermissionResult
        documentHandler = onDocumentResult
        if (permissionRequestInFlight || pendingPermission != null) onPermissionRequestPending()
        pendingPermission?.let { (granted, requestedBefore) ->
            pendingPermission = null
            onPermissionResult(granted, requestedBefore)
        }
        if (hasPendingDocument) {
            val result = pendingDocument
            pendingDocument = null
            hasPendingDocument = false
            onDocumentResult(result)
        }
    }

    fun detach() {
        permissionHandler = null
        documentHandler = null
    }

    fun beginPermissionRequest(): Boolean {
        if (permissionRequestInFlight) return false
        permissionRequestInFlight = true
        return true
    }

    fun deliverPermissionResult(granted: Boolean) {
        if (!permissionRequestInFlight) return
        permissionRequestInFlight = false
        val requestedBefore = completedPermissionRequest
        completedPermissionRequest = true
        permissionHandler?.invoke(granted, requestedBefore)
            ?: run { pendingPermission = granted to requestedBefore }
    }

    fun deliverDocumentResult(uri: Uri?) {
        documentHandler?.invoke(uri) ?: run {
            pendingDocument = uri
            hasPendingDocument = true
        }
    }
}

internal object QrSaveCoordinator {
    fun writeCurrent(
        snapshot: QrGeneratedResult,
        current: () -> QrGeneratedResult?,
        openOutput: () -> OutputStream?,
        exporter: QrImageExporter,
    ): QrExportResult<Unit>? {
        if (snapshot !== current()) return null
        val output = try {
            openOutput()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return QrExportResult.Failure(QrExportError.WRITE_FAILED)
        } ?: return QrExportResult.Failure(QrExportError.WRITE_FAILED)
        if (snapshot !== current()) {
            runCatching { output.close() }
            return null
        }
        return exporter.writePng(snapshot.matrix, output)
    }
}

internal data class QrRouteDependencies(
    val hasCameraPermission: () -> Boolean,
    val shouldShowPermissionRationale: () -> Boolean,
    val requestCameraPermission: ((Boolean) -> Unit) -> Unit,
    val createDocument: (String, (Uri?) -> Unit) -> Unit,
    val openOutputStream: (Uri) -> OutputStream?,
    val copyText: (String) -> Unit,
    val launchIntent: (Intent) -> Unit,
    val stopScanner: () -> Unit = {},
)

@Composable
internal fun QrToolRoute(
    dependencies: QrRouteDependencies? = null,
    exporter: QrImageExporter = remember { QrImageExporter() },
    qrViewModel: QrToolViewModel = remember { QrToolViewModel(DefaultQrProcessor()) },
    routeSession: QrRouteSession = viewModel(),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scanner: @Composable (Boolean, () -> Unit, (String) -> Unit, () -> Unit) -> Unit =
        { active, ready, result, error -> QrScannerView(active, ready, result, { error() }) },
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by qrViewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val routeScope = rememberCoroutineScope()
    val actionFailedMessage = stringResource(R.string.qr_action_failed)
    var pendingSaveSnapshot by remember { mutableStateOf<QrGeneratedResult?>(null) }
    var routeError by remember { mutableStateOf<QrRouteError?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        routeSession::deliverPermissionResult,
    )
    val documentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png"),
        routeSession::deliverDocumentResult,
    )
    val realDependencies = remember(context, permissionLauncher, documentLauncher) {
        QrRouteDependencies(
            hasCameraPermission = {
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            },
            shouldShowPermissionRationale = {
                ActivityCompat.shouldShowRequestPermissionRationale(context.findActivity(), Manifest.permission.CAMERA)
            },
            requestCameraPermission = { callback ->
                permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            createDocument = { name, callback ->
                documentLauncher.launch(name)
            },
            openOutputStream = { context.contentResolver.openOutputStream(it) },
            copyText = { QrSystemActions.copyText(context, it) },
            launchIntent = { context.startActivity(it) },
        )
    }
    val deps = dependencies ?: realDependencies

    fun failAction(error: QrRouteError) { routeError = error }
    fun safeLaunch(intent: Intent) {
        try {
            deps.launchIntent(intent)
        } catch (_: ActivityNotFoundException) {
            failAction(QrRouteError.SYSTEM_ACTION_FAILED)
        } catch (_: SecurityException) {
            failAction(QrRouteError.SYSTEM_ACTION_FAILED)
        } catch (_: RuntimeException) {
            failAction(QrRouteError.SYSTEM_ACTION_FAILED)
        }
    }
    fun requestPermission() {
        val granted = deps.hasCameraPermission()
        qrViewModel.startScan(granted)
        if (!granted) {
            if (routeSession.beginPermissionRequest()) {
                deps.requestCameraPermission(routeSession::deliverPermissionResult)
            }
        }
    }

    fun handleDocumentResult(uri: Uri?) {
        val snapshot = pendingSaveSnapshot
        pendingSaveSnapshot = null
        if (uri == null || snapshot == null) return
        routeScope.launch {
            val result = withContext(ioDispatcher) {
                QrSaveCoordinator.writeCurrent(
                    snapshot,
                    { qrViewModel.uiState.value.generated },
                    { deps.openOutputStream(uri) },
                    exporter,
                )
            }
            if (snapshot !== qrViewModel.uiState.value.generated) return@launch
            if (result is QrExportResult.Failure) failAction(QrRouteError.EXPORT_FAILED)
        }
    }

    DisposableEffect(routeSession, qrViewModel, deps) {
        routeSession.attach(
            onPermissionRequestPending = {
                qrViewModel.selectTab(QrTab.SCAN)
                qrViewModel.startScan(hasPermission = false)
            },
            onPermissionResult = { granted, requestedBefore ->
                val permanent = !granted && QrPermissionClassifier.isPermanentDenial(
                    requestedBefore,
                    deps.shouldShowPermissionRationale(),
                )
                qrViewModel.onPermissionResult(granted, permanent)
            },
            onDocumentResult = ::handleDocumentResult,
        )
        onDispose { routeSession.detach() }
    }

    LaunchedEffect(routeError) {
        routeError?.let {
            snackbar.showSnackbar(actionFailedMessage)
            routeError = null
        }
    }
    DisposableEffect(qrViewModel, deps) {
        onDispose {
            qrViewModel.cancelWork()
            deps.stopScanner()
        }
    }
    DisposableEffect(lifecycleOwner, qrViewModel, deps) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                qrViewModel.uiState.value.scanState == ScanState.PERMISSION_BLOCKED &&
                deps.hasCameraPermission()
            ) qrViewModel.startScan(hasPermission = true)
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
                QrToolAction.CopyGenerated -> state.generated?.takeIf { it.text == state.input }?.let { deps.copyText(it.text) }
                QrToolAction.SaveImage -> state.generated?.takeIf { it.text == state.input }?.let { snapshot ->
                    pendingSaveSnapshot = snapshot
                    deps.createDocument("qr-code.png", routeSession::deliverDocumentResult)
                }
                QrToolAction.ShareImage -> state.generated?.takeIf { it.text == state.input }?.let {
                    val snapshot = it
                    routeScope.launch {
                        val result = withContext(ioDispatcher) { exporter.createShareFile(context, snapshot.matrix) }
                        if (snapshot !== qrViewModel.uiState.value.generated) return@launch
                        when (result) {
                            is QrExportResult.Success -> safeLaunch(
                                Intent.createChooser(QrSystemActions.shareIntent(result.value), null),
                            )
                            is QrExportResult.Failure -> failAction(QrRouteError.EXPORT_FAILED)
                        }
                    }
                }
                QrToolAction.StartScan, QrToolAction.RetryPermission -> requestPermission()
                QrToolAction.OpenSettings -> safeLaunch(QrSystemActions.appSettingsIntent(context.packageName))
                QrToolAction.CopyScanned -> state.scanResult?.let { deps.copyText(it.text) }
                QrToolAction.OpenScannedLink -> state.scanResult?.let { QrSystemActions.viewIntent(it.text) }?.let(::safeLaunch)
                QrToolAction.ContinueScanning -> qrViewModel.continueScanning()
                QrToolAction.DismissScanResult -> qrViewModel.selectTab(QrTab.GENERATE)
            }
        },
        scannerContent = {
            scanner(state.cameraRequested, qrViewModel::onCameraReady, qrViewModel::onScanResult, qrViewModel::onCameraError)
        },
    )
    SnackbarHost(snackbar, Modifier.testTag("qr-action-error"))
}

private tailrec fun Context.findActivity(): android.app.Activity = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> error("Activity context required")
}
