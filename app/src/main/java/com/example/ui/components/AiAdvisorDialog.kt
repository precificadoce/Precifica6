package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.viewmodel.AdvisorUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PricingAdvisorDialog(
    state: AdvisorUiState,
    initialPrompt: String? = null,
    onSendQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenAppCheckSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            onSendQuestion(initialPrompt)
        }
    }

    LaunchedEffect(state.messages.size, state.streamingText) {
        val total = state.messages.size + if (state.streamingText != null) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    val quickSuggestions = listOf(
        "Analisar produtos com margem baixa",
        "Onde posso reduzir custos nas receitas?",
        "Simular lucro de 40% sobre a venda",
        "Como definir preço para entrega no iFood?"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(14.dp)
                .testTag("pricing_advisor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Consultor de Preços IA",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Análise com base nas suas fichas reais",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (state.messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("advisor_clear_btn")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Limpar conversa")
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.messages.isEmpty() && state.streamingText == null && !state.isLoading) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Pergunte sobre lucros, custos, gás ou preços dos seus doces:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        quickSuggestions.forEach { prompt ->
                                            SuggestionChip(
                                                onClick = { onSendQuestion(prompt) },
                                                label = { Text(prompt) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(state.messages, key = { it.id }) { msg ->
                        AdvisorBubble(isUser = msg.isUser, text = msg.text)
                    }

                    state.streamingText?.let { partial ->
                        item(key = "streaming_reply") {
                            AdvisorBubble(isUser = false, text = partial)
                        }
                    }

                    if (state.isLoading && state.streamingText == null) {
                        item(key = "loading_reply") {
                            Row(
                                modifier = Modifier.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Analisando seus custos e margens...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    state.errorMessage?.let { err ->
                        item(key = "error_banner") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    val isAppCheckErr = err.contains("App Check", ignoreCase = true) ||
                                        err.contains("403", ignoreCase = true) ||
                                        err.contains("attestation", ignoreCase = true)
                                    if (isAppCheckErr && onOpenAppCheckSettings != null) {
                                        androidx.compose.material3.OutlinedButton(
                                            onClick = onOpenAppCheckSettings,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("advisor_open_appcheck_settings_btn")
                                        ) {
                                            Text("Abrir Ajustes > Verificação da IA")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Pergunte ao consultor IA...") },
                        maxLines = 3,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("advisor_question_input")
                    )
                    IconButton(
                        onClick = {
                            val q = inputText.trim()
                            if (q.isNotEmpty()) {
                                inputText = ""
                                onSendQuestion(q)
                            }
                        },
                        enabled = inputText.isNotBlank() && !state.isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("advisor_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Enviar pergunta",
                            tint = if (inputText.isNotBlank() && !state.isLoading) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

private val NUMBERED_ITEM_REGEX = Regex("^(\\d+\\.)\\s+(.*)$")
private val DIVIDER_LINE_REGEX = Regex("^[-*_]{3,}$")
private val HEADING_PREFIX_REGEX = Regex("^#{1,6}\\s*(.+)$")

@Composable
private fun AdvisorBubble(
    isUser: Boolean,
    text: String
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        if (isUser) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 4.dp
                ),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(0.86f)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 4.dp,
                    bottomEnd = 18.dp
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                ),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(0.96f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Consultor IA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FormattedAdvisorContent(
                        rawText = text,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun FormattedAdvisorContent(
    rawText: String,
    textColor: Color,
    accentColor: Color
) {
    val lines = remember(rawText) { rawText.lines() }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        var previousWasBlank = false
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (!previousWasBlank) {
                    Spacer(Modifier.height(4.dp))
                    previousWasBlank = true
                }
                return@forEach
            }
            previousWasBlank = false

            if (DIVIDER_LINE_REGEX.matches(trimmed)) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = accentColor.copy(alpha = 0.22f)
                )
                return@forEach
            }

            val headingMatch = HEADING_PREFIX_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                Text(
                    text = parseInlineMarkdown(headingMatch.groupValues[1].trim()),
                    style = MaterialTheme.typography.titleSmall.copy(lineHeight = 20.sp),
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(top = 4.dp)
                )
                return@forEach
            }

            val isStandaloneBoldHeading = trimmed.startsWith("**") &&
                trimmed.endsWith("**") &&
                trimmed.length > 4 &&
                trimmed.indexOf("**", startIndex = 2) == trimmed.length - 2
            if (isStandaloneBoldHeading) {
                val inner = trimmed.substring(2, trimmed.length - 2).trim()
                Text(
                    text = parseInlineMarkdown(inner),
                    style = MaterialTheme.typography.titleSmall.copy(lineHeight = 20.sp),
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(top = 4.dp)
                )
                return@forEach
            }

            if (trimmed.startsWith("* ") || trimmed.startsWith("- ") || trimmed.startsWith("• ")) {
                val body = trimmed.drop(2).trimStart()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = parseInlineMarkdown(body),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = textColor,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            val numberedMatch = NUMBERED_ITEM_REGEX.matchEntire(trimmed)
            if (numberedMatch != null) {
                val number = numberedMatch.groupValues[1]
                val body = numberedMatch.groupValues[2].trimStart()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = number,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = parseInlineMarkdown(body),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = textColor,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            Text(
                text = parseInlineMarkdown(trimmed),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = textColor
            )
        }
    }
}

private fun parseInlineMarkdown(input: String): AnnotatedString {
    val clean = input.replace("`", "")
    return buildAnnotatedString {
        var i = 0
        val n = clean.length
        while (i < n) {
            if (i + 1 < n && clean[i] == '*' && clean[i + 1] == '*') {
                val closeIdx = clean.indexOf("**", startIndex = i + 2)
                if (closeIdx != -1) {
                    val inner = clean.substring(i + 2, closeIdx).replace("*", "")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(inner)
                    }
                    i = closeIdx + 2
                    continue
                } else {
                    // Partial/unclosed bold marker during streaming — omit raw "**"
                    i += 2
                    continue
                }
            }
            if (clean[i] == '*' && i + 1 < n && !clean[i + 1].isWhitespace()) {
                val closeIdx = clean.indexOf('*', startIndex = i + 1)
                if (closeIdx != -1 && closeIdx > i + 1 && !clean[closeIdx - 1].isWhitespace()) {
                    val inner = clean.substring(i + 1, closeIdx)
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        append(inner)
                    }
                    i = closeIdx + 1
                    continue
                }
            }
            if (clean[i] == '*') {
                // Skip stray formatting asterisks
                i += 1
                continue
            }
            append(clean[i])
            i += 1
        }
    }
}
