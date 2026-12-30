package com.changakira.daylit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.ui.theme.ThemeState
import java.util.Locale

/**
 * Activity 页面通用标签编辑弹窗（支持中英文分号 `;` / `；` 分割多标签、实时标签胶囊预览与历史标签一键点选）。
 */
@Composable
fun MediaNoteEditDialog(
    initialNote: String,
    existingTags: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var textValue by remember(initialNote) {
        mutableStateOf(
            TextFieldValue(
                text = initialNote,
                selection = TextRange(initialNote.length)
            )
        )
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.note_dialog_title),
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            TagEditorBody(
                textValue = textValue,
                onTextValueChange = { textValue = it },
                existingTags = existingTags,
                focusRequester = focusRequester
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(MediaNoteRepository.normalizeNote(textValue.text)) }
            ) {
                Text(
                    text = stringResource(R.string.note_save),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (initialNote.isNotBlank() || textValue.text.isNotBlank()) {
                    TextButton(
                        onClick = { onSave("") }
                    ) {
                        Text(
                            text = stringResource(R.string.note_clear),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.confirm_cancel))
                }
            }
        }
    )
}

/**
 * 悬浮窗内嵌式液态玻璃标签编辑卡片（避免在 Service TYPE_APPLICATION_OVERLAY 窗口中创建子 Dialog 引发 BadTokenException）。
 */
@Composable
fun EmbeddedMediaNoteSheet(
    initialNote: String,
    existingTags: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var textValue by remember(initialNote) {
        mutableStateOf(
            TextFieldValue(
                text = initialNote,
                selection = TextRange(initialNote.length)
            )
        )
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val backdrop = LocalLiquidGlassBackdrop.current
    val hasBackdrop = backdrop != null
    val shape = RoundedCornerShape(20.dp)
    val sheetTint = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.surface,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = glassEnabled
    ).copy(alpha = if (isDark) 0.88f else 0.92f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = shape,
                        tint = sheetTint,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = 20.dp,
                        blurRadius = 22.dp,
                        flatSheet = true,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = if (hasBackdrop) Color.Transparent else sheetTint,
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = glassEnabled,
            width = if (glassEnabled) 1.dp else 0.6.dp
        ),
        tonalElevation = if (glassEnabled) 0.dp else 1.dp,
        shadowElevation = 0.dp
    ) {
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.note_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (initialNote.isNotBlank() || textValue.text.isNotBlank()) {
                    TextButton(onClick = { onSave("") }) {
                        Text(
                            text = stringResource(R.string.note_clear),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            TagEditorBody(
                textValue = textValue,
                onTextValueChange = { textValue = it },
                existingTags = existingTags,
                focusRequester = focusRequester
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                LiquidGlassButton(
                    onClick = onDismiss,
                    variant = LiquidGlassButtonVariant.NEUTRAL,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text(stringResource(R.string.confirm_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                LiquidGlassButton(
                    onClick = { onSave(MediaNoteRepository.normalizeNote(textValue.text)) },
                    variant = LiquidGlassButtonVariant.PRIMARY,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text(stringResource(R.string.note_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditorBody(
    textValue: TextFieldValue,
    onTextValueChange: (TextFieldValue) -> Unit,
    existingTags: List<String>,
    focusRequester: FocusRequester
) {
    val parsedTags = remember(textValue.text) {
        MediaNoteRepository.parseTags(textValue.text)
    }
    val activeLowerSet = remember(parsedTags) {
        parsedTags.map { it.lowercase(Locale.ROOT) }.toSet()
    }

    fun applyUpdatedTagsText(nextText: String) {
        val clipped = if (nextText.length <= MediaNoteRepository.MAX_NOTE_LENGTH) {
            nextText
        } else {
            MediaNoteRepository.normalizeNote(nextText)
        }
        onTextValueChange(
            TextFieldValue(
                text = clipped,
                selection = TextRange(clipped.length)
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 310.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = textValue,
            onValueChange = { next ->
                if (next.text.length <= MediaNoteRepository.MAX_NOTE_LENGTH) {
                    onTextValueChange(next)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            placeholder = { Text(stringResource(R.string.note_input_hint)) },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(12.dp),
            supportingText = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.note_input_sub_hint),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("${textValue.text.length}/${MediaNoteRepository.MAX_NOTE_LENGTH}")
                }
            }
        )

        if (parsedTags.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "${stringResource(R.string.note_preview_tags_label)} (${parsedTags.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    parsedTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f),
                            border = BorderStroke(
                                0.6.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    applyUpdatedTagsText(
                                        MediaNoteRepository.toggleTagInInput(textValue.text, tag)
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "# $tag",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Medium
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val quickSuggestions = remember(existingTags) { existingTags.take(16) }
        if (quickSuggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = stringResource(R.string.note_existing_tags_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickSuggestions.forEach { candidate ->
                        val selected = candidate.lowercase(Locale.ROOT) in activeLowerSet
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                            },
                            border = BorderStroke(
                                width = 0.6.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    applyUpdatedTagsText(
                                        MediaNoteRepository.toggleTagInInput(textValue.text, candidate)
                                    )
                                }
                        ) {
                            Text(
                                text = "# $candidate",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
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
}
