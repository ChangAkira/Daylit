package com.changakira.daylit.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.ui.theme.ThemeState

object AppLinks {
    const val GITHUB_REPO_URL = "https://github.com/ChangAkira/Daylit"
    const val GITHUB_RELEASES_URL = "https://github.com/ChangAkira/Daylit/releases"
    const val LANZOU_URL = "https://wwbql.lanzoul.com/b01jtpuwve"
    const val LANZOU_PASSWORD = "c9ot"
    const val GITEE_RELEASES_URL = "https://gitee.com/changakira1/Daylit/releases"
    const val QQ_GROUP_ID = "1128458383"
}

@Composable
fun UpdateChannelsDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.update_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                UpdateChannelCard(
                    title = stringResource(R.string.update_channel_lanzou),
                    subtitle = stringResource(R.string.update_channel_lanzou_sub, AppLinks.LANZOU_PASSWORD),
                    onClick = {
                        onDismiss()
                        copyToClipboard(context, "lanzou_pwd", AppLinks.LANZOU_PASSWORD)
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(R.string.update_lanzou_copied_toast, AppLinks.LANZOU_PASSWORD),
                            Toast.LENGTH_SHORT
                        ).show()
                        openExternalUrl(context, AppLinks.LANZOU_URL)
                    }
                )
                UpdateChannelCard(
                    title = stringResource(R.string.update_channel_github),
                    subtitle = stringResource(R.string.update_channel_github_sub),
                    onClick = {
                        onDismiss()
                        openExternalUrl(context, AppLinks.GITHUB_RELEASES_URL)
                    }
                )
                UpdateChannelCard(
                    title = stringResource(R.string.update_channel_gitee),
                    subtitle = stringResource(R.string.update_channel_gitee_sub),
                    onClick = {
                        onDismiss()
                        openExternalUrl(context, AppLinks.GITEE_RELEASES_URL)
                    }
                )
                UpdateChannelCard(
                    title = stringResource(R.string.update_channel_qq),
                    subtitle = stringResource(R.string.update_channel_qq_sub, AppLinks.QQ_GROUP_ID),
                    onClick = {
                        onDismiss()
                        copyToClipboard(context, "qq_group", AppLinks.QQ_GROUP_ID)
                        val openedQq = runCatching {
                            val qqUri = Uri.parse(
                                "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=${AppLinks.QQ_GROUP_ID}&card_type=group&source=qrcode"
                            )
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, qqUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                            true
                        }.getOrDefault(false)
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(
                                if (openedQq) R.string.update_qq_copied_opening_toast
                                else R.string.update_qq_copied_toast,
                                AppLinks.QQ_GROUP_ID
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun UpdateChannelCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(
            alpha = if (glassEnabled) (if (isDark) 0.65f else 0.78f) else 1f
        ),
        border = BorderStroke(
            width = 0.7.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "›",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure { e ->
        android.util.Log.e("AppLinks", "打开外部链接失败: $url", e)
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
