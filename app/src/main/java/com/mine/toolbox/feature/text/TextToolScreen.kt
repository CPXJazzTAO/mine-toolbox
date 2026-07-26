package com.mine.toolbox.feature.text

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mine.toolbox.R
import com.mine.toolbox.feature.text.domain.TextCategory
import com.mine.toolbox.feature.text.domain.TextError
import com.mine.toolbox.feature.text.domain.TextErrorDetail
import com.mine.toolbox.feature.text.domain.TextOperation
import com.mine.toolbox.feature.text.domain.TextOptions
import com.mine.toolbox.feature.text.domain.JwtTextResult
import com.mine.toolbox.feature.text.domain.JwtTimeClaim
import com.mine.toolbox.feature.text.domain.RegexTextResult
import com.mine.toolbox.feature.text.domain.TimestampTextResult
import com.mine.toolbox.ui.theme.Background
import com.mine.toolbox.ui.theme.Primary
import com.mine.toolbox.ui.theme.Surface
import com.mine.toolbox.ui.theme.SurfaceBorder
import com.mine.toolbox.ui.theme.TextPrimary
import com.mine.toolbox.ui.theme.TextSecondary
import com.mine.toolbox.ui.tool.LocalToolContentLayoutMode
import com.mine.toolbox.ui.tool.ToolContentLayoutMode
import java.util.Locale
import kotlinx.coroutines.launch

sealed interface TextToolAction {
    data class SelectCategory(val category: TextCategory) : TextToolAction
    data class SelectOperation(val operation: TextOperation) : TextToolAction
    data class UpdateInput(val input: String) : TextToolAction
    data class UpdateOptions(val options: TextOptions) : TextToolAction
    data object Execute : TextToolAction
    data class UseResultAsInput(val renderedOutput: String) : TextToolAction
    data object ClearInput : TextToolAction
    data object ClearResult : TextToolAction
}

