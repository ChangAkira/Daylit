package com.changakira.daylit.ui.floating

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.PhotoLocator
import com.changakira.daylit.util.PhotoReminderScheduler
import kotlinx.coroutines.launch

/**
 * 图片待办提醒到达时展示的原有弹窗风格悬浮卡片：
 * 展示待办标题（选填）、注释（选填）与图片预览，并支持稍后 10 分钟、稍后 1 小时、定位原图或完成关闭。
 */
@Composable
fun ReminderFloatingContent(
    reminderId: Long,
    onDismiss: () -> Unit,
    onRegisterBackHandler: ((() -> Unit)?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reminderRepo = remember { PhotoReminderRepository(context) }
    val photoRepo = remember { PhotoRepository(context) }
    val isDark = isSystemInDarkTheme()
    val liquidGlassEnabled = ThemeState.liquidGlassEnabled
    val sheetBg = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.background,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = liquidGlassEnabled
    )

    var reminder by remember { mutableStateOf<PhotoReminder?>(null) }
    var livePhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        onRegisterBackHandler { onDismiss() }
    }

    LaunchedEffect(reminderId) {
        isLoading = true
        val loaded = reminderRepo.getById(reminderId)
        reminder = loaded
        if (loaded != null) {
            val lookup = photoRepo.queryLivePhoto(loaded.photoUri)
            livePhoto = if (lookup is PhotoRepository.LivePhotoLookup.Found) {
                lookup.photoInfo
            } else {
                null
            }
        }
        isLoading = false
        if (loaded == null) {
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = sheetBg,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                // 顶部标题栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_reminder_bell),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = reminder?.title?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.reminder_default_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }

                val currentReminder = reminder
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (currentReminder != null) {
                    if (currentReminder.note.isNotBlank()) {
                        Text(
                            text = currentReminder.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    // 照片预览区域
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 380.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.08f))
                            .clickable {
                                val target = livePhoto
                                if (target != null) {
                                    PhotoLocator.openPhotoInGallery(context, target)
                                    onDismiss()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val photoUri = runCatching { Uri.parse(currentReminder.photoUri) }.getOrNull()
                        if (photoUri != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(photoUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = currentReminder.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.reminder_photo_missing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (currentReminder.albumName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = currentReminder.albumName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 稍后提醒快捷按钮行
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = {
                                scope.launch {
                                    val nextAt = System.currentTimeMillis() + PhotoReminderScheduler.TEN_MINUTES_MS
                                    reminderRepo.snooze(currentReminder.id, nextAt)
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.reminder_scheduled_toast,
                                            PhotoReminderScheduler.formatTriggerTimeLabel(nextAt)
                                        ),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                }
                            },
                            variant = LiquidGlassButtonVariant.NEUTRAL,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.reminder_snooze_10m), fontSize = 12.sp)
                        }

                        LiquidGlassButton(
                            onClick = {
                                scope.launch {
                                    val nextAt = System.currentTimeMillis() + PhotoReminderScheduler.ONE_HOUR_MS
                                    reminderRepo.snooze(currentReminder.id, nextAt)
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.reminder_scheduled_toast,
                                            PhotoReminderScheduler.formatTriggerTimeLabel(nextAt)
                                        ),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                }
                            },
                            variant = LiquidGlassButtonVariant.NEUTRAL,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.reminder_snooze_1h), fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 底部主操作：定位原图 / 完成关闭
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = {
                                val target = livePhoto
                                if (target != null) {
                                    PhotoLocator.openPhotoInGallery(context, target)
                                } else {
                                    Toast.makeText(context, R.string.reminder_photo_missing, Toast.LENGTH_SHORT).show()
                                }
                                onDismiss()
                            },
                            variant = LiquidGlassButtonVariant.SECONDARY,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.reminder_locate_photo))
                        }
                        LiquidGlassButton(
                            onClick = {
                                scope.launch {
                                    reminderRepo.cancelAndDelete(currentReminder.id)
                                    onDismiss()
                                }
                            },
                            variant = LiquidGlassButtonVariant.PRIMARY,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.reminder_done_btn))
                        }
                    }
                }
            }
        }
    }
}
