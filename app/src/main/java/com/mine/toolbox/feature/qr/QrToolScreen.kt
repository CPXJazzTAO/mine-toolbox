package com.mine.toolbox.feature.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.focusable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mine.toolbox.R
import com.mine.toolbox.feature.qr.domain.QrMatrix
import com.mine.toolbox.ui.theme.Background
import com.mine.toolbox.ui.theme.Primary
import com.mine.toolbox.ui.theme.Surface
import com.mine.toolbox.ui.theme.SurfaceBorder
import com.mine.toolbox.ui.theme.TextPrimary
import com.mine.toolbox.ui.theme.TextSecondary

sealed interface QrToolAction {
    data class SelectTab(val tab: QrTab) : QrToolAction
    data class UpdateInput(val input: String) : QrToolAction
    data object Generate : QrToolAction
    data object CopyGenerated : QrToolAction
    data object SaveImage : QrToolAction
    data object ShareImage : QrToolAction
    data object StartScan : QrToolAction
    data object RetryPermission : QrToolAction
    data object OpenSettings : QrToolAction
    data object CopyScanned : QrToolAction
    data object OpenScannedLink : QrToolAction
    data object ContinueScanning : QrToolAction
    data object DismissScanResult : QrToolAction
}

@Composable
fun QrToolScreen(
    state: QrToolUiState,
    onAction: (QrToolAction) -> Unit,
    scannerContent: @Composable () -> Unit = {},
    imeInsets: WindowInsets = WindowInsets.ime,
    safeInsets: WindowInsets = WindowInsets.safeDrawing,
) {
    Scaffold(
        modifier = Modifier.testTag("qr-tool-screen"),
        containerColor = Background,
        contentWindowInsets = safeInsets,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).windowInsetsPadding(imeInsets).testTag("qr-content"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(stringResource(R.string.qr_title), color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.qr_description), color = TextSecondary)
            }
            item { QrTabs(state, onAction) }
            if (state.selectedTab == QrTab.GENERATE) {
                item { GenerateCard(state, onAction) }
                state.generated?.let { generated -> item { PreviewCard(state, generated.matrix, onAction) } }
            } else {
                item { ScanCard(state, onAction, scannerContent) }
            }
        }
    }
}