@Composable
@Suppress("DEPRECATION")
fun TextToolScreen(
    state: TextToolUiState,
    onAction: (TextToolAction) -> Unit,
    imeInsets: WindowInsets = WindowInsets.ime,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val copiedMessage = stringResource(R.string.text_result_copied)
    val renderedOutput = localizedResult(state)

    Scaffold(
        modifier = Modifier.testTag("text-tool-screen"),
        containerColor = Background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(16.dp),
            )
        },
    ) { contentPadding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            val compact = when (LocalToolContentLayoutMode.current) {
                ToolContentLayoutMode.AUTO -> maxWidth < 600.dp
                ToolContentLayoutMode.COMPACT -> true
                ToolContentLayoutMode.WIDE -> false
            }
            if (compact) {
                val listState = rememberLazyListState()
                LaunchedEffect(state.processingState, state.structuredResult, state.output) {
                    if (state.processingState == ProcessingState.SUCCESS) {
                        listState.animateScrollToItem(4)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(imeInsets)
                        .testTag("text-compact-layout"),
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item { PageHeader() }
                    item { CategoryTabs(state, onAction) }
                    item { OperationChips(state, onAction) }
                    item {
                        InputPane(
                            state = state,
                            onAction = onAction,
                            modifier = Modifier.testTag("text-input-pane"),
                        )
                    }
                    item {
                        ResultPane(
                            state = state,
                            onAction = onAction,
                            onCopy = {
                                clipboardManager.setText(AnnotatedString(renderedOutput.text))
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(copiedMessage)
                                }
                            },
                            onUseResultAsInput = {
                                onAction(TextToolAction.UseResultAsInput(renderedOutput.text))
                                coroutineScope.launch { listState.animateScrollToItem(3) }
                            },
                            renderedOutput = renderedOutput,
                            modifier = Modifier.testTag("text-result-pane"),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .testTag("text-wide-layout"),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("text-input-pane"),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item { PageHeader() }
                        item { CategoryTabs(state, onAction) }
                        item { OperationChips(state, onAction) }
                        item { InputPane(state, onAction) }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("text-result-pane"),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item {
                            ResultPane(
                                state = state,
                                onAction = onAction,
                                onCopy = {
                                    clipboardManager.setText(AnnotatedString(renderedOutput.text))
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(copiedMessage)
                                    }
                                },
                                onUseResultAsInput = {
                                    onAction(TextToolAction.UseResultAsInput(renderedOutput.text))
                                },
                                renderedOutput = renderedOutput,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageHeader() {
    Column {
        Text(
            text = stringResource(R.string.text_tool_title),
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.text_tool_description),
            color = TextSecondary,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun CategoryTabs(
    state: TextToolUiState,
    onAction: (TextToolAction) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(12.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(12.dp))
            .selectableGroup()
            .testTag("text-category-group"),
    ) {
        TextCategory.entries.forEach { category ->
            val selected = state.category == category
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("text-category-${category.name.lowercase(Locale.ROOT)}")
                    .selectable(
                        selected = selected,
                        onClick = { onAction(TextToolAction.SelectCategory(category)) },
                        role = Role.Tab,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(category.titleRes()),
                    color = if (selected) Primary else TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun OperationChips(
    state: TextToolUiState,
    onAction: (TextToolAction) -> Unit,
) {
    Column {
        SectionLabel(R.string.text_operation_label)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextOperation.entries
                .filter { operation -> operation.category == state.category }
                .forEach { operation ->
                    FilterChip(
                        selected = operation == state.operation,
                        onClick = { onAction(TextToolAction.SelectOperation(operation)) },
                        label = { Text(stringResource(operation.titleRes())) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("text-operation-${operation.id}"),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Surface,
                            labelColor = TextSecondary,
                            selectedContainerColor = SurfaceBorder,
                            selectedLabelColor = Primary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = operation == state.operation,
                            borderColor = SurfaceBorder,
                            selectedBorderColor = Primary,
                        ),
                    )
                }
        }
    }
}

@Composable
private fun InputPane(
    state: TextToolUiState,
    onAction: (TextToolAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel(R.string.text_input_label)
            TextButton(
                onClick = { onAction(TextToolAction.ClearInput) },
                enabled = state.input.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.text_clear_input))
            }
        }
        OutlinedTextField(
            value = state.input,
            onValueChange = { input -> onAction(TextToolAction.UpdateInput(input)) },
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .testTag("text-input"),
            placeholder = { Text(stringResource(R.string.text_input_placeholder)) },
            minLines = 5,
            maxLines = 8,
            textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary),
        )
        OperationSpecificControls(state, onAction)
        SafetyCopy(state.operation)
        state.error?.let { error ->
            Spacer(Modifier.height(12.dp))
            val errorMessage = stringResource(error.messageRes())
            val detail = state.errorDetail?.localizedDescription()
            Text(
                text = if (detail == null) {
                    errorMessage
                } else {
                    stringResource(R.string.text_error_with_detail, errorMessage, detail)
                },
                color = Color(0xFFFF8A80),
                fontWeight = FontWeight.Medium,
                modifier = Modifier.testTag("text-error"),
            )
        }
        Spacer(Modifier.height(16.dp))
        val acceptsEmptyInput = state.operation == TextOperation.MD5 ||
            state.operation == TextOperation.SHA1 ||
            state.operation == TextOperation.SHA256 ||
            state.operation == TextOperation.SHA512
        val executionEnabled = (state.input.isNotBlank() || acceptsEmptyInput) &&
            state.processingState != ProcessingState.PROCESSING &&
            (state.operation != TextOperation.REGEX_MATCH ||
                state.options.regexPattern.isNotBlank())
        Button(
            onClick = {
                focusManager.clearFocus()
                keyboardController?.hide()
                onAction(TextToolAction.Execute)
            },
            enabled = executionEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("text-execute"),
            colors = ButtonDefaults.buttonColors(
                containerColor = Primary,
                contentColor = Background,
                disabledContainerColor = SurfaceBorder,
                disabledContentColor = TextSecondary,
            ),
        ) {
            if (state.processingState == ProcessingState.PROCESSING) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(22.dp)
                        .testTag("text-progress"),
                    color = TextSecondary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.text_processing))
            } else {
                Text(stringResource(R.string.text_execute))
            }
        }
    }
}

@Composable
private fun OperationSpecificControls(
    state: TextToolUiState,
    onAction: (TextToolAction) -> Unit,
) {
    when (state.operation) {
        TextOperation.REGEX_MATCH -> {
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.options.regexPattern,
                onValueChange = { pattern ->
                    onAction(
                        TextToolAction.UpdateOptions(
                            state.options.copy(regexPattern = pattern),
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("text-regex-pattern"),
                label = { Text(stringResource(R.string.text_regex_pattern)) },
                singleLine = true,
            )
            OptionSwitch(
                label = stringResource(R.string.text_ignore_case),
                checked = state.options.ignoreCase,
                onCheckedChange = { checked ->
                    onAction(
                        TextToolAction.UpdateOptions(
                            state.options.copy(ignoreCase = checked),
                        ),
                    )
                },
            )
            OptionSwitch(
                label = stringResource(R.string.text_multiline),
                checked = state.options.multiline,
                onCheckedChange = { checked ->
                    onAction(
                        TextToolAction.UpdateOptions(
                            state.options.copy(multiline = checked),
                        ),
                    )
                },
            )
        }

        TextOperation.SORT_LINES -> {
            Spacer(Modifier.height(12.dp))
            OptionSwitch(
                label = stringResource(R.string.text_descending),
                checked = state.options.descending,
                onCheckedChange = { checked ->
                    onAction(
                        TextToolAction.UpdateOptions(
                            state.options.copy(descending = checked),
                        ),
                    )
                },
            )
            OptionSwitch(
                label = stringResource(R.string.text_case_sensitive),
                checked = state.options.caseSensitive,
                onCheckedChange = { checked ->
                    onAction(
                        TextToolAction.UpdateOptions(
                            state.options.copy(caseSensitive = checked),
                        ),
                    )
                },
            )
        }

        TextOperation.TIMESTAMP_TO_DATE,
        TextOperation.DATE_TO_TIMESTAMP,
        -> {
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.options.timezoneId.orEmpty(),
                onValueChange = { timezone ->
                    onAction(
                        TextToolAction.UpdateOptions(
                            state.options.copy(timezoneId = timezone.ifBlank { null }),
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("text-timezone"),
                label = { Text(stringResource(R.string.text_timezone)) },
                placeholder = { Text(stringResource(R.string.text_timezone_placeholder)) },
                singleLine = true,
            )
        }

        else -> Unit
    }
}

@Composable
private fun OptionSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Background,
                checkedTrackColor = Primary,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceBorder,
            ),
        )
    }
}

@Composable
private fun SafetyCopy(operation: TextOperation) {
    val message = when (operation) {
        TextOperation.JWT_DECODE -> R.string.text_jwt_warning
        TextOperation.MD5,
        TextOperation.SHA1,
        -> R.string.text_weak_hash_warning
        else -> null
    }
    message?.let {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(it),
            color = Color(0xFFFFC857),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x1AFFC857), RoundedCornerShape(10.dp))
                .border(BorderStroke(1.dp, Color(0x66FFC857)), RoundedCornerShape(10.dp))
                .padding(12.dp),
        )
    }
}

