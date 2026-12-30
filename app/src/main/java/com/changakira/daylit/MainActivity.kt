package com.changakira.daylit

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
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.QuickSortTileService
import com.changakira.daylit.service.TempDndTileService
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassBackdrop
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.LiquidGlassSwitch
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.liquidGlassSurface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.changakira.daylit.ui.games.LightDustGameActivity
import com.changakira.daylit.ui.games.PuzzleGameActivity
import com.changakira.daylit.ui.gallery.GalleryBrowserActivity
import com.changakira.daylit.ui.onboarding.OnboardingActivity
import com.changakira.daylit.ui.settings.SettingsActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.AutostartHelper
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 决定首页服务状态栏文案状态：
 * - 运行中（必须同时满足已开启开关且核心权限齐全）
 * - 缺少必要权限（提示「请开启必要权限」）
 * - 权限齐全但服务未开启（提示「整理服务已暂停」）
 */
internal enum class HomeServiceStatus {
    RUNNING,
    MISSING_PERMISSIONS,
    STOPPED
}

internal fun resolveHomeServiceStatus(
    isServiceEnabled: Boolean,
    hasAllCorePermissions: Boolean
): HomeServiceStatus = when {
    !hasAllCorePermissions -> HomeServiceStatus.MISSING_PERMISSIONS
    isServiceEnabled -> HomeServiceStatus.RUNNING
    else -> HomeServiceStatus.STOPPED
}

class MainActivity : ComponentActivity() {
    private lateinit var preferencesRepository: PreferencesRepository
    private var appliedLanguage = com.changakira.daylit.util.AppLanguage.SYSTEM

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    /**
     * 权限与电池优化状态均由系统控制，每次回到前台（onResume）同步刷新一次。
     */
    private val permissionsGranted = mutableStateOf(false)
    private val batteryOptimizationIgnored = mutableStateOf(true)
    private val systemBackgroundRestricted = mutableStateOf(false)
    private val permissionWarningHighlighted = mutableStateOf(false)

    // 单次请求流程上下文，严禁在结果回调里递归再次发起运行时权限弹窗，彻底杜绝「不再询问」闪退死循环
    private var pendingEnableServiceAfterPerms = false
    private var pendingOpenGalleryAfterStorage = false
    private var hasAttemptedRuntimePrompt = false

    private val requestMultiplePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val stillMissingRuntime = PermissionHelper.missingRuntimePermissions(this)
        if (pendingOpenGalleryAfterStorage) {
            pendingOpenGalleryAfterStorage = false
            if (PermissionHelper.hasStoragePermission(this)) {
                startActivity(GalleryBrowserActivity.createAlbumListIntent(this))
            } else {
                val permanentlyDenied = stillMissingRuntime.any { perm ->
                    !ActivityCompat.shouldShowRequestPermissionRationale(this, perm)
                }
                if (permanentlyDenied) {
                    PermissionHelper.openAppDetailsSettings(this)
                }
            }
            syncPermissionAndServiceState()
            return@registerForActivityResult
        }

