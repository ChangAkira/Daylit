package com.changakira.daylit

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.pressScale
import com.changakira.daylit.ui.onboarding.OnboardingActivity
import com.changakira.daylit.ui.settings.SettingsActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var preferencesRepository: PreferencesRepository

    /**
     * 权限与电池优化状态均由系统控制，每次回到前台（onResume）同步刷新一次。
     */
    private val permissionsGranted = mutableStateOf(false)
    private val batteryOptimizationIgnored = mutableStateOf(true)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            requestPermissions()
        }
    }

    private val requestMultiplePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        requestPermissions()
    }

    private val requestOverlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        checkAndStartServices()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferencesRepository = PreferencesRepository(this)
        batteryOptimizationIgnored.value = isIgnoringBatteryOptimizations(this)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        hasAllPermissions = permissionsGranted.value,
                        isBatteryOptimizationIgnored = batteryOptimizationIgnored.value,
                        onRequestPermissions = { requestPermissions() },
                        onOpenSettings = {
                            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                        }
                    )
                }
            }
        }
        checkFirstLaunch()
        checkAndStartServices()
    }

    override fun onResume() {
        super.onResume()
        permissionsGranted.value = hasAllCorePermissions(this)
        batteryOptimizationIgnored.value = isIgnoringBatteryOptimizations(this)
    }

    private fun checkFirstLaunch() {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        scope.launch {
            try {
                if (preferencesRepository.isFirstLaunch.first()) {
                    // 只要首次自动展示过引导就立即记录，避免跳过或返回键导致反复弹出
                    preferencesRepository.setFirstLaunch(false)
                    startActivity(Intent(this@MainActivity, OnboardingActivity::class.java))
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "checkFirstLaunch 失败", e)
            }
        }
    }

    private fun requestPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        if (!PermissionHelper.hasStoragePermission(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionsToRequest.add(Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    permissionsToRequest.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }

        if (!PermissionHelper.hasNotificationPermission(this)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (permissionsToRequest.isNotEmpty()) {
            requestMultiplePermissionsLauncher.launch(permissionsToRequest.toTypedArray())
            return
        }

        if (!PermissionHelper.hasOverlayPermission(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            requestOverlayPermissionLauncher.launch(intent)
            return
        }

        permissionsGranted.value = true
        checkAndStartServices()
    }

    private fun checkAndStartServices() {
        if (!hasAllCorePermissions(this)) {
            android.util.Log.d("MainActivity", "权限未完全授予，跳过服务启动")
            return
        }

        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        scope.launch {
            try {
                if (preferencesRepository.isServiceEnabled.first()) {
                    startBackgroundService()
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "检查服务状态失败", e)
            }
        }
    }

    private fun startBackgroundService() {
        try {
            val intent = Intent(this, BackgroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "启动后台服务失败", e)
        }
    }
}

private fun hasAllCorePermissions(context: Context): Boolean =
    PermissionHelper.hasStoragePermission(context) &&
        PermissionHelper.hasNotificationPermission(context) &&
        PermissionHelper.hasOverlayPermission(context)

@Composable
fun MainScreen(
    hasAllPermissions: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesRepository = remember { PreferencesRepository(context) }
    val isServiceEnabled by preferencesRepository.isServiceEnabled.collectAsState(initial = false)
    val photosPerSession by preferencesRepository.photosPerSession
        .collectAsState(initial = PreferencesRepository.DEFAULT_PHOTOS_PER_SESSION)
    val lastSeenVersion by preferencesRepository.lastSeenChangelogVersion.collectAsState(initial = null)
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val hasUnreadChangelog = appVersion.isNotBlank() && lastSeenVersion != null && lastSeenVersion != appVersion
    var showChangelogDialog by remember { mutableStateOf(false) }
    val whatsNewItems = stringArrayResource(R.array.home_whats_new_items)

    val scroll = rememberScrollState()
    val centered = scroll.maxValue == 0

    fun toggleService(enabled: Boolean) {
        scope.launch {
            preferencesRepository.setServiceEnabled(enabled)
            if (enabled) {
                if (hasAllPermissions) {
                    startDaylitServices(context)
                } else {
                    onRequestPermissions()
                }
            } else {
                stopDaylitServices(context)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(scroll)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (centered) Arrangement.Center else Arrangement.Top
    ) {
        // 标题「见光」+ 右下角版本号小字与未读新消息红点（点击弹窗展示更新说明）
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (appVersion.isNotBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .clip(CircleShape)
                        .clickable {
                            showChangelogDialog = true
                            scope.launch {
                                preferencesRepository.setLastSeenChangelogVersion(appVersion)
                            }
                        }
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = stringResource(R.string.home_whats_new_version, appVersion),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (hasUnreadChangelog) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(18.dp))

        // 合并「启用服务」与运行状态提示：直接点击胶囊或开关即可启停后台整理服务
        ServiceStatusTogglePill(
            isRunning = isServiceEnabled,
            text = if (isServiceEnabled) {
                stringResource(R.string.main_running, photosPerSession)
            } else {
                stringResource(R.string.main_stopped)
            },
            onToggle = { toggleService(it) }
        )

        Spacer(modifier = Modifier.height(28.dp))

        val permInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = onRequestPermissions,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pressScale(permInteraction),
            interactionSource = permInteraction,
            shape = RoundedCornerShape(14.dp),
            enabled = !hasAllPermissions
        ) {
            Text(
                stringResource(
                    if (hasAllPermissions) R.string.home_request_perms_done
                    else R.string.home_request_perms
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        val settingsInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pressScale(settingsInteraction),
            interactionSource = settingsInteraction,
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(R.string.home_open_settings))
        }

        // 电池优化卡：未放行时平滑出现，放行返回后柔和收起
        AnimatedVisibility(
            visible = !isBatteryOptimizationIgnored,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
        ) {
            Column {
                Spacer(modifier = Modifier.height(16.dp))
                PaletteCard(contentPadding = PaddingValues(0.dp)) {
                    WarningCardBody(
                        title = stringResource(R.string.home_battery_title),
                        body = stringResource(R.string.home_battery_body),
                        actionText = stringResource(R.string.home_battery_settings),
                        onAction = { openBatteryOptimizationSettings(context) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        PaletteCard(contentPadding = PaddingValues(0.dp)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_autostart_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.home_autostart_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = { showChangelogDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_changelog_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (appVersion.isNotBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.home_whats_new_version, appVersion),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    whatsNewItems.forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChangelogDialog = false }) {
                    Text(stringResource(R.string.settings_all_files_warn_ok))
                }
            }
        )
    }
}

@Composable
private fun ServiceStatusTogglePill(
    isRunning: Boolean,
    text: String,
    onToggle: (Boolean) -> Unit
) {
    val dotColor by animateColorAsState(
        targetValue = if (isRunning) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(250),
        label = "statusDotColor"
    )
    val pillBg by animateColorAsState(
        targetValue = if (isRunning) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(250),
        label = "statusPillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isRunning) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        },
        animationSpec = tween(250),
        label = "statusBorderColor"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "statusPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRunning) 1.75f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseScale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = if (isRunning) 0.45f else 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )

    Surface(
        onClick = { onToggle(!isRunning) },
        shape = CircleShape,
        color = pillBg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isRunning) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                                alpha = pulseAlpha
                            }
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (isRunning) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Switch(
                checked = isRunning,
                onCheckedChange = onToggle,
                modifier = Modifier.graphicsLayer {
                    scaleX = 0.80f
                    scaleY = 0.80f
                }
            )
        }
    }
}

private fun startDaylitServices(context: Context) {
    val intent = Intent(context, BackgroundService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

private fun stopDaylitServices(context: Context) {
    listOf(
        BackgroundService::class.java,
        FloatingWindowService::class.java
    ).forEach { context.stopService(Intent(context, it)) }
}

@Composable
private fun WarningCardBody(
    title: String,
    body: String,
    actionText: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(actionText)
        }
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return true
    return runCatching { powerManager.isIgnoringBatteryOptimizations(context.packageName) }
        .getOrDefault(false)
}

private fun openBatteryOptimizationSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (e: Exception) {
        android.util.Log.e("MainActivity", "打开电池优化设置失败", e)
    }
}
