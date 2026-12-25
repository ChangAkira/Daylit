package com.changakira.daylit.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changakira.daylit.R
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.trigger.TriggerSessionActivity

class ShortcutGuideActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ShortcutGuideScreen(onBack = { finish() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShortcutGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    fun copyText(label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(
            context.applicationContext,
            context.getString(R.string.shortcut_guide_copied),
            Toast.LENGTH_SHORT
        ).show()
    }

    LiquidGlassAmbientBackdropBox { _ ->
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LiquidGlassTopBar(
                title = {
                    Text(
                        text = stringResource(R.string.shortcut_guide_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 内置快捷方式
            item {
                PaletteCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.shortcut_guide_builtin_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_tile_title),
                            body = stringResource(R.string.shortcut_guide_tile_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_launcher_title),
                            body = stringResource(R.string.shortcut_guide_launcher_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_notif_title),
                            body = stringResource(R.string.shortcut_guide_notif_body)
                        )
                    }
                }
            }

            // 2. 标准公开接口（支持一键复制）
            item {
                PaletteCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.shortcut_guide_api_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.shortcut_guide_api_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp
                        )
                        CopyableCodeBlock(
                            label = stringResource(R.string.shortcut_guide_action_label),
                            code = TriggerSessionActivity.ACTION_START_SESSION,
                            onCopy = { copyText("Action", TriggerSessionActivity.ACTION_START_SESSION) }
                        )
                        CopyableCodeBlock(
                            label = stringResource(R.string.shortcut_guide_temp_dnd_action_label),
                            code = TriggerSessionActivity.ACTION_TOGGLE_TEMP_DND,
                            onCopy = { copyText("TempDndAction", TriggerSessionActivity.ACTION_TOGGLE_TEMP_DND) }
                        )
                        CopyableCodeBlock(
                            label = stringResource(R.string.shortcut_guide_component_label),
                            code = "com.changakira.daylit/.ui.trigger.TriggerSessionActivity",
                            onCopy = {
                                copyText(
                                    "Component",
                                    "com.changakira.daylit/.ui.trigger.TriggerSessionActivity"
                                )
                            }
                        )
                        CopyableCodeBlock(
                            label = stringResource(R.string.shortcut_guide_adb_label),
                            code = "adb shell am start -a ${TriggerSessionActivity.ACTION_START_SESSION}",
                            onCopy = {
                                copyText(
                                    "ADB",
                                    "adb shell am start -a ${TriggerSessionActivity.ACTION_START_SESSION}"
                                )
                            }
                        )
                    }
                }
            }

            // 3. 常见系统教程
            item {
                PaletteCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.shortcut_guide_oem_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_oem_honor_title),
                            body = stringResource(R.string.shortcut_guide_oem_honor_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_oem_xiaomi_title),
                            body = stringResource(R.string.shortcut_guide_oem_xiaomi_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_oem_oppo_title),
                            body = stringResource(R.string.shortcut_guide_oem_oppo_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_oem_vivo_title),
                            body = stringResource(R.string.shortcut_guide_oem_vivo_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_oem_samsung_title),
                            body = stringResource(R.string.shortcut_guide_oem_samsung_body)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        ShortcutBulletItem(
                            title = stringResource(R.string.shortcut_guide_oem_tasker_title),
                            body = stringResource(R.string.shortcut_guide_oem_tasker_body)
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ShortcutBulletItem(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun CopyableCodeBlock(
    label: String,
    code: String,
    onCopy: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = code,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onCopy) {
                    Text(
                        text = stringResource(R.string.shortcut_guide_copy),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