@Composable
private fun ResultPane(
    state: TextToolUiState,
    onAction: (TextToolAction) -> Unit,
    onCopy: () -> Unit,
    onUseResultAsInput: () -> Unit,
    renderedOutput: RenderedText,
    modifier: Modifier = Modifier,
) {
    val metadata = localizedMetadata(state, renderedOutput)
    val hasResult = state.hasResult ||
        state.processingState == ProcessingState.SUCCESS ||
        state.structuredResult != null ||
        state.output.isNotEmpty() ||
        state.metadata.isNotEmpty()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        SectionLabel(R.string.text_result_label)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = renderedOutput.text,
            onValueChange = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .testTag("text-output"),
            readOnly = true,
            minLines = 5,
            maxLines = 8,
            placeholder = { Text(stringResource(R.string.text_result_placeholder)) },
            textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary),
        )
        if (metadata.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            metadata.forEach { (label, value) ->
                Text(
                    text = stringResource(R.string.text_metadata_label_value, label, value),
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val copyDescription = stringResource(R.string.text_copy_result)
            IconButton(
                onClick = onCopy,
                enabled = renderedOutput.text.isNotEmpty(),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("text-copy-result")
                    .semantics { contentDescription = copyDescription },
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = if (renderedOutput.text.isNotEmpty()) Primary else TextSecondary,
                )
            }
            TextButton(
                onClick = onUseResultAsInput,
                enabled = renderedOutput.text.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("text-use-result"),
            ) {
                Text(stringResource(R.string.text_use_result_as_input))
            }
            TextButton(
                onClick = { onAction(TextToolAction.ClearResult) },
                enabled = hasResult || state.error != null ||
                    state.processingState == ProcessingState.PROCESSING,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("text-clear-result"),
            ) {
                Text(stringResource(R.string.text_clear_result))
            }
        }
    }
}

