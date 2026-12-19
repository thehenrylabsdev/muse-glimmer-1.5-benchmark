package dev.thehenrylabs.museglimmer.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thehenrylabs.museglimmer.data.AppSettings
import dev.thehenrylabs.museglimmer.data.AttachedImage
import dev.thehenrylabs.museglimmer.data.ChatMessage
import dev.thehenrylabs.museglimmer.data.ChatRole
import dev.thehenrylabs.museglimmer.data.ReasoningEffort
import dev.thehenrylabs.museglimmer.data.TelemetrySnapshot
import dev.thehenrylabs.museglimmer.ui.components.LiveTelemetryHud
import dev.thehenrylabs.museglimmer.ui.components.MarkdownFriendlyText
import dev.thehenrylabs.museglimmer.ui.components.TelemetryCard
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryColors
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryMonoStyle
import dev.thehenrylabs.museglimmer.util.ImageUtils
import java.util.Locale

private val StarterPrompts = listOf(
    "Explain hybrid SWA-2048 + global attention latency scaling in 4 bullets.",
    "Write a concise Kotlin coroutine SSE parser with cancellation handling.",
    "Compare INT4 Q4_K vs NVFP4 memory bandwidth limits on a 30B dense model.",
)

@Composable
fun PlaygroundScreen(
    messages: List<ChatMessage>,
    telemetry: TelemetrySnapshot,
    settings: AppSettings,
    attachedImage: AttachedImage?,
    isEncodingImage: Boolean,
    isStreaming: Boolean,
    onSelectEffort: (ReasoningEffort) -> Unit,
    onAttachImageUri: (android.net.Uri) -> Unit,
    onClearImage: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopStream: () -> Unit,
    onClearChat: () -> Unit,
    onOpenHarnessTab: () -> Unit,
) {
    var promptText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) onAttachImageUri(uri)
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length, messages.lastOrNull()?.thinking?.length) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.Background),
    ) {
        // Sticky Live Telemetry HUD
        LiveTelemetryHud(
            telemetry = telemetry,
            endpointUrl = settings.tunnelUrl,
        )
        HorizontalDivider(color = TelemetryColors.Outline, thickness = 1.dp)

        // Sub-bar with active model alias & clear action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TelemetryColors.Background)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "MODEL: ${settings.sampling.modelAlias}",
                style = TelemetryMonoStyle.copy(
                    fontSize = 10.sp,
                    color = TelemetryColors.TextMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (messages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onClearChat() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Clear chat",
                        tint = TelemetryColors.TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "CLEAR",
                        style = TelemetryMonoStyle.copy(fontSize = 10.sp, color = TelemetryColors.TextMuted),
                    )
                }
            }
        }

        // Chat Feed
        Box(modifier = Modifier.weight(1f)) {
            if (messages.isEmpty()) {
                PlaygroundEmptyState(
                    hasEndpoint = settings.tunnelUrl.isNotBlank(),
                    onPromptSelected = { promptText = it },
                    onOpenHarnessTab = onOpenHarnessTab,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(message = msg)
                    }
                }
            }
        }

        HorizontalDivider(color = TelemetryColors.OutlineSubtle, thickness = 1.dp)

        // Bottom Composer Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TelemetryColors.Surface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Reasoning effort chip row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    Text(
                        text = "EFFORT",
                        style = TelemetryMonoStyle.copy(
                            fontSize = 9.5.sp,
                            color = TelemetryColors.TextMuted,
                            letterSpacing = 0.7.sp,
                        ),
                        modifier = Modifier.padding(end = 2.dp),
                    )
                }
                items(ReasoningEffort.entries) { effort ->
                    val selected = settings.sampling.reasoningEffort == effort
                    val accent = when (effort) {
                        ReasoningEffort.LOW -> TelemetryColors.Emerald
                        ReasoningEffort.MEDIUM -> TelemetryColors.Cyan
                        ReasoningEffort.HIGH -> TelemetryColors.Violet
                        ReasoningEffort.XHIGH -> TelemetryColors.Amber
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) accent.copy(alpha = 0.16f) else TelemetryColors.SurfaceVariant)
                            .border(
                                width = 1.dp,
                                color = if (selected) accent else TelemetryColors.Outline,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { onSelectEffort(effort) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = effort.wireValue.uppercase(),
                            style = TelemetryMonoStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else TelemetryColors.TextSecondary,
                            ),
                        )
                    }
                }
            }

            // Attached image thumbnail preview
            AnimatedVisibility(visible = attachedImage != null || isEncodingImage) {
                if (isEncodingImage) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(TelemetryColors.SurfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = TelemetryColors.Cyan,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Downscaling & encoding image...",
                            style = TelemetryMonoStyle.copy(fontSize = 11.sp, color = TelemetryColors.TextSecondary),
                        )
                    }
                } else if (attachedImage != null) {
                    AttachedImageChip(image = attachedImage, onRemove = onClearImage)
                }
            }

            // Prompt input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !isStreaming,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TelemetryColors.SurfaceVariant)
                        .border(1.dp, TelemetryColors.Outline, RoundedCornerShape(12.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = "Attach image",
                        tint = if (attachedImage != null) TelemetryColors.Cyan else TelemetryColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = {
                        Text(
                            text = "Ask Muse Glimmer 1.5 30B...",
                            style = MaterialTheme.typography.bodyMedium.copy(color = TelemetryColors.TextMuted),
                        )
                    },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TelemetryColors.Cyan,
                        unfocusedBorderColor = TelemetryColors.Outline,
                        focusedContainerColor = TelemetryColors.Background,
                        unfocusedContainerColor = TelemetryColors.Background,
                        cursorColor = TelemetryColors.Cyan,
                        focusedTextColor = TelemetryColors.TextPrimary,
                        unfocusedTextColor = TelemetryColors.TextPrimary,
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (!isStreaming && (promptText.isNotBlank() || attachedImage != null)) {
                                onSendPrompt(promptText)
                                promptText = ""
                            }
                        }
                    ),
                )

                val canSend = promptText.isNotBlank() || attachedImage != null
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                isStreaming -> TelemetryColors.Rose
                                canSend -> TelemetryColors.Cyan
                                else -> TelemetryColors.SurfaceVariant
                            }
                        )
                        .clickable(enabled = isStreaming || canSend) {
                            if (isStreaming) {
                                onStopStream()
                            } else {
                                onSendPrompt(promptText)
                                promptText = ""
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isStreaming) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                        contentDescription = if (isStreaming) "Stop streaming" else "Send prompt",
                        tint = when {
                            isStreaming -> Color.White
                            canSend -> Color(0xFF001F26)
                            else -> TelemetryColors.TextMuted
                        },
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaygroundEmptyState(
    hasEndpoint: Boolean,
    onPromptSelected: (String) -> Unit,
    onOpenHarnessTab: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TelemetryColors.Cyan.copy(alpha = 0.14f))
                    .border(1.dp, TelemetryColors.Cyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = TelemetryColors.Cyan,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Muse Glimmer 1.5 Playground",
                    style = MaterialTheme.typography.titleMedium.copy(color = TelemetryColors.TextPrimary),
                )
                Text(
                    text = "Live OpenAI SSE • Vision • Thinking Trace",
                    style = TelemetryMonoStyle.copy(fontSize = 10.5.sp, color = TelemetryColors.TextMuted),
                )
            }
        }

        if (!hasEndpoint) {
            Spacer(Modifier.height(16.dp))
            TelemetryCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenHarnessTab() },
                borderColor = TelemetryColors.Amber.copy(alpha = 0.55f),
                backgroundColor = TelemetryColors.Amber.copy(alpha = 0.08f),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "NO TUNNEL URL CONFIGURED",
                        style = TelemetryMonoStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TelemetryColors.Amber,
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap here to open the Harness tab and paste your active Colab Cloudflare tunnel URL.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextSecondary),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "QUICK PROMPTS",
            style = TelemetryMonoStyle.copy(
                fontSize = 10.sp,
                color = TelemetryColors.TextMuted,
                letterSpacing = 0.9.sp,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (starter in StarterPrompts) {
                TelemetryCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPromptSelected(starter) },
                    borderColor = TelemetryColors.Outline,
                    backgroundColor = TelemetryColors.Surface,
                ) {
                    Text(
                        text = starter,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TelemetryColors.TextSecondary,
                            lineHeight = 18.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == ChatRole.USER
    var showThinking by rememberSaveable(message.id) { mutableStateOf(false) }
    val decodedBitmap: Bitmap? = remember(message.attachedImageDataUrl) {
        message.attachedImageDataUrl?.let { ImageUtils.decodeDataUrlBitmap(it) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (isUser) 300.dp else 340.dp)
                .fillMaxWidth(if (isUser) 0.85f else 0.96f)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp,
                    )
                )
                .background(if (isUser) Color(0xFF0B2C3B) else TelemetryColors.Surface)
                .border(
                    width = 1.dp,
                    color = if (isUser) TelemetryColors.Cyan.copy(alpha = 0.45f) else TelemetryColors.Outline,
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp,
                    ),
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (isUser) {
                if (decodedBitmap != null) {
                    Image(
                        bitmap = decodedBitmap.asImageBitmap(),
                        contentDescription = "Attached prompt image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium.copy(color = TelemetryColors.TextPrimary),
                )
            } else {
                // Header tag row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        message.errorText != null -> TelemetryColors.Rose
                                        message.isStreaming -> TelemetryColors.Cyan
                                        else -> TelemetryColors.Emerald
                                    }
                                ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "GLIMMER-1.5",
                            style = TelemetryMonoStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TelemetryColors.Cyan,
                                letterSpacing = 0.6.sp,
                            ),
                        )
                        message.reasoningEffort?.let { eff ->
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = eff.wireValue.uppercase(),
                                style = TelemetryMonoStyle.copy(
                                    fontSize = 9.sp,
                                    color = TelemetryColors.Violet,
                                ),
                            )
                        }
                    }

                    if (message.ttftMs != null || message.decodeTps != null) {
                        val parts = buildList {
                            message.ttftMs?.let { add(String.format(Locale.US, "%.0fms", it)) }
                            message.decodeTps?.let { add(String.format(Locale.US, "%.1ft/s", it)) }
                        }
                        Text(
                            text = parts.joinToString(" • "),
                            style = TelemetryMonoStyle.copy(
                                fontSize = 9.5.sp,
                                color = TelemetryColors.TextMuted,
                            ),
                        )
                    }
                }

                // Collapsible Thinking Trace accordion
                if (message.thinking.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TelemetryColors.Violet.copy(alpha = 0.08f))
                            .border(1.dp, TelemetryColors.Violet.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showThinking = !showThinking }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = TelemetryColors.Violet,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (message.isStreaming && message.content.isEmpty()) {
                                        "THINKING TRACE (LIVE • ${message.thinking.length} ch)"
                                    } else {
                                        "THINKING TRACE (${message.thinking.length} ch)"
                                    },
                                    style = TelemetryMonoStyle.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TelemetryColors.Violet,
                                    ),
                                )
                            }
                            Icon(
                                imageVector = if (showThinking) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showThinking) "Collapse" else "Expand",
                                tint = TelemetryColors.Violet,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        AnimatedVisibility(
                            visible = showThinking,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            Text(
                                text = message.thinking,
                                style = TelemetryMonoStyle.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = Color(0xFFDDD6FE),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(TelemetryColors.Background.copy(alpha = 0.6f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                if (message.content.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    MarkdownFriendlyText(markdown = message.content)
                } else if (message.isStreaming && message.thinking.isEmpty() && message.errorText == null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = TelemetryColors.Cyan,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Awaiting first token...",
                            style = TelemetryMonoStyle.copy(fontSize = 11.sp, color = TelemetryColors.TextMuted),
                        )
                    }
                }

                if (!message.errorText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TelemetryColors.Rose.copy(alpha = 0.12f))
                            .border(1.dp, TelemetryColors.Rose.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = message.errorText,
                            style = TelemetryMonoStyle.copy(fontSize = 11.sp, color = Color(0xFFFDA4AF)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachedImageChip(
    image: AttachedImage,
    onRemove: () -> Unit,
) {
    val bmp = remember(image.dataUrl) { ImageUtils.decodeDataUrlBitmap(image.dataUrl) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TelemetryColors.SurfaceVariant)
            .border(1.dp, TelemetryColors.Cyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = image.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = image.fileName,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TelemetryColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${image.width}×${image.height} • ${image.sizeKb} KB JPEG",
                style = TelemetryMonoStyle.copy(fontSize = 9.5.sp, color = TelemetryColors.TextMuted),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(TelemetryColors.Background)
                .clickable { onRemove() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove image",
                tint = TelemetryColors.TextSecondary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
