package com.mine.toolbox.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubble
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mine.toolbox.R
import com.mine.toolbox.core.model.RunMode
import com.mine.toolbox.core.tool.ToolFeature
import com.mine.toolbox.core.tool.ToolIconKey
import com.mine.toolbox.ui.theme.Background
import com.mine.toolbox.ui.theme.Primary
import com.mine.toolbox.ui.theme.PrimarySoft
import com.mine.toolbox.ui.theme.StatusLocal
import com.mine.toolbox.ui.theme.Surface
import com.mine.toolbox.ui.theme.SurfaceBorder
import com.mine.toolbox.ui.theme.TextPrimary
import com.mine.toolbox.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    state: HomeUiState,
    memoText: String,
    onMemoTextChange: (String) -> Unit,
    onMemoSubmit: () -> Unit,
    onToolClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
) {
    Scaffold(containerColor = Background) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 32.dp),
        ) {
            HomeHeader(state.mode, onSettingsClick)
            Spacer(Modifier.height(32.dp))
            MemoSection(memoText, onMemoTextChange, onMemoSubmit)
            Spacer(Modifier.height(36.dp))
            Text(
                text = stringResource(R.string.common_tools_title),
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(28.dp))
            ToolGrid(state.tools, onToolClick)
        }
    }
}

@Composable
private fun HomeHeader(mode: RunMode, onSettingsClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            color = TextPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
        )
        IconButton(onClick = onSettingsClick) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.settings_description),
                tint = TextSecondary,
                modifier = Modifier.size(32.dp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .background(if (mode == RunMode.LOCAL) StatusLocal else Primary, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(
                if (mode == RunMode.LOCAL) R.string.local_mode else R.string.cloud_mode,
            ),
            color = TextSecondary,
            fontSize = 16.sp,
        )
    }
}

@Composable
private fun MemoSection(
    memoText: String,
    onMemoTextChange: (String) -> Unit,
    onMemoSubmit: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = Primary,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.ai_memo_title),
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
    }
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.ai_memo_description),
        color = TextSecondary,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        modifier = Modifier.padding(start = 48.dp),
    )
    Spacer(Modifier.height(12.dp))
    MemoInput(memoText, onMemoTextChange, onMemoSubmit)
    Spacer(Modifier.height(16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = StatusLocal,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.safety_description),
            color = TextSecondary,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun MemoInput(
    memoText: String,
    onMemoTextChange: (String) -> Unit,
    onMemoSubmit: () -> Unit,
) {
    val inputDescription = stringResource(R.string.memo_input_label)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Surface)
            .border(1.dp, Primary, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.ChatBubble,
            contentDescription = null,
            tint = Primary,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = memoText,
            onValueChange = onMemoTextChange,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .semantics { contentDescription = inputDescription },
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 16.sp),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (memoText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.memo_input_placeholder),
                            color = TextSecondary,
                            fontSize = 16.sp,
                        )
                    }
                    innerTextField()
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = onMemoSubmit,
            enabled = memoText.isNotBlank(),
            modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Primary,
                contentColor = Background,
                disabledContainerColor = SurfaceBorder,
                disabledContentColor = TextSecondary,
            ),
        ) {
            Icon(
                imageVector = Icons.Outlined.ArrowUpward,
                contentDescription = stringResource(R.string.memo_submit_description),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun ToolGrid(tools: List<ToolFeature>, onToolClick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        tools.chunked(3).forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                rowTools.forEach { tool ->
                    ToolItem(tool, onToolClick, Modifier.weight(1f))
                }
                repeat(3 - rowTools.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToolItem(
    tool: ToolFeature,
    onToolClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .testTag("tool-${tool.id}")
            .clip(RoundedCornerShape(12.dp))
            .clickable { onToolClick(tool.id) }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(Surface, CircleShape)
                .border(1.dp, SurfaceBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = toolIcon(tool.iconKey),
                contentDescription = null,
                tint = PrimarySoft,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(tool.titleRes),
            color = TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 20.sp,
        )
    }
}

private fun toolIcon(iconKey: ToolIconKey): ImageVector = when (iconKey) {
    ToolIconKey.TEXT -> Icons.Outlined.Description
    ToolIconKey.TRANSFER -> Icons.AutoMirrored.Outlined.Send
    ToolIconKey.HTTP -> Icons.Outlined.Code
    ToolIconKey.QR -> Icons.Outlined.QrCode
    ToolIconKey.MEMO -> Icons.AutoMirrored.Outlined.EventNote
}