@Composable
private fun ScanCard(
    state: QrToolUiState,
    onAction: (QrToolAction) -> Unit,
    scannerContent: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state.scanState) {
            ScanState.NOT_STARTED -> Button(
                onClick = { onAction(QrToolAction.StartScan) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr-start-scan"),
            ) { Text(stringResource(R.string.qr_start_scan)) }
            ScanState.PERMISSION_DENIED -> {
                Text(stringResource(R.string.qr_permission_denied), color = TextSecondary)
                OutlinedButton(
                    onClick = { onAction(QrToolAction.RetryPermission) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr-retry-permission"),
                ) { Text(stringResource(R.string.qr_retry_permission)) }
            }
            ScanState.PERMISSION_BLOCKED -> {
                Text(stringResource(R.string.qr_permission_blocked), color = TextSecondary)
                OutlinedButton(
                    onClick = { onAction(QrToolAction.OpenSettings) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr-open-settings"),
                ) { Text(stringResource(R.string.qr_open_settings)) }
            }
            ScanState.RESULT -> ScanResultCard(state.scanResult, onAction)
            ScanState.CAMERA_ERROR -> {
                Text(stringResource(R.string.qr_camera_error), color = Color(0xFFFF8A80))
                OutlinedButton(
                    onClick = { onAction(QrToolAction.StartScan) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr-camera-retry"),
                ) { Text(stringResource(R.string.qr_retry_scan)) }
            }
            else -> scannerContent()
        }
    }
}

@Composable
private fun ScanResultCard(result: QrScanResult?, onAction: (QrToolAction) -> Unit) {
    val text = result?.text ?: return
    Text(stringResource(R.string.qr_scan_result_title), color = TextPrimary, fontWeight = FontWeight.Bold)
    Text(text, color = TextSecondary, modifier = Modifier.testTag("qr-scanned-text"))
    ActionButton(R.string.qr_copy_result, "qr-copy-scanned", true) { onAction(QrToolAction.CopyScanned) }
    if (com.mine.toolbox.feature.qr.domain.DefaultQrProcessor().safeHttpUri(text) != null) {
        ActionButton(R.string.qr_open_link, "qr-open-link", true) { onAction(QrToolAction.OpenScannedLink) }
    }
    ActionButton(R.string.qr_continue_scan, "qr-continue-scan", true) { onAction(QrToolAction.ContinueScanning) }
    OutlinedButton(
        onClick = { onAction(QrToolAction.DismissScanResult) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr-dismiss-result"),
    ) { Text(stringResource(R.string.qr_cancel)) }
}

@Composable
private fun QrTabs(state: QrToolUiState, onAction: (QrToolAction) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(12.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(12.dp)).selectableGroup().testTag("qr-tabs"),
    ) {
        listOf(QrTab.GENERATE to R.string.qr_tab_generate, QrTab.SCAN to R.string.qr_tab_scan).forEach { (tab, label) ->
            val selected = state.selectedTab == tab
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).testTag("qr-tab-${tab.name.lowercase()}")
                    .selectable(selected, role = Role.Tab, onClick = { onAction(QrToolAction.SelectTab(tab)) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(label), color = if (selected) Primary else TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GenerateCard(state: QrToolUiState, onAction: (QrToolAction) -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp)).padding(16.dp),
    ) {
        Text(stringResource(R.string.qr_input_label), color = TextPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.input,
            onValueChange = { onAction(QrToolAction.UpdateInput(it)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 144.dp).testTag("qr-input"),
            placeholder = { Text(stringResource(R.string.qr_input_placeholder)) },
            minLines = 4,
            maxLines = 7,
            isError = state.error == QrUiError.INPUT_TOO_LONG,
        )
        Text(
            "${state.inputCodePoints} / 2000",
            modifier = Modifier.align(Alignment.End).testTag("qr-counter"),
            color = if (state.inputCodePoints > 2000) Color(0xFFFF8A80) else TextSecondary,
        )
        state.error?.let {
            Text(
                stringResource(if (it == QrUiError.INPUT_TOO_LONG) R.string.qr_error_too_long else R.string.qr_error_generate),
                color = Color(0xFFFF8A80), modifier = Modifier.testTag("qr-error"),
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onAction(QrToolAction.Generate) },
            enabled = state.input.isNotEmpty() && state.inputCodePoints <= 2000 && state.generationState != GenerationState.GENERATING,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr-generate"),
            colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Background),
        ) {
            if (state.generationState == GenerationState.GENERATING) {
                CircularProgressIndicator(Modifier.height(22.dp), strokeWidth = 2.dp)
            } else Text(stringResource(R.string.qr_generate))
        }
    }
}

@Composable
private fun PreviewCard(state: QrToolUiState, matrix: QrMatrix, onAction: (QrToolAction) -> Unit) {
    val current = state.generated?.text == state.input && state.generationState == GenerationState.SUCCESS
    val resultFocusRequester = androidx.compose.runtime.remember { FocusRequester() }
    LaunchedEffect(state.generated?.text) { resultFocusRequester.requestFocus() }
    Column(
        Modifier.fillMaxWidth().background(Surface, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.qr_result_title),
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().focusRequester(resultFocusRequester).focusable()
                .testTag("qr-result-title"),
        )
        Text(
            stringResource(R.string.qr_result_description),
            color = TextSecondary,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        )
        Box(Modifier.fillMaxWidth().sizeIn(maxWidth = 360.dp).aspectRatio(1f).background(Color.White).padding(16.dp)) {
            QrMatrixCanvas(matrix, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(12.dp))
        if (!current) {
            Text(
                stringResource(R.string.qr_result_stale),
                color = Color(0xFFFFC66D),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("qr-result-stale"),
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 520.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(R.string.qr_copy_original, "qr-copy", current, Modifier.weight(1f)) { onAction(QrToolAction.CopyGenerated) }
                    ActionButton(R.string.qr_save_image, "qr-save", current, Modifier.weight(1f)) { onAction(QrToolAction.SaveImage) }
                    ActionButton(R.string.qr_share, "qr-share", current, Modifier.weight(1f)) { onAction(QrToolAction.ShareImage) }
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(R.string.qr_copy_original, "qr-copy", current) { onAction(QrToolAction.CopyGenerated) }
                    ActionButton(R.string.qr_save_image, "qr-save", current) { onAction(QrToolAction.SaveImage) }
                    ActionButton(R.string.qr_share, "qr-share", current) { onAction(QrToolAction.ShareImage) }
                }
            }
        }
    }
}

@Composable
private fun ActionButton(label: Int, tag: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag), enabled = enabled) {
        Text(stringResource(label))
    }
}

@Composable
private fun QrMatrixCanvas(matrix: QrMatrix, modifier: Modifier) {
    val description = stringResource(R.string.qr_preview_description)
    Canvas(modifier.semantics { contentDescription = description }) {
        drawIntoCanvas {
            val scale = minOf(size.width, size.height) / matrix.size
            for (y in 0 until matrix.size) for (x in 0 until matrix.size) if (matrix[x, y]) {
                drawRect(Color.Black, androidx.compose.ui.geometry.Offset(x * scale, y * scale), androidx.compose.ui.geometry.Size(scale, scale))
            }
        }
    }
}