@Composable
private fun localizedResult(state: TextToolUiState): RenderedText = when (
    val structured = state.structuredResult
) {
    is JwtTextResult -> {
        val header = stringResource(R.string.text_result_jwt_header)
        val payload = stringResource(R.string.text_result_jwt_payload)
        RenderedText(
            text = buildString {
                append(header)
                append(":\n")
                append(structured.header)
                append("\n\n")
                append(payload)
                append(":\n")
                append(structured.payload)
            },
        )
    }

    is TimestampTextResult -> RenderedText(
        text = listOf(
            stringResource(R.string.text_result_local_time, structured.localDateTime),
            stringResource(R.string.text_result_utc_time, structured.utcDateTime),
            stringResource(R.string.text_result_timezone, structured.zoneId),
            stringResource(R.string.text_result_epoch_seconds, structured.epochSeconds),
        ).joinToString("\n"),
    )

    is RegexTextResult -> formatRegexResult(
        result = structured,
        labels = RegexResultLabels(
            match = stringResource(R.string.text_result_regex_match),
            range = stringResource(R.string.text_result_regex_range),
            value = stringResource(R.string.text_result_regex_value),
            group = stringResource(R.string.text_result_regex_group),
            truncated = stringResource(R.string.text_result_regex_truncated),
        ),
    )

    null -> RenderedText(state.output)
}

@Composable
private fun localizedMetadata(
    state: TextToolUiState,
    renderedOutput: RenderedText,
): List<Pair<String, String>> = buildList {
    state.metadata.forEach { (key, value) ->
        add(stringResource(key.metadataLabelRes()) to value)
    }
    when (val structured = state.structuredResult) {
        is JwtTextResult -> {
            add(
                stringResource(R.string.text_metadata_signature_present) to
                    stringResource(
                        if (structured.signaturePresent) {
                            R.string.text_value_yes
                        } else {
                            R.string.text_value_no
                        },
                    ),
            )
            add(
                stringResource(R.string.text_metadata_signature_verified) to
                    stringResource(
                        if (structured.signatureVerified) {
                            R.string.text_value_yes
                        } else {
                            R.string.text_value_no
                        },
                    ),
            )
            structured.timeClaims.forEach { (claim, value) ->
                val label = when (claim) {
                    JwtTimeClaim.EXPIRATION -> R.string.text_metadata_expiration
                    JwtTimeClaim.ISSUED_AT -> R.string.text_metadata_issued_at
                    JwtTimeClaim.NOT_BEFORE -> R.string.text_metadata_not_before
                }
                add(stringResource(label) to value)
            }
        }

        is RegexTextResult -> {
            add(
                stringResource(R.string.text_metadata_match_count) to
                    structured.matches.size.toString(),
            )
            if (structured.truncatedByMatchLimit) {
                add(
                    stringResource(R.string.text_metadata_truncation) to
                        stringResource(R.string.text_truncation_match_limit, structured.matchLimit),
                )
            }
            if (structured.truncatedByOutputLimit || renderedOutput.truncatedByOutputLimit) {
                add(
                    stringResource(R.string.text_metadata_truncation) to
                        stringResource(
                            R.string.text_truncation_output_limit,
                            structured.outputByteLimit,
                        ),
                )
            }
            if (structured.truncatedGroups) {
                add(
                    stringResource(R.string.text_metadata_truncation) to
                        stringResource(R.string.text_truncation_group_limit),
                )
            }
        }

        is TimestampTextResult,
        null,
        -> Unit
    }
}

@Composable
private fun TextErrorDetail.localizedDescription(): String {
    val reason = when (this) {
        is TextErrorDetail.JsonSyntax -> when (reason) {
            com.mine.toolbox.feature.text.domain.JsonSyntaxReason.UNEXPECTED_TOKEN ->
                R.string.text_error_reason_unexpected_token
            com.mine.toolbox.feature.text.domain.JsonSyntaxReason.UNEXPECTED_END ->
                R.string.text_error_reason_unexpected_end
            com.mine.toolbox.feature.text.domain.JsonSyntaxReason.INVALID_ESCAPE ->
                R.string.text_error_reason_invalid_escape
            com.mine.toolbox.feature.text.domain.JsonSyntaxReason.TRAILING_CONTENT ->
                R.string.text_error_reason_trailing_content
            com.mine.toolbox.feature.text.domain.JsonSyntaxReason.MALFORMED ->
                R.string.text_error_reason_malformed
        }

        is TextErrorDetail.RegexSyntax -> when (reason) {
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.UNCLOSED_CHARACTER_CLASS ->
                R.string.text_error_reason_unclosed_character_class
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.UNCLOSED_GROUP ->
                R.string.text_error_reason_unclosed_group
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.UNEXPECTED_CLOSING_DELIMITER ->
                R.string.text_error_reason_unexpected_closing_delimiter
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.TRAILING_ESCAPE ->
                R.string.text_error_reason_trailing_escape
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.INVALID_ESCAPE ->
                R.string.text_error_reason_invalid_escape
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.INVALID_CHARACTER_CLASS ->
                R.string.text_error_reason_invalid_character_class
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.INVALID_REPETITION ->
                R.string.text_error_reason_invalid_repetition
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.UNSUPPORTED_FEATURE ->
                R.string.text_error_reason_unsupported_regex
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.PATTERN_TOO_LARGE ->
                R.string.text_error_reason_regex_too_large
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.PATTERN_TOO_COMPLEX ->
                R.string.text_error_reason_regex_too_complex
            com.mine.toolbox.feature.text.domain.RegexSyntaxReason.MALFORMED ->
                R.string.text_error_reason_malformed
        }
    }.let { stringResource(it) }
    val index = when (this) {
        is TextErrorDetail.JsonSyntax -> offset
        is TextErrorDetail.RegexSyntax -> index
    }
    return if (index == null) {
        reason
    } else {
        stringResource(R.string.text_error_detail_position, index, reason)
    }
}