        if (stillMissingRuntime.isEmpty()) {
            // 运行时权限全部就绪后，仅一步检查悬浮窗权限（不递归调用运行时权限）
            if (!PermissionHelper.hasOverlayPermission(this)) {
                launchOverlayPermissionOnce()
            } else {
                completePendingServiceEnableIfReady()
            }
        } else {
            // 用户拒绝或此前勾选了「不再询问」：不得开启服务，标注「请开启必要权限」
            pendingEnableServiceAfterPerms = false
            permissionWarningHighlighted.value = true
            enforceServiceOffWhenPermissionsMissing()
        }
        syncPermissionAndServiceState()
    }

    private val requestOverlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        completePendingServiceEnableIfReady()
        syncPermissionAndServiceState()
        QuickSortTileService.requestSync(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appliedLanguage = com.changakira.daylit.util.LocaleHelper.getLanguage(this)
        preferencesRepository = PreferencesRepository(this)
        permissionsGranted.value = PermissionHelper.hasAllCorePermissions(this)
        batteryOptimizationIgnored.value = isIgnoringBatteryOptimizations(this)
        systemBackgroundRestricted.value = AutostartHelper.isSystemBackgroundRestricted(this)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        hasAllPermissions = permissionsGranted.value,
                        permissionWarningHighlighted = permissionWarningHighlighted.value,
                        isBatteryOptimizationIgnored = batteryOptimizationIgnored.value,
                        isSystemBackgroundRestricted = systemBackgroundRestricted.value,
                        onToggleServiceRequest = { targetEnabled ->
                            handleToggleService(targetEnabled)
                        },
                        onOpenGallery = { handleOpenGallery() },
                        onOpenSettings = {
                            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                        }
                    )
                }
            }
        }
        checkFirstLaunch()
        syncPermissionAndServiceState()
    }

    override fun onResume() {
        super.onResume()
        if (com.changakira.daylit.util.LocaleHelper.getLanguage(this) != appliedLanguage) {
            recreate()
            return
        }
        batteryOptimizationIgnored.value = isIgnoringBatteryOptimizations(this)
        systemBackgroundRestricted.value = AutostartHelper.isSystemBackgroundRestricted(this)
        completePendingServiceEnableIfReady()
        syncPermissionAndServiceState()
        QuickSortTileService.requestSync(this)
        TempDndTileService.requestSync(this)
    }

    private fun checkFirstLaunch() {
        lifecycleScope.launch {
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

    private fun handleToggleService(targetEnabled: Boolean) {
        if (!targetEnabled) {
            pendingEnableServiceAfterPerms = false
            lifecycleScope.launch {
                preferencesRepository.setServiceEnabled(false)
                stopDaylitServices(this@MainActivity)
            }
            return
        }

        // 开启服务前先严格检查核心权限：权限齐全立即开启；不足时单次请求权限，绝不提前写入开启状态
        if (PermissionHelper.hasAllCorePermissions(this)) {
            permissionWarningHighlighted.value = false
            permissionsGranted.value = true
            lifecycleScope.launch {
                preferencesRepository.setServiceEnabled(true)
                startDaylitServices(this@MainActivity)
            }
            return
        }

        pendingEnableServiceAfterPerms = true
        requestCorePermissionsSafely()
    }

    private fun handleOpenGallery() {
        if (PermissionHelper.hasStoragePermission(this)) {
            startActivity(GalleryBrowserActivity.createAlbumListIntent(this))
            return
        }
        val missingStorage = PermissionHelper.missingRuntimePermissions(this).filter { perm ->
            perm != android.Manifest.permission.POST_NOTIFICATIONS
        }
        if (missingStorage.isEmpty()) {
            PermissionHelper.openAppDetailsSettings(this)
            return
        }
        val permanentlyDenied = hasAttemptedRuntimePrompt && missingStorage.any { perm ->
            !ActivityCompat.shouldShowRequestPermissionRationale(this, perm)
        }
        if (permanentlyDenied) {
            PermissionHelper.openAppDetailsSettings(this)
        } else {
            hasAttemptedRuntimePrompt = true
            pendingOpenGalleryAfterStorage = true
            runCatching {
                requestMultiplePermissionsLauncher.launch(missingStorage.toTypedArray())
            }.onFailure {
                pendingOpenGalleryAfterStorage = false
                PermissionHelper.openAppDetailsSettings(this)
            }
        }
    }

    /**
     * 安全单次权限请求：
     * - 若缺少运行时权限：首次弹窗申请；若已被设为「禁止后不再询问」，直接跳转应用系统设置页，不再死循环。
     * - 若运行时权限齐全但缺悬浮窗：单次跳转悬浮窗授权页。
     */
    private fun requestCorePermissionsSafely() {
        val missingRuntime = PermissionHelper.missingRuntimePermissions(this)
        if (missingRuntime.isNotEmpty()) {
            val permanentlyDenied = hasAttemptedRuntimePrompt && missingRuntime.any { perm ->
                !ActivityCompat.shouldShowRequestPermissionRationale(this, perm)
            }
            if (permanentlyDenied) {
                permissionWarningHighlighted.value = true
                PermissionHelper.openAppDetailsSettings(this)
            } else {
                hasAttemptedRuntimePrompt = true
                runCatching {
                    requestMultiplePermissionsLauncher.launch(missingRuntime.toTypedArray())
                }.onFailure {
                    pendingEnableServiceAfterPerms = false
                    permissionWarningHighlighted.value = true
                    PermissionHelper.openAppDetailsSettings(this)
                }
            }
            return
        }

        if (!PermissionHelper.hasOverlayPermission(this)) {
            launchOverlayPermissionOnce()
            return
        }

        completePendingServiceEnableIfReady()
    }

    private fun launchOverlayPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            completePendingServiceEnableIfReady()
            return
        }
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching {
            requestOverlayPermissionLauncher.launch(intent)
        }.onFailure {
            pendingEnableServiceAfterPerms = false
            permissionWarningHighlighted.value = true
            PermissionHelper.openAppDetailsSettings(this)
        }
    }

    private fun completePendingServiceEnableIfReady() {
        val granted = PermissionHelper.hasAllCorePermissions(this)
        permissionsGranted.value = granted
        if (granted) {
            permissionWarningHighlighted.value = false
            if (pendingEnableServiceAfterPerms) {
                pendingEnableServiceAfterPerms = false
                lifecycleScope.launch {
                    preferencesRepository.setServiceEnabled(true)
                    startDaylitServices(this@MainActivity)
                }
            }
        } else if (pendingEnableServiceAfterPerms) {
            pendingEnableServiceAfterPerms = false
            permissionWarningHighlighted.value = true
            enforceServiceOffWhenPermissionsMissing()
        }
    }

    private fun enforceServiceOffWhenPermissionsMissing() {
        lifecycleScope.launch {
            if (preferencesRepository.isServiceEnabled.first()) {
                preferencesRepository.setServiceEnabled(false)
            }
            stopDaylitServices(this@MainActivity)
        }
    }

    private fun syncPermissionAndServiceState() {
        val granted = PermissionHelper.hasAllCorePermissions(this)
        permissionsGranted.value = granted
        lifecycleScope.launch {
            try {
                val enabled = preferencesRepository.isServiceEnabled.first()
                if (granted) {
                    permissionWarningHighlighted.value = false
                    if (enabled) {
                        startDaylitServices(this@MainActivity)
                    }
                } else if (enabled) {
                    // 系统设置里撤销权限或老版本残留开启状态时，强制回落关闭并停止服务
                    preferencesRepository.setServiceEnabled(false)
                    stopDaylitServices(this@MainActivity)
                    permissionWarningHighlighted.value = true
                }
            } catch (e: Exception) {
                android.util.Log.e("MainActivity", "同步权限与服务状态失败", e)
            }
        }
    }
}

