package com.changakira.daylit.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.changakira.daylit.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun themedTimePickerColors(): TimePickerColors {
    val colors = MaterialTheme.colorScheme
    return TimePickerDefaults.colors(
        clockDialColor = colors.surface,
        selectorColor = colors.primary,
        containerColor = colors.background,
        periodSelectorBorderColor = colors.outlineVariant,
        clockDialSelectedContentColor = colors.onPrimary,
        clockDialUnselectedContentColor = colors.onSurface,
        periodSelectorSelectedContainerColor = colors.primaryContainer,
        periodSelectorUnselectedContainerColor = colors.surface,
        periodSelectorSelectedContentColor = colors.onPrimaryContainer,
        periodSelectorUnselectedContentColor = colors.onSurfaceVariant,
        timeSelectorSelectedContainerColor = colors.primaryContainer,
        timeSelectorUnselectedContainerColor = colors.surface,
        timeSelectorSelectedContentColor = colors.onPrimaryContainer,
        timeSelectorUnselectedContentColor = colors.onSurface
    )
}

/**
 * 复用的主题化时钟轮盘选择器内容（可嵌入悬浮窗或对话框内，避免额外拉起 Dialog 导致 Window Token 异常）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedTimePickerDial(
    state: TimePickerState,
    modifier: Modifier = Modifier
) {
    TimePicker(
        state = state,
        colors = themedTimePickerColors(),
        modifier = modifier
    )
}

/**
 * 免打扰时段与自定义时间复用的主题化时间选择弹窗。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedTimePickerDialog(
    title: String,
    initialMinute: Int,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinute / 60).coerceIn(0, 23),
        initialMinute = (initialMinute % 60).coerceIn(0, 59),
        is24Hour = is24Hour
    )
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.background,
            tonalElevation = 2.dp,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                Spacer(modifier = Modifier.height(18.dp))
                ThemedTimePickerDial(state = state)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.confirm_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(state.hour, state.minute) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.dnd_picker_confirm))
                    }
                }
            }
        }
    }
}