@Composable
private fun SectionLabel(@StringRes labelRes: Int) {
    Text(
        text = stringResource(labelRes),
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
    )
}

@StringRes
private fun TextCategory.titleRes(): Int = when (this) {
    TextCategory.ENCODING -> R.string.text_category_encoding
    TextCategory.HASH -> R.string.text_category_hash
    TextCategory.STRUCTURED -> R.string.text_category_structured
    TextCategory.TEXT -> R.string.text_category_text
}

@StringRes
private fun TextOperation.titleRes(): Int = when (this) {
    TextOperation.BASE64_ENCODE -> R.string.text_operation_base64_encode
    TextOperation.BASE64_DECODE -> R.string.text_operation_base64_decode
    TextOperation.URL_ENCODE -> R.string.text_operation_url_encode
    TextOperation.URL_DECODE -> R.string.text_operation_url_decode
    TextOperation.HEX_ENCODE -> R.string.text_operation_hex_encode
    TextOperation.HEX_DECODE -> R.string.text_operation_hex_decode
    TextOperation.HTML_ESCAPE -> R.string.text_operation_html_escape
    TextOperation.HTML_UNESCAPE -> R.string.text_operation_html_unescape
    TextOperation.UNICODE_ESCAPE -> R.string.text_operation_unicode_escape
    TextOperation.UNICODE_UNESCAPE -> R.string.text_operation_unicode_unescape
    TextOperation.MD5 -> R.string.text_operation_md5
    TextOperation.SHA1 -> R.string.text_operation_sha1
    TextOperation.SHA256 -> R.string.text_operation_sha256
    TextOperation.SHA512 -> R.string.text_operation_sha512
    TextOperation.JSON_PRETTY -> R.string.text_operation_json_pretty
    TextOperation.JSON_MINIFY -> R.string.text_operation_json_minify
    TextOperation.JWT_DECODE -> R.string.text_operation_jwt_decode
    TextOperation.TIMESTAMP_TO_DATE -> R.string.text_operation_timestamp_to_date
    TextOperation.DATE_TO_TIMESTAMP -> R.string.text_operation_date_to_timestamp
    TextOperation.UPPERCASE -> R.string.text_operation_uppercase
    TextOperation.LOWERCASE -> R.string.text_operation_lowercase
    TextOperation.CAPITALIZE -> R.string.text_operation_capitalize
    TextOperation.UNIQUE_LINES -> R.string.text_operation_unique_lines
    TextOperation.SORT_LINES -> R.string.text_operation_sort_lines
    TextOperation.REGEX_MATCH -> R.string.text_operation_regex_match
}

@StringRes
private fun TextError.messageRes(): Int = when (this) {
    TextError.INVALID_BASE64 -> R.string.text_error_invalid_base64
    TextError.INVALID_URL -> R.string.text_error_invalid_url
    TextError.INVALID_HEX -> R.string.text_error_invalid_hex
    TextError.INVALID_UNICODE -> R.string.text_error_invalid_unicode
    TextError.INVALID_JSON -> R.string.text_error_invalid_json
    TextError.INVALID_JWT -> R.string.text_error_invalid_jwt
    TextError.INVALID_TIMESTAMP -> R.string.text_error_invalid_timestamp
    TextError.INVALID_DATE -> R.string.text_error_invalid_date
    TextError.INVALID_REGEX -> R.string.text_error_invalid_regex
    TextError.INPUT_TOO_LARGE -> R.string.text_error_input_too_large
    TextError.UNKNOWN -> R.string.text_error_unknown
}

@StringRes
private fun String.metadataLabelRes(): Int = when (this) {
    "matchCount" -> R.string.text_metadata_match_count
    "signatureVerified" -> R.string.text_metadata_signature_verified
    "exp" -> R.string.text_metadata_expiration
    "iat" -> R.string.text_metadata_issued_at
    "nbf" -> R.string.text_metadata_not_before
    else -> R.string.text_metadata_other
}