@Composable
fun MainScreen(
    hasAllPermissions: Boolean,
    permissionWarningHighlighted: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    isSystemBackgroundRestricted: Boolean = false,
    onToggleServiceRequest: (Boolean) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesRepository = remember { PreferencesRepository(context) }
    val isServiceEnabled by preferencesRepository.isServiceEnabled.collectAsState(initial = false)
    val autostartDismissed by preferencesRepository.autostartReminderDismissed.collectAsState(initial = true)
    val photosPerSession by preferencesRepository.photosPerSession
        .collectAsState(initial = PreferencesRepository.DEFAULT_PHOTOS_PER_SESSION)
    val sortingMode by preferencesRepository.sortingMode
        .collectAsState(initial = PreferencesRepository.DEFAULT_SORTING_MODE)
    val tempDndEnabled by preferencesRepository.tempDndEnabled
        .collectAsState(initial = false)
    val totalHandledCount by preferencesRepository.totalDeletedPhotos
        .collectAsState(initial = 0)
    val totalFreedBytes by preferencesRepository.totalFreedBytes
        .collectAsState(initial = 0L)
    val hasPreV37History by preferencesRepository.hasPreV37SortHistory
        .collectAsState(initial = false)
    val lastSeenVersion by preferencesRepository.lastSeenChangelogVersion.collectAsState(initial = null)
    val pkgInfo = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
    }
    val appVersion = remember(pkgInfo) { pkgInfo?.versionName.orEmpty() }
    LaunchedEffect(pkgInfo) {
        val upgraded = pkgInfo != null && (pkgInfo.lastUpdateTime - pkgInfo.firstInstallTime) > 60_000L
        preferencesRepository.ensurePreV37HistoryFlagInitialized(isUpgradedInstall = upgraded)
    }
    val hasUnreadChangelog = appVersion.isNotBlank() && lastSeenVersion != null && lastSeenVersion != appVersion
    var showChangelogDialog by remember { mutableStateOf(false) }
    var showStatsInfoDialog by remember { mutableStateOf(false) }
    val whatsNewItems = stringArrayResource(R.array.home_whats_new_items)

    val serviceStatus = resolveHomeServiceStatus(
        isServiceEnabled = isServiceEnabled,
        hasAllCorePermissions = hasAllPermissions
    )
    val effectiveRunning = serviceStatus == HomeServiceStatus.RUNNING
    val modeShortLabel = when (sortingMode) {
        SortingMode.STOCK_ONLY -> stringResource(R.string.mode_short_stock_only)
        SortingMode.INCREMENTAL_ALL -> stringResource(R.string.mode_short_incremental_all)
        SortingMode.INCREMENTAL_SELECTED -> stringResource(R.string.mode_short_incremental_selected)
        SortingMode.INCREMENTAL_ONLY -> stringResource(R.string.mode_short_incremental_only)
    }
    val statusText = when (serviceStatus) {
        HomeServiceStatus.RUNNING -> if (tempDndEnabled) {
            stringResource(R.string.main_running_temp_dnd)
        } else if (sortingMode == SortingMode.INCREMENTAL_ONLY) {
            stringResource(R.string.main_running_mode_only, modeShortLabel)
        } else {
            stringResource(R.string.main_running_with_mode, modeShortLabel, photosPerSession)
        }
        HomeServiceStatus.MISSING_PERMISSIONS -> stringResource(R.string.main_need_permissions)
        HomeServiceStatus.STOPPED -> stringResource(R.string.main_stopped_with_mode, modeShortLabel)
    }

    val scroll = rememberScrollState()
    val centered = scroll.maxValue == 0
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled

    LiquidGlassAmbientBackdropBox(showCustomWallpaper = true) { homeBackdrop ->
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
                val badgeShape = RoundedCornerShape(5.dp)
                Box(
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Surface(
                        shape = badgeShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clip(badgeShape)
                            .clickable {
                                showChangelogDialog = true
                                scope.launch {
                                    preferencesRepository.setLastSeenChangelogVersion(appVersion)
                                }
                            }
                    ) {
                        Text(
                            text = stringResource(R.string.home_whats_new_version, appVersion),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (hasUnreadChangelog) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .size(6.dp)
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

        if (totalHandledCount > 0 || totalFreedBytes > 0L) {
            Spacer(modifier = Modifier.height(6.dp))
            val statsLabel = when {
                totalFreedBytes > 0L && hasPreV37History -> stringResource(
                    R.string.home_cumulative_stats_since_v37,
                    totalHandledCount,
                    PreferencesRepository.formatStorageSize(totalFreedBytes)
                )
                totalFreedBytes > 0L -> stringResource(
                    R.string.home_cumulative_stats_with_space,
                    totalHandledCount,
                    PreferencesRepository.formatStorageSize(totalFreedBytes)
                )
                hasPreV37History -> stringResource(
                    R.string.home_cumulative_stats_count_since_v37,
                    totalHandledCount
                )
                else -> stringResource(
                    R.string.home_cumulative_stats_count_only,
                    totalHandledCount
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showStatsInfoDialog = true }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = statsLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_warning),
                    contentDescription = stringResource(R.string.home_stats_info_title),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.68f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // 首页主操作项统一 50dp 高度与 14dp 圆角，视觉齐整
        ServiceStatusToggleBar(
            isRunning = effectiveRunning,
            isWarning = serviceStatus == HomeServiceStatus.MISSING_PERMISSIONS && permissionWarningHighlighted,
            text = statusText,
            backdrop = homeBackdrop,
            onToggle = onToggleServiceRequest
        )

        Spacer(modifier = Modifier.height(12.dp))

        LiquidGlassButton(
            onClick = onOpenGallery,
            variant = LiquidGlassButtonVariant.SECONDARY,
            cornerRadius = 14.dp,
            backdrop = homeBackdrop,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(
                text = stringResource(R.string.home_open_gallery),
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        LiquidGlassButton(
            onClick = onOpenSettings,
            variant = LiquidGlassButtonVariant.PRIMARY,
            cornerRadius = 14.dp,
            backdrop = homeBackdrop,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(
                text = stringResource(R.string.home_open_settings),
                fontWeight = FontWeight.Medium
            )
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
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(16.dp))
                PaletteCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    WarningCardBody(
                        title = stringResource(R.string.home_battery_title),
                        body = stringResource(R.string.home_battery_body),
                        actionText = stringResource(R.string.home_battery_settings),
                        onAction = { openBatteryOptimizationSettings(context) }
                    )
                }
            }
        }

        // 自启动与后台运行卡：系统检测到后台受限时主动提示，否则作为一次性引导提醒（点击前往设置或不再提示后即收起，不再常驻主页）
        val showAutostartCard = isSystemBackgroundRestricted || !autostartDismissed
        AnimatedVisibility(
            visible = showAutostartCard,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(16.dp))
                PaletteCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_autostart_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                if (isSystemBackgroundRestricted) R.string.home_autostart_restricted_body
                                else R.string.home_autostart_body
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isSystemBackgroundRestricted) {
                                LiquidGlassButton(
                                    onClick = {
                                        scope.launch {
                                            preferencesRepository.setAutostartReminderDismissed(true)
                                        }
                                    },
                                    variant = LiquidGlassButtonVariant.NEUTRAL,
                                    cornerRadius = 12.dp,
                                    backdrop = homeBackdrop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_autostart_dismiss),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            LiquidGlassButton(
                                onClick = {
                                    scope.launch {
                                        preferencesRepository.setAutostartReminderDismissed(true)
                                    }
                                    AutostartHelper.openAutostartSettings(context)
                                },
                                variant = LiquidGlassButtonVariant.PRIMARY,
                                cornerRadius = 12.dp,
                                backdrop = homeBackdrop,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_battery_settings),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 首页最底部：两个小号并排方形带图彩蛋小游戏卡片
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
        ) {
            MiniGameSquareCard(
                title = stringResource(R.string.game_puzzle_title),
                subtitle = stringResource(R.string.game_puzzle_card_sub),
                isPuzzle = true,
                onClick = {
                    context.startActivity(Intent(context, PuzzleGameActivity::class.java))
                }
            )
            MiniGameSquareCard(
                title = stringResource(R.string.game_dust_title),
                subtitle = stringResource(R.string.game_dust_card_sub),
                isPuzzle = false,
                onClick = {
                    context.startActivity(Intent(context, LightDustGameActivity::class.java))
                }
            )
        }
    }
    }

    if (showStatsInfoDialog) {
        AlertDialog(
            onDismissRequest = { showStatsInfoDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.home_stats_info_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.home_stats_info_body,
                        totalHandledCount,
                        PreferencesRepository.formatStorageSize(totalFreedBytes)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showStatsInfoDialog = false }) {
                    Text(stringResource(R.string.reminder_done_btn))
                }
            }
        )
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
                val changelogReleases = remember(context) {
                    listOf(
                        "v3.7" to context.resources.getStringArray(R.array.home_whats_new_items),
                        "v3.6.2" to context.resources.getStringArray(R.array.changelog_v362_items),
                        "v3.6.1" to context.resources.getStringArray(R.array.changelog_v361_items),
                        "v3.6" to context.resources.getStringArray(R.array.changelog_v36_items),
                        "v3.5" to context.resources.getStringArray(R.array.changelog_v35_items),
                        "v3.4" to context.resources.getStringArray(R.array.changelog_v34_items),
                        "v3.3" to context.resources.getStringArray(R.array.changelog_v33_items),
                        "v3.2" to context.resources.getStringArray(R.array.changelog_v32_items),
                        "v3.1" to context.resources.getStringArray(R.array.changelog_v31_items),
                        "v3.0" to context.resources.getStringArray(R.array.changelog_v30_items),
                        "v2.5" to context.resources.getStringArray(R.array.changelog_v25_items)
                    )
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    changelogReleases.forEachIndexed { idx, (ver, items) ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = if (idx == 0) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Text(
                                    text = ver,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (idx == 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            items.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun ServiceStatusToggleBar(
    isRunning: Boolean,
    isWarning: Boolean,
    text: String,
    backdrop: LiquidGlassBackdrop? = null,
    onToggle: (Boolean) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val bgColor by animateColorAsState(
        targetValue = when {
            isRunning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glassEnabled) 0.58f else 0.78f)
            isWarning -> MaterialTheme.colorScheme.errorContainer.copy(alpha = if (glassEnabled) 0.62f else 0.78f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (glassEnabled) 0.62f else 1f)
        },
        animationSpec = tween(220),
        label = "serviceBarBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isRunning -> MaterialTheme.colorScheme.onPrimaryContainer
            isWarning -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "serviceBarText"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isRunning -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
            isWarning -> MaterialTheme.colorScheme.error.copy(alpha = 0.36f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
        },
        animationSpec = tween(220),
        label = "serviceBarBorder"
    )
    val shape = RoundedCornerShape(14.dp)
    val border = if (glassEnabled && !isWarning) {
        LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = borderColor,
            isDark = isDark,
            enabled = true,
            width = 1.dp
        )
    } else {
        BorderStroke(1.dp, borderColor)
    }
    val hasBackdrop = backdrop != null
    Surface(
        shape = shape,
        color = if (hasBackdrop) Color.Transparent else bgColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .liquidGlassSurface(
                backdrop = backdrop,
                shape = shape,
                tint = bgColor,
                isDark = isDark,
                enabled = hasBackdrop,
                cornerRadius = 14.dp,
                blurRadius = 18.dp,
                refraction = 10.dp,
                gaussianBlurOnly = !glassEnabled
            )
            .clickable { onToggle(!isRunning) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = text,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            LiquidGlassSwitch(
                checked = isRunning,
                onCheckedChange = onToggle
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
        LiquidGlassButton(
            onClick = onAction,
            variant = LiquidGlassButtonVariant.PRIMARY,
            cornerRadius = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
        ) {
            Text(actionText, fontWeight = FontWeight.Medium)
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

@Composable
private fun MiniGameSquareCard(
    title: String,
    subtitle: String,
    isPuzzle: Boolean,
    onClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val paletteColors = if (isDark) ThemeState.palette.cardDarkColors else ThemeState.palette.cardLightColors
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val tertiary = MaterialTheme.colorScheme.tertiary

    PaletteCard(
        modifier = Modifier
            .size(134.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentPadding = PaddingValues(10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val c0 = paletteColors.getOrElse(0) { primaryContainer }
                    val c1 = paletteColors.getOrElse(1) { primary.copy(alpha = 0.45f) }
                    val c2 = paletteColors.getOrElse(2) { tertiary.copy(alpha = 0.45f) }
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(c0.copy(alpha = 0.75f), c1.copy(alpha = 0.55f)),
                            start = Offset.Zero,
                            end = Offset(w, h)
                        )
                    )
                    if (isPuzzle) {
                        val gap = 3.dp.toPx()
                        val pad = 7.dp.toPx()
                        val tileW = (w - pad * 2f - gap * 2f) / 3f
                        val tileH = (h - pad * 2f - gap * 2f) / 3f
                        val tileColors = listOf(
                            primary.copy(alpha = 0.58f),
                            c1.copy(alpha = 0.85f),
                            c2.copy(alpha = 0.78f),
                            c2.copy(alpha = 0.65f),
                            primary.copy(alpha = 0.42f),
                            c0.copy(alpha = 0.90f),
                            c1.copy(alpha = 0.72f),
                            primary.copy(alpha = 0.50f)
                        )
                        for (r in 0..2) {
                            for (c in 0..2) {
                                val idx = r * 3 + c
                                if (idx == 8) continue // 右下角经典华容道空格
                                val left = pad + c * (tileW + gap)
                                val top = pad + r * (tileH + gap)
                                drawRoundRect(
                                    color = tileColors[idx],
                                    topLeft = Offset(left, top),
                                    size = Size(tileW, tileH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                            }
                        }
                    } else {
                        // 光尘捕手插画：飘落光尘 + 底部液态玻璃弧板
                        val orbs = listOf(
                            Triple(0.24f, 0.30f, 6.5.dp.toPx()),
                            Triple(0.62f, 0.24f, 5.5.dp.toPx()),
                            Triple(0.46f, 0.52f, 7.5.dp.toPx()),
                            Triple(0.76f, 0.50f, 4.8.dp.toPx())
                        )
                        orbs.forEachIndexed { i, (xf, yf, r) ->
                            val orbColor = when (i) {
                                2 -> Color(0xFFFFD166)
                                0 -> primary
                                1 -> c2
                                else -> c1
                            }
                            val center = Offset(w * xf, h * yf)
                            drawCircle(
                                color = orbColor.copy(alpha = 0.30f),
                                radius = r * 1.9f,
                                center = center
                            )
                            drawCircle(
                                color = orbColor.copy(alpha = 0.92f),
                                radius = r,
                                center = center
                            )
                        }
                        val barW = w * 0.46f
                        val barH = 7.dp.toPx()
                        val barLeft = (w - barW) / 2f
                        val barTop = h * 0.78f
                        drawRoundRect(
                            color = primary.copy(alpha = 0.55f),
                            topLeft = Offset(barLeft, barTop),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.75f),
                            topLeft = Offset(barLeft, barTop),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
