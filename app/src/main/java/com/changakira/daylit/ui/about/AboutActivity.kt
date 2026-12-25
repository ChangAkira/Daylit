package com.changakira.daylit.ui.about

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import com.changakira.daylit.R
import com.changakira.daylit.ui.components.AppLinks
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.SectionDivider
import com.changakira.daylit.ui.components.SettingRow
import com.changakira.daylit.ui.components.UpdateChannelsDialog
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.LocaleHelper

class AboutActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                AboutScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var showUpdateDialog by remember { mutableStateOf(false) }
    val version = stringResource(
        R.string.about_version,
        context.versionName(),
        context.versionCode()
    )
    val rawBody = stringResource(R.string.about_body)
    val githubLinkMarker = stringResource(R.string.about_github_link_marker)
    val linkColor = MaterialTheme.colorScheme.primary
    val annotatedBody = remember(rawBody, githubLinkMarker, linkColor) {
        buildAnnotatedString {
            val idx = rawBody.indexOf(githubLinkMarker)
            if (idx >= 0 && githubLinkMarker.isNotEmpty()) {
                append(rawBody.substring(0, idx))
                withLink(
                    LinkAnnotation.Url(
                        url = AppLinks.GITHUB_REPO_URL,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                ) {
                    append(githubLinkMarker)
                }
                append(rawBody.substring(idx + githubLinkMarker.length))
            } else {
                append(rawBody)
            }
        }
    }

    LiquidGlassAmbientBackdropBox { _ ->
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LiquidGlassTopBar(
                    title = { Text(stringResource(R.string.about_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = version,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                PaletteCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = annotatedBody,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                PaletteCard(modifier = Modifier.fillMaxWidth()) {
                    SettingRow(
                        label = stringResource(R.string.about_check_update),
                        value = stringResource(R.string.about_check_update_value),
                        onClick = { showUpdateDialog = true }
                    )
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.about_license),
                        trailing = {
                            Text(
                                text = stringResource(R.string.about_license_value),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }
    }

    if (showUpdateDialog) {
        UpdateChannelsDialog(onDismiss = { showUpdateDialog = false })
    }
}

private fun Context.versionName(): String = runCatching {
    packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
}.getOrDefault("?")

private fun Context.versionCode(): Int = runCatching {
    PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0)).toInt()
}.getOrDefault(0)
