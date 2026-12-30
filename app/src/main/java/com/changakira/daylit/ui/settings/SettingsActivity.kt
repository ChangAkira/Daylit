package com.changakira.daylit.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.changakira.daylit.R
import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
import com.changakira.daylit.data.model.PhotoAction
import com.changakira.daylit.data.repository.CustomBgMaskStyle
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.SmartAvoidanceTier
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import com.changakira.daylit.service.WakeDiagnosticTracker
import com.changakira.daylit.ui.about.AboutActivity
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.ThemedTimePickerDialog
import com.changakira.daylit.ui.components.LiquidGlassRadioIndicator
import com.changakira.daylit.ui.components.LiquidGlassSlider
import com.changakira.daylit.ui.components.LiquidGlassSwitch
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.SectionDivider
import com.changakira.daylit.ui.components.SettingRow
import com.changakira.daylit.ui.components.UpdateChannelsDialog
import com.changakira.daylit.ui.onboarding.OnboardingActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.PaletteCatalog
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.AppLanguage
import com.changakira.daylit.util.CustomWallpaperManager
import com.changakira.daylit.util.DaylitBackupManager
import com.changakira.daylit.util.LocaleHelper
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.TempDndManager
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DndPickerTarget { START, END }

@StringRes
private fun deleteEffectNameRes(effect: DeleteEffect): Int = when (effect) {
    DeleteEffect.DUST -> R.string.delete_effect_dust
    DeleteEffect.FADE -> R.string.delete_effect_fade
    DeleteEffect.FOLD -> R.string.delete_effect_fold
    DeleteEffect.NONE -> R.string.delete_effect_none
}

@StringRes
private fun sortingModeTitleRes(mode: SortingMode): Int = when (mode) {
    SortingMode.STOCK_ONLY -> R.string.mode_stock_only_title
    SortingMode.INCREMENTAL_ALL -> R.string.mode_incremental_all_title
    SortingMode.INCREMENTAL_SELECTED -> R.string.mode_incremental_selected_title
    SortingMode.INCREMENTAL_ONLY -> R.string.mode_incremental_only_title
}

@StringRes
private fun sortingModeDescRes(mode: SortingMode): Int = when (mode) {
    SortingMode.STOCK_ONLY -> R.string.mode_stock_only_desc
    SortingMode.INCREMENTAL_ALL -> R.string.mode_incremental_all_desc
    SortingMode.INCREMENTAL_SELECTED -> R.string.mode_incremental_selected_desc
    SortingMode.INCREMENTAL_ONLY -> R.string.mode_incremental_only_desc
}

@StringRes
private fun sortingModeShortRes(mode: SortingMode): Int = when (mode) {
    SortingMode.STOCK_ONLY -> R.string.mode_short_stock_only
    SortingMode.INCREMENTAL_ALL -> R.string.mode_short_incremental_all
    SortingMode.INCREMENTAL_SELECTED -> R.string.mode_short_incremental_selected
    SortingMode.INCREMENTAL_ONLY -> R.string.mode_short_incremental_only
}

@StringRes
private fun deleteEffectDescRes(effect: DeleteEffect): Int = when (effect) {
    DeleteEffect.DUST -> R.string.delete_effect_dust_desc
    DeleteEffect.FADE -> R.string.delete_effect_fade_desc
    DeleteEffect.FOLD -> R.string.delete_effect_fold_desc
    DeleteEffect.NONE -> R.string.delete_effect_none_desc
}

@StringRes
private fun appLanguageNameRes(language: AppLanguage): Int = when (language) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.ZH -> R.string.settings_language_zh
    AppLanguage.EN -> R.string.settings_language_en
}

@StringRes
private fun smartAvoidanceChipRes(tier: SmartAvoidanceTier): Int = when (tier) {
    SmartAvoidanceTier.COMPACT -> R.string.settings_avoidance_chip_compact
    SmartAvoidanceTier.STANDARD -> R.string.settings_avoidance_chip_standard
    SmartAvoidanceTier.RELAXED -> R.string.settings_avoidance_chip_relaxed
    SmartAvoidanceTier.OFF -> R.string.settings_avoidance_chip_off
}

@StringRes
private fun smartAvoidanceBadgeRes(tier: SmartAvoidanceTier): Int = when (tier) {
    SmartAvoidanceTier.COMPACT -> R.string.settings_avoidance_badge_compact
    SmartAvoidanceTier.STANDARD -> R.string.settings_avoidance_badge_standard
    SmartAvoidanceTier.RELAXED -> R.string.settings_avoidance_badge_relaxed
    SmartAvoidanceTier.OFF -> R.string.settings_avoidance_badge_off
}

/**
 * 设置页五块：
 * ① 两个旋钮 ② 权限组（权限授予 + 无感删除）③ 外观与动效组（液态玻璃开关 + 主题颜色折叠 + 删除时折叠）
 * ④ 免打扰时段 ⑤ 相册与次级入口。
 */
class SettingsActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    private val corePermissionsGranted = mutableStateOf(false)
    private var hasAttemptedRuntimePrompt = false

    private val requestMultiplePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val stillMissingRuntime = PermissionHelper.missingRuntimePermissions(this)
        if (stillMissingRuntime.isEmpty() && !PermissionHelper.hasOverlayPermission(this)) {
            launchOverlayPermissionOnce()
        }
        corePermissionsGranted.value = PermissionHelper.hasAllCorePermissions(this)
    }

    private val requestOverlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        corePermissionsGranted.value = PermissionHelper.hasAllCorePermissions(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        corePermissionsGranted.value = PermissionHelper.hasAllCorePermissions(this)
        setContent {
            PHOTOSMANAGERTheme {
                SettingsScreen(
                    corePermissionsGranted = corePermissionsGranted.value,
                    onRequestCorePermissions = { requestCorePermissionsSafely() },
                    onBack = { finish() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        corePermissionsGranted.value = PermissionHelper.hasAllCorePermissions(this)
    }

    private fun requestCorePermissionsSafely() {
        if (PermissionHelper.hasAllCorePermissions(this)) {
            PermissionHelper.openAppDetailsSettings(this)
            return
        }
        val missingRuntime = PermissionHelper.missingRuntimePermissions(this)
        if (missingRuntime.isNotEmpty()) {
            val permanentlyDenied = hasAttemptedRuntimePrompt && missingRuntime.any { perm ->
                !ActivityCompat.shouldShowRequestPermissionRationale(this, perm)
            }
            if (permanentlyDenied) {
                PermissionHelper.openAppDetailsSettings(this)
            } else {
                hasAttemptedRuntimePrompt = true
                runCatching {
                    requestMultiplePermissionsLauncher.launch(missingRuntime.toTypedArray())
                }.onFailure {
                    PermissionHelper.openAppDetailsSettings(this)
                }
            }
            return
        }
        if (!PermissionHelper.hasOverlayPermission(this)) {
            launchOverlayPermissionOnce()
        }
    }

    private fun launchOverlayPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching {
            requestOverlayPermissionLauncher.launch(intent)
        }.onFailure {
            PermissionHelper.openAppDetailsSettings(this)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    corePermissionsGranted: Boolean,
    onRequestCorePermissions: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()

    val photosPerSession by preferencesRepository.photosPerSession
        .collectAsState(initial = PreferencesRepository.DEFAULT_PHOTOS_PER_SESSION)
    val nearbyCount by preferencesRepository.nearbyPhotosCount
        .collectAsState(initial = PreferencesRepository.DEFAULT_NEARBY_PHOTOS_COUNT)
    val dndEnabled by preferencesRepository.dndEnabled
        .collectAsState(initial = false)
    val tempDndEnabled by preferencesRepository.tempDndEnabled
        .collectAsState(initial = TempDndManager.isEnabled)
    val dndStart by preferencesRepository.dndStartMinute
        .collectAsState(initial = PreferencesRepository.DEFAULT_DND_START)
    val dndEnd by preferencesRepository.dndEndMinute
        .collectAsState(initial = PreferencesRepository.DEFAULT_DND_END)
    val enabledAlbums by preferencesRepository.enabledAlbums
        .collectAsState(initial = emptySet())
    val sortingMode by preferencesRepository.sortingMode
        .collectAsState(initial = PreferencesRepository.DEFAULT_SORTING_MODE)
    val incrementalOnlyScope by preferencesRepository.incrementalOnlyScope
        .collectAsState(initial = PreferencesRepository.DEFAULT_INCREMENTAL_SCOPE)
    val incrementalAlbums by preferencesRepository.incrementalAlbums
        .collectAsState(initial = emptySet())
    val unlimitedIncremental by preferencesRepository.unlimitedIncremental
        .collectAsState(initial = PreferencesRepository.DEFAULT_UNLIMITED_INCREMENTAL)
    val pendingIncrementalUris by preferencesRepository.pendingIncrementalUris
        .collectAsState(initial = emptyList())
    val liquidGlassEnabled by preferencesRepository.liquidGlassEnabled
        .collectAsState(initial = ThemeState.liquidGlassEnabled)
    val deleteEffect by preferencesRepository.deleteEffect
        .collectAsState(initial = PreferencesRepository.DEFAULT_DELETE_EFFECT)
    val deferAnimationEnabled by preferencesRepository.deferAnimationEnabled
        .collectAsState(initial = PreferencesRepository.DEFAULT_DEFER_ANIMATION_ENABLED)
    val onThisDayEnabled by preferencesRepository.onThisDayEnabled
        .collectAsState(initial = PreferencesRepository.DEFAULT_ON_THIS_DAY_ENABLED)
    val completionEpilogueEnabled by preferencesRepository.completionEpilogueEnabled
        .collectAsState(initial = PreferencesRepository.DEFAULT_COMPLETION_EPILOGUE_ENABLED)
    val screenOnPopupEnabled by preferencesRepository.screenOnPopupEnabled
        .collectAsState(initial = PreferencesRepository.DEFAULT_SCREEN_ON_POPUP_ENABLED)
    val smartAvoidanceTier by preferencesRepository.smartAvoidanceTier
        .collectAsState(initial = PreferencesRepository.DEFAULT_SMART_AVOIDANCE_TIER)
    val isServiceEnabled by preferencesRepository.isServiceEnabled
        .collectAsState(initial = true)
    val wakeDiagVersion by WakeDiagnosticTracker.version
        .collectAsState()

    var activeDndPicker by remember { mutableStateOf<DndPickerTarget?>(null) }
    var modeExpanded by remember { mutableStateOf(false) }
    var incSettingsExpanded by remember { mutableStateOf(false) }
    var themeExpanded by remember { mutableStateOf(false) }
    var deleteEffectExpanded by remember { mutableStateOf(false) }
    var activeIncUris by remember { mutableStateOf<Set<String>>(emptySet()) }

    suspend fun refreshActiveIncrementalSnapshot() {
        withContext(Dispatchers.IO) {
            SessionStore.restoreIfNeeded(context)
        }
        activeIncUris = SessionStore.queue
            .filter { it.fromIncremental && it.action == PhotoAction.KEEP }
            .map { it.photoInfo.uri }
            .toSet()
    }

    LaunchedEffect(incSettingsExpanded, pendingIncrementalUris.size) {
        refreshActiveIncrementalSnapshot()
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            scope.launch {
                val savedPath = CustomWallpaperManager.importWallpaper(context, pickedUri)
                if (savedPath != null) {
                    ThemeState.updateCustomBackground(
                        path = savedPath,
                        blurDp = ThemeState.customBgBlurDp,
                        maskAlpha = ThemeState.customBgMaskAlpha,
                        maskStyle = ThemeState.customBgMaskStyle
                    )
                    preferencesRepository.setCustomBgPath(savedPath)
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.settings_bg_upload_ok),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.settings_bg_upload_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    var allFilesGranted by remember {
        mutableStateOf(PermissionHelper.canDeleteWithoutConfirm(context))
    }
    var exactAlarmGranted by remember {
        mutableStateOf(PermissionHelper.canScheduleExactAlarms(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allFilesGranted = PermissionHelper.canDeleteWithoutConfirm(context)
                exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
                scope.launch {
                    refreshActiveIncrementalSnapshot()
                    withContext(Dispatchers.IO) {
                        photoRepository.syncStoredAlbums(preferencesRepository, forceRefresh = true)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val releasableIncCount = remember(pendingIncrementalUris, activeIncUris) {
        (pendingIncrementalUris.toSet() + activeIncUris).size
    }

    LiquidGlassAmbientBackdropBox(showCustomWallpaper = true) { _ ->
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LiquidGlassTopBar(
                title = { Text(stringResource(R.string.settings_title)) },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ① 模式 + 相册设置 + 增量模式设置折叠框（同一分组节，二级展开项统一缩进与边框容器）
            item {
                var showAlbumInfoDialog by remember { mutableStateOf(false) }
                var showIncrementalInfoDialog by remember { mutableStateOf(false) }
                var showReleaseInfoDialog by remember { mutableStateOf(false) }
                var showReleaseIncConfirmDialog by remember { mutableStateOf(false) }
                var showOnThisDayInfoDialog by remember { mutableStateOf(false) }
                val modeArrowRotation by animateFloatAsState(
                    targetValue = if (modeExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "modeChevron"
                )
                val incArrowRotation by animateFloatAsState(
                    targetValue = if (incSettingsExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "incChevron"
                )
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_mode_title),
                        value = stringResource(sortingModeShortRes(sortingMode)),
                        arrowRotation = modeArrowRotation,
                        onClick = { modeExpanded = !modeExpanded }
                    )
                    AnimatedVisibility(
                        visible = modeExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        SettingsNestedBox {
                            SortingMode.ordered.forEachIndexed { idx, mode ->
                                if (idx > 0) {
                                    SettingsNestedDivider()
                                }
                                val selected = mode == sortingMode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            scope.launch {
                                                preferencesRepository.setSortingMode(mode)
                                                SessionPreloader.invalidatePreparedRound()
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LiquidGlassRadioIndicator(
                                        selected = selected,
                                        onClick = {
                                            scope.launch {
                                                preferencesRepository.setSortingMode(mode)
                                                SessionPreloader.invalidatePreparedRound()
                                            }
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(sortingModeTitleRes(mode)),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(sortingModeDescRes(mode)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (mode == SortingMode.INCREMENTAL_ONLY) {
                                    AnimatedVisibility(
                                        visible = sortingMode == SortingMode.INCREMENTAL_ONLY,
                                        enter = expandVertically(
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        ) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 48.dp, end = 14.dp, top = 2.dp, bottom = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            IncrementalScopeChip(
                                                label = stringResource(R.string.settings_incremental_scope_all),
                                                selected = incrementalOnlyScope == IncrementalScope.ALL_ALBUMS,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    scope.launch {
                                                        preferencesRepository.setIncrementalOnlyScope(IncrementalScope.ALL_ALBUMS)
                                                        SessionPreloader.invalidatePreparedRound()
                                                    }
                                                }
                                            )
                                            IncrementalScopeChip(
                                                label = stringResource(R.string.settings_incremental_scope_selected),
                                                selected = incrementalOnlyScope == IncrementalScope.SELECTED_ALBUMS,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    scope.launch {
                                                        preferencesRepository.setIncrementalOnlyScope(IncrementalScope.SELECTED_ALBUMS)
                                                        SessionPreloader.invalidatePreparedRound()
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.settings_album),
                        labelExtra = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = stringResource(R.string.settings_album_info_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { showAlbumInfoDialog = true }
                                    .padding(4.dp)
                            )
                        },
                        value = if (enabledAlbums.isEmpty()) stringResource(R.string.settings_album_none)
                        else stringResource(R.string.settings_album_count, enabledAlbums.size),
                        onClick = {
                            context.startActivity(Intent(context, AlbumPickerActivity::class.java))
                        }
                    )
                    SectionDivider()
                    val usingAllIncrementalAlbums = sortingMode == SortingMode.INCREMENTAL_ALL ||
                        (sortingMode == SortingMode.INCREMENTAL_ONLY &&
                            incrementalOnlyScope == IncrementalScope.ALL_ALBUMS)
                    val incAlbumSummary = when {
                        usingAllIncrementalAlbums -> stringResource(R.string.settings_incremental_albums_all_mode)
                        incrementalAlbums.isEmpty() -> stringResource(R.string.settings_album_none)
                        else -> stringResource(R.string.settings_album_count, incrementalAlbums.size)
                    }
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_inc_box_title),
                        value = if (releasableIncCount > 0) {
                            stringResource(R.string.settings_inc_release_pending_n, releasableIncCount)
                        } else {
                            incAlbumSummary
                        },
                        arrowRotation = incArrowRotation,
                        onClick = { incSettingsExpanded = !incSettingsExpanded }
                    )
                    AnimatedVisibility(
                        visible = incSettingsExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        SettingsNestedBox {
                            // 1. 原「增量相册设置」
                            SettingRow(
                                label = stringResource(R.string.settings_incremental_albums),
                                modifier = Modifier.padding(horizontal = 2.dp),
                                labelExtra = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_warning),
                                        contentDescription = stringResource(R.string.settings_incremental_albums_info_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(start = 2.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { showIncrementalInfoDialog = true }
                                            .padding(4.dp)
                                    )
                                },
                                value = incAlbumSummary,
                                onClick = {
                                    context.startActivity(AlbumPickerActivity.createIncrementalIntent(context))
                                }
                            )
                            SettingsNestedDivider()
                            // 2. 「对增量不限制数量」开关
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val next = !unlimitedIncremental
                                        scope.launch {
                                            preferencesRepository.setUnlimitedIncremental(next)
                                            SessionPreloader.invalidatePreparedRound()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_inc_unlimited_label),
                                        fontSize = 14.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(
                                            if (unlimitedIncremental) R.string.settings_inc_unlimited_on_desc
                                            else R.string.settings_inc_unlimited_off_desc
                                        ),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LiquidGlassSwitch(
                                    checked = unlimitedIncremental,
                                    onCheckedChange = { enabled ->
                                        scope.launch {
                                            preferencesRepository.setUnlimitedIncremental(enabled)
                                            SessionPreloader.invalidatePreparedRound()
                                        }
                                    }
                                )
                            }
                            SettingsNestedDivider()
                            // 3. 「增量释放」（带完整说明文案与说明弹窗，危险操作表述收进说明中）
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_inc_release_label),
                                            fontSize = 14.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            painter = painterResource(R.drawable.ic_warning),
                                            contentDescription = stringResource(R.string.settings_inc_release_info_title),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(start = 2.dp)
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .clickable { showReleaseInfoDialog = true }
                                                .padding(3.5.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (releasableIncCount > 0) {
                                                "· " + stringResource(R.string.settings_inc_release_pending_n, releasableIncCount)
                                            } else {
                                                "· " + stringResource(R.string.settings_inc_release_empty)
                                            },
                                            fontSize = 12.sp,
                                            color = if (releasableIncCount > 0) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.settings_inc_release_desc),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LiquidGlassButton(
                                    onClick = { showReleaseIncConfirmDialog = true },
                                    variant = LiquidGlassButtonVariant.DANGER,
                                    cornerRadius = 11.dp,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_inc_release_btn),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.settings_on_this_day_label),
                        labelExtra = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = stringResource(R.string.settings_on_this_day_info_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { showOnThisDayInfoDialog = true }
                                    .padding(4.dp)
                            )
                        },
                        trailing = {
                            LiquidGlassSwitch(
                                checked = onThisDayEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        preferencesRepository.setOnThisDayEnabled(enabled)
                                        SessionPreloader.invalidatePreparedRound()
                                    }
                                }
                            )
                        }
                    )
                }
                if (showOnThisDayInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showOnThisDayInfoDialog = false },
                        title = { Text(stringResource(R.string.settings_on_this_day_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_on_this_day_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showAlbumInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showAlbumInfoDialog = false },
                        title = { Text(stringResource(R.string.settings_album_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_album_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showIncrementalInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showIncrementalInfoDialog = false },
                        title = { Text(stringResource(R.string.settings_incremental_albums_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_incremental_albums_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showReleaseInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showReleaseInfoDialog = false },
                        title = { Text(stringResource(R.string.settings_inc_release_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_inc_release_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showReleaseIncConfirmDialog) {
                    AlertDialog(
                        onDismissRequest = { showReleaseIncConfirmDialog = false },
                        title = {
                            Text(
                                text = stringResource(R.string.settings_inc_release_dialog_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_inc_release_dialog_body, releasableIncCount),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        dismissButton = {
                            TextButton(onClick = { showReleaseIncConfirmDialog = false }) {
                                Text(stringResource(R.string.confirm_cancel))
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showReleaseIncConfirmDialog = false
                                    scope.launch {
                                        val released = IncrementalPhotoTracker.releaseCurrentIncremental(context)
                                        activeIncUris = emptySet()
                                        Toast.makeText(
                                            context.applicationContext,
                                            if (released > 0) {
                                                context.getString(R.string.settings_inc_release_done_toast, released)
                                            } else {
                                                context.getString(R.string.settings_inc_release_none_toast)
                                            },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_inc_release_confirm),
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    )
                }
            }

            // ② 两个旋钮 + 临时免打扰 + 免打扰时段（同一分组节，中间用细分割线无留空衔接）
            item {
                var showTempDndInfoDialog by remember { mutableStateOf(false) }
                var showDndInfoDialog by remember { mutableStateOf(false) }
                var showEpilogueInfoDialog by remember { mutableStateOf(false) }
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        DetentDial(
                            label = stringResource(R.string.dial_session),
                            value = photosPerSession,
                            presets = SESSION_PRESETS,
                            unitRes = R.string.unit_pics,
                            modifier = Modifier.weight(1f),
                            onValueChange = { newValue ->
                                scope.launch { preferencesRepository.setPhotosPerSession(newValue) }
                            }
                        )
                        DetentDial(
                            label = stringResource(R.string.dial_nearby),
                            value = nearbyCount,
                            presets = NEARBY_PRESETS,
                            unitRes = R.string.unit_pics,
                            modifier = Modifier.weight(1f),
                            onValueChange = { newValue ->
                                scope.launch { preferencesRepository.setNearbyPhotosCount(newValue) }
                            }
                        )
                    }
                    SectionDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !screenOnPopupEnabled
                                scope.launch {
                                    preferencesRepository.setScreenOnPopupEnabled(next)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_screen_on_popup_label),
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (screenOnPopupEnabled) R.string.settings_screen_on_popup_on_desc
                                    else R.string.settings_screen_on_popup_off_desc
                                ),
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LiquidGlassSwitch(
                            checked = screenOnPopupEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    preferencesRepository.setScreenOnPopupEnabled(enabled)
                                }
                            }
                        )
                    }
                    AnimatedVisibility(
                        visible = screenOnPopupEnabled,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        SettingsNestedBox {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_avoidance_title),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(smartAvoidanceBadgeRes(smartAvoidanceTier)),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (smartAvoidanceTier.isEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SmartAvoidanceTier.ordered.forEach { tier ->
                                        IncrementalScopeChip(
                                            label = stringResource(smartAvoidanceChipRes(tier)),
                                            selected = smartAvoidanceTier == tier,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                scope.launch {
                                                    preferencesRepository.setSmartAvoidanceTier(tier)
                                                }
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = if (smartAvoidanceTier.isEnabled) {
                                        stringResource(
                                            R.string.settings_avoidance_desc_active,
                                            stringResource(smartAvoidanceChipRes(smartAvoidanceTier))
                                        )
                                    } else {
                                        stringResource(R.string.settings_avoidance_desc_off)
                                    },
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.temp_dnd_label),
                        labelExtra = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = stringResource(R.string.temp_dnd_info_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { showTempDndInfoDialog = true }
                                    .padding(4.dp)
                            )
                        },
                        trailing = {
                            LiquidGlassSwitch(
                                checked = tempDndEnabled,
                                onCheckedChange = { enabled ->
                                    TempDndManager.setEnabledAsync(context, enabled, showToast = false)
                                }
                            )
                        }
                    )
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.dnd_title),
                        labelExtra = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = stringResource(R.string.dnd_info_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { showDndInfoDialog = true }
                                    .padding(4.dp)
                            )
                        },
                        trailing = {
                            LiquidGlassSwitch(
                                checked = dndEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch { preferencesRepository.setDndEnabled(enabled) }
                                }
                            )
                        }
                    )
                    AnimatedVisibility(
                        visible = dndEnabled,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        SettingsNestedBox {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DndTimeField(
                                    captionRes = R.string.dnd_start,
                                    minute = dndStart,
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeDndPicker = DndPickerTarget.START }
                                )
                                Text(
                                    text = "—",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                DndTimeField(
                                    captionRes = R.string.dnd_end,
                                    minute = dndEnd,
                                    modifier = Modifier.weight(1f),
                                    onClick = { activeDndPicker = DndPickerTarget.END }
                                )
                            }
                        }
                    }
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.settings_epilogue_label),
                        labelExtra = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = stringResource(R.string.settings_epilogue_info_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { showEpilogueInfoDialog = true }
                                    .padding(4.dp)
                            )
                        },
                        trailing = {
                            LiquidGlassSwitch(
                                checked = completionEpilogueEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        preferencesRepository.setCompletionEpilogueEnabled(enabled)
                                    }
                                }
                            )
                        }
                    )
                }
                if (showEpilogueInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showEpilogueInfoDialog = false },
                        title = { Text(stringResource(R.string.settings_epilogue_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_epilogue_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showTempDndInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showTempDndInfoDialog = false },
                        title = { Text(stringResource(R.string.temp_dnd_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.temp_dnd_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showDndInfoDialog) {
                    AlertDialog(
                        onDismissRequest = { showDndInfoDialog = false },
                        title = { Text(stringResource(R.string.dnd_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.dnd_system_follow_note),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
            }

            // ⑦ 外观与动效组：液态玻璃开关 + 主题颜色（折叠展开）+ 删除时（折叠展开）
            item {
                val activePalette = ThemeState.palette
                val useDynamic = ThemeState.isDynamicWallpaper
                val isDark = isSystemInDarkTheme()
                val previewDots = if (useDynamic) {
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                        MaterialTheme.colorScheme.tertiary
                    )
                } else {
                    if (isDark) activePalette.cardDarkColors else activePalette.cardLightColors
                }
                val activeThemeTitle = if (useDynamic) {
                    stringResource(R.string.palette_dynamic)
                } else {
                    stringResource(activePalette.nameRes).substringBefore(" · ")
                }
                val themeArrowRotation by animateFloatAsState(
                    targetValue = if (themeExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "themeChevron"
                )
                val deleteArrowRotation by animateFloatAsState(
                    targetValue = if (deleteEffectExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "deleteEffectChevron"
                )

                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    // 液态玻璃开关（默认开启）
                    SettingRow(
                        label = stringResource(R.string.settings_liquid_glass),
                        trailing = {
                            LiquidGlassSwitch(
                                checked = liquidGlassEnabled,
                                onCheckedChange = { enabled ->
                                    ThemeState.setLiquidGlass(enabled)
                                    scope.launch {
                                        preferencesRepository.setLiquidGlassEnabled(enabled)
                                    }
                                }
                            )
                        }
                    )

                    SectionDivider()

                    // 主题颜色（可折叠内联色卡网格：顶部支持跟随系统壁纸 + 8 套 GitHub 经典色卡）
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_theme),
                        value = activeThemeTitle,
                        arrowRotation = themeArrowRotation,
                        labelExtra = {
                            Row(
                                modifier = Modifier.padding(start = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                previewDots.take(3).forEach { color ->
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                }
                            }
                        },
                        onClick = { themeExpanded = !themeExpanded }
                    )
                    AnimatedVisibility(
                        visible = themeExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CustomWallpaperSettingsPanel(
                                onPickImage = { wallpaperPickerLauncher.launch("image/*") },
                                onClearImage = {
                                    ThemeState.updateCustomBackground(
                                        path = "",
                                        blurDp = ThemeState.customBgBlurDp,
                                        maskAlpha = ThemeState.customBgMaskAlpha,
                                        maskStyle = ThemeState.customBgMaskStyle
                                    )
                                    scope.launch {
                                        CustomWallpaperManager.clearWallpaper(context)
                                        preferencesRepository.setCustomBgPath(null)
                                        Toast.makeText(
                                            context.applicationContext,
                                            context.getString(R.string.settings_bg_cleared),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onPersistBlur = { blur ->
                                    scope.launch { preferencesRepository.setCustomBgBlurDp(blur) }
                                },
                                onPersistMaskStyle = { style ->
                                    scope.launch { preferencesRepository.setCustomBgMaskStyle(style) }
                                },
                                onPersistMaskAlpha = { alpha ->
                                    scope.launch { preferencesRepository.setCustomBgMaskAlpha(alpha) }
                                }
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                DynamicWallpaperThemeCard(
                                    isDark = isDark,
                                    isSelected = useDynamic,
                                    onClick = {
                                        detentTick(context)
                                        ThemeState.select(PaletteCatalog.DYNAMIC_WALLPAPER_ID)
                                        scope.launch {
                                            preferencesRepository.setThemePalette(PaletteCatalog.DYNAMIC_WALLPAPER_ID)
                                        }
                                    }
                                )
                            }
                            PaletteCatalog.ordered.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { palette ->
                                        MonetSwatchCard(
                                            palette = palette,
                                            isDark = isDark,
                                            isSelected = !useDynamic && palette.id == activePalette.id,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                detentTick(context)
                                                ThemeState.select(palette.id)
                                                scope.launch {
                                                    preferencesRepository.setThemePalette(palette.id)
                                                }
                                            }
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    SectionDivider()

                    // 删除时（可折叠三选一：见光成尘 -> 褪色沉降 -> 折收吸入，无震动）
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_delete_effect),
                        value = stringResource(deleteEffectNameRes(deleteEffect)),
                        arrowRotation = deleteArrowRotation,
                        onClick = { deleteEffectExpanded = !deleteEffectExpanded }
                    )
                    AnimatedVisibility(
                        visible = deleteEffectExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DeleteEffect.ordered.forEach { option ->
                                DeleteEffectOptionRow(
                                    title = stringResource(deleteEffectNameRes(option)),
                                    description = stringResource(deleteEffectDescRes(option)),
                                    selected = option == deleteEffect,
                                    onClick = {
                                        scope.launch {
                                            preferencesRepository.setDeleteEffect(option)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    SectionDivider()

                    // 延迟处理时动画开关（跟在删除时之后，仅一个开关控制开启/关闭）
                    SettingRow(
                        label = stringResource(R.string.settings_defer_anim),
                        trailing = {
                            LiquidGlassSwitch(
                                checked = deferAnimationEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        preferencesRepository.setDeferAnimationEnabled(enabled)
                                    }
                                }
                            )
                        }
                    )
                }
            }

            // ⑦ 权限组：权限授予（上方）+ 无感删除 + 精确提醒闹钟
            item {
                var showCostDialog by remember { mutableStateOf(false) }
                var showExactAlarmDialog by remember { mutableStateOf(false) }
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    SettingRow(
                        label = stringResource(R.string.settings_permissions),
                        value = stringResource(
                            if (corePermissionsGranted) R.string.settings_perms_granted
                            else R.string.settings_perms_missing
                        ),
                        onClick = onRequestCorePermissions
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        SectionDivider()
                        SettingRow(
                            label = stringResource(R.string.settings_all_files),
                            labelExtra = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_warning),
                                    contentDescription = stringResource(R.string.settings_all_files_warn),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(start = 2.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { showCostDialog = true }
                                        .padding(4.dp)
                                )
                            },
                            value = stringResource(
                                if (allFilesGranted) R.string.settings_all_files_on
                                else R.string.settings_all_files_off
                            ),
                            onClick = { PermissionHelper.openAllFilesAccess(context) }
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SectionDivider()
                        SettingRow(
                            label = stringResource(R.string.settings_exact_alarm),
                            labelExtra = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_warning),
                                    contentDescription = stringResource(R.string.settings_exact_alarm_info_title),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(start = 2.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { showExactAlarmDialog = true }
                                        .padding(4.dp)
                                )
                            },
                            value = stringResource(
                                if (exactAlarmGranted) R.string.settings_exact_alarm_on
                                else R.string.settings_exact_alarm_off
                            ),
                            onClick = { PermissionHelper.openExactAlarmSettings(context) }
                        )
                    }
                }
                if (showCostDialog) {
                    AlertDialog(
                        onDismissRequest = { showCostDialog = false },
                        title = { Text(stringResource(R.string.settings_all_files_warn_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_all_files_warn_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {}
                    )
                }
                if (showExactAlarmDialog) {
                    AlertDialog(
                        onDismissRequest = { showExactAlarmDialog = false },
                        title = { Text(stringResource(R.string.settings_exact_alarm_info_title)) },
                        text = {
                            Text(
                                text = stringResource(R.string.settings_exact_alarm_info_body),
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showExactAlarmDialog = false
                                PermissionHelper.openExactAlarmSettings(context)
                            }) {
                                Text(stringResource(R.string.perm_grant_now))
                            }
                        }
                    )
                }
            }

            // ⑧ 其他次级入口（语言切换、换机备份恢复、使用引导、快捷方式教程、检查更新、关于）
            item {
                var languageExpanded by remember { mutableStateOf(false) }
                var backupExpanded by remember { mutableStateOf(false) }
                var isBackupWorking by remember { mutableStateOf(false) }
                var showUpdateDialog by remember { mutableStateOf(false) }
                var currentLanguage by remember { mutableStateOf(LocaleHelper.getLanguage(context)) }
                val langArrowRotation by animateFloatAsState(
                    targetValue = if (languageExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "languageChevron"
                )
                val backupArrowRotation by animateFloatAsState(
                    targetValue = if (backupExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "backupChevron"
                )
                val exportBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { destUri: Uri? ->
                    if (destUri != null) {
                        isBackupWorking = true
                        scope.launch {
                            val res = DaylitBackupManager.exportToUri(context, destUri)
                            isBackupWorking = false
                            Toast.makeText(
                                context.applicationContext,
                                context.getString(
                                    if (res.isSuccess) R.string.settings_backup_export_ok
                                    else R.string.settings_backup_export_failed
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                val importBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { srcUri: Uri? ->
                    if (srcUri != null) {
                        isBackupWorking = true
                        scope.launch {
                            val res = DaylitBackupManager.importFromUri(context, srcUri)
                            isBackupWorking = false
                            res.onSuccess { summary ->
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(
                                        R.string.settings_backup_import_ok,
                                        summary.restoredTagsCount,
                                        summary.restoredLikesCount,
                                        summary.restoredLocksCount
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onFailure {
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(R.string.settings_backup_import_failed),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_language),
                        value = stringResource(appLanguageNameRes(currentLanguage)),
                        arrowRotation = langArrowRotation,
                        onClick = { languageExpanded = !languageExpanded }
                    )
                    AnimatedVisibility(
                        visible = languageExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        SettingsNestedBox {
                            AppLanguage.ordered.forEachIndexed { idx, lang ->
                                if (idx > 0) {
                                    SettingsNestedDivider()
                                }
                                val selected = lang == currentLanguage
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentLanguage = lang
                                            languageExpanded = false
                                            LocaleHelper.setLanguage(context, lang)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LiquidGlassRadioIndicator(
                                        selected = selected,
                                        onClick = {
                                            currentLanguage = lang
                                            languageExpanded = false
                                            LocaleHelper.setLanguage(context, lang)
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(appLanguageNameRes(lang)),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    SectionDivider()
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_backup_title),
                        value = stringResource(R.string.settings_backup_value),
                        arrowRotation = backupArrowRotation,
                        onClick = { backupExpanded = !backupExpanded }
                    )
                    AnimatedVisibility(
                        visible = backupExpanded,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        SettingsNestedBox {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_backup_desc),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LiquidGlassButton(
                                        onClick = {
                                            exportBackupLauncher.launch(
                                                DaylitBackupManager.suggestedBackupFileName()
                                            )
                                        },
                                        enabled = !isBackupWorking,
                                        variant = LiquidGlassButtonVariant.PRIMARY,
                                        cornerRadius = 11.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_backup_export_btn),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    LiquidGlassButton(
                                        onClick = {
                                            importBackupLauncher.launch(
                                                arrayOf("application/json", "application/octet-stream", "*/*")
                                            )
                                        },
                                        enabled = !isBackupWorking,
                                        variant = LiquidGlassButtonVariant.SECONDARY,
                                        cornerRadius = 11.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_backup_import_btn),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.main_open_guide),
                        onClick = {
                            context.startActivity(
                                Intent(context, OnboardingActivity::class.java)
                                    .putExtra(OnboardingActivity.EXTRA_FROM_SETTINGS, true)
                            )
                        }
                    )
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.settings_shortcut_guide),
                        onClick = {
                            context.startActivity(Intent(context, ShortcutGuideActivity::class.java))
                        }
                    )
                    SectionDivider()
                    var showWakeDiagDialog by remember { mutableStateOf(false) }
                    val wakeDiagCount = remember(wakeDiagVersion) {
                        WakeDiagnosticTracker.count()
                    }
                    SettingRow(
                        label = stringResource(R.string.settings_wake_diag_title),
                        value = if (wakeDiagCount > 0) {
                            stringResource(R.string.settings_wake_diag_count, wakeDiagCount)
                        } else {
                            stringResource(R.string.settings_wake_diag_empty)
                        },
                        onClick = { showWakeDiagDialog = true }
                    )
                    if (showWakeDiagDialog) {
                        val diagReport = remember(
                            wakeDiagVersion,
                            smartAvoidanceTier,
                            screenOnPopupEnabled,
                            isServiceEnabled,
                            tempDndEnabled,
                            dndEnabled
                        ) {
                            WakeDiagnosticTracker.buildReport(
                                context = context,
                                tier = smartAvoidanceTier,
                                screenOnPopupEnabled = screenOnPopupEnabled,
                                serviceEnabled = isServiceEnabled,
                                tempDndEnabled = tempDndEnabled,
                                scheduledDndEnabled = dndEnabled
                            )
                        }
                        AlertDialog(
                            onDismissRequest = { showWakeDiagDialog = false },
                            title = {
                                Text(
                                    text = stringResource(R.string.settings_wake_diag_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            text = {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_wake_diag_hint),
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 290.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        border = BorderStroke(
                                            width = 0.7.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        )
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                text = diagReport,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .verticalScroll(rememberScrollState())
                                                    .padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            dismissButton = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (wakeDiagCount > 0) {
                                        TextButton(
                                            onClick = {
                                                WakeDiagnosticTracker.clear()
                                                Toast.makeText(
                                                    context.applicationContext,
                                                    context.getString(R.string.settings_wake_diag_cleared_toast),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_wake_diag_clear_btn),
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    TextButton(onClick = { showWakeDiagDialog = false }) {
                                        Text(stringResource(R.string.cd_close))
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("DaylitWakeDiagnostics", diagReport))
                                        Toast.makeText(
                                            context.applicationContext,
                                            context.getString(R.string.settings_wake_diag_copied_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_wake_diag_copy_btn),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        )
                    }
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.about_check_update),
                        value = stringResource(R.string.about_check_update_value),
                        onClick = { showUpdateDialog = true }
                    )
                    SectionDivider()
                    SettingRow(
                        label = stringResource(R.string.settings_about),
                        onClick = {
                            context.startActivity(Intent(context, AboutActivity::class.java))
                        }
                    )
                }
                if (showUpdateDialog) {
                    UpdateChannelsDialog(onDismiss = { showUpdateDialog = false })
                }
            }
        }
    }
    }

    // 随当前应用配色动态着色的 Material 3 时间选择框
    activeDndPicker?.let { target ->
        val isStart = target == DndPickerTarget.START
        val initialMinute = if (isStart) dndStart else dndEnd
        val caption = stringResource(if (isStart) R.string.dnd_start else R.string.dnd_end)
        ThemedTimePickerDialog(
            title = stringResource(R.string.dnd_picker_title, caption),
            initialMinute = initialMinute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context),
            onDismiss = { activeDndPicker = null },
            onConfirm = { hour, minute ->
                activeDndPicker = null
                val totalMinutes = hour * 60 + minute
                scope.launch {
                    if (isStart) {
                        preferencesRepository.setDndStartMinute(totalMinutes)
                    } else {
                        preferencesRepository.setDndEndMinute(totalMinutes)
                    }
                }
            }
        )
    }
}

/**
 * 二级折叠展开容器：提供左右 14dp 缩进、微调内层底色与清晰外边框（与「主页与设置页背景」二级框视觉对齐），
 * 让「模式」「增量模式设置」「免打扰时段」等展开区与一级设置项层次分明。
 */
@Composable
private fun SettingsNestedBox(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val shape = RoundedCornerShape(14.dp)
    val containerColor = if (isDark) {
        lerp(
            MaterialTheme.colorScheme.surfaceContainerLowest,
            MaterialTheme.colorScheme.primaryContainer,
            0.12f
        ).copy(alpha = if (glassEnabled) 0.56f else 0.88f)
    } else {
        lerp(
            MaterialTheme.colorScheme.surfaceContainerLow,
            MaterialTheme.colorScheme.primaryContainer,
            0.15f
        ).copy(alpha = if (glassEnabled) 0.66f else 0.94f)
    }
    val borderColor = lerp(
        MaterialTheme.colorScheme.outlineVariant,
        MaterialTheme.colorScheme.primary,
        0.24f
    ).copy(alpha = if (isDark) 0.55f else 0.72f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp),
        shape = shape,
        color = containerColor,
        border = BorderStroke(width = 0.9.dp, color = borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsNestedDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
    )
}

@Composable
private fun ExpandableSettingRow(
    label: String,
    value: String,
    arrowRotation: Float,
    onClick: () -> Unit,
    labelExtra: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            labelExtra?.invoke()
        }
        Text(
            text = value,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier
                .size(20.dp)
                .rotate(arrowRotation)
        )
    }
}

@Composable
private fun DeleteEffectOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = tween(180),
        label = "deleteEffectOptionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(180),
        label = "deleteEffectOptionBorder"
    )
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = containerColor,
        border = BorderStroke(if (selected) 1.2.dp else 0.6.dp, borderColor)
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
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (selected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}


@Composable
private fun DndTimeField(
    @StringRes captionRes: Int,
    minute: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val caption = stringResource(captionRes)
    val clockText = formatMinute(minute)
    val description = stringResource(R.string.dnd_time_desc, caption, clockText)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = clockText,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatMinute(minute: Int): String =
    String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)

@Composable
private fun CustomWallpaperSettingsPanel(
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onPersistBlur: (Float) -> Unit,
    onPersistMaskStyle: (CustomBgMaskStyle) -> Unit,
    onPersistMaskAlpha: (Float) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val customPath = ThemeState.customBgPath
    val hasCustomBg = customPath.isNotBlank() && remember(customPath) { File(customPath).exists() }
    val blurDp = ThemeState.customBgBlurDp
    val maskAlpha = ThemeState.customBgMaskAlpha
    val maskStyle = ThemeState.customBgMaskStyle
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = if (glassEnabled) {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (isDark) 0.36f else 0.52f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = glassEnabled,
            width = if (glassEnabled) 0.85.dp else 0.6.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_bg_section_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassButton(
                    onClick = onPickImage,
                    variant = LiquidGlassButtonVariant.SECONDARY,
                    cornerRadius = 11.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (hasCustomBg) R.string.settings_bg_replace else R.string.settings_bg_upload
                        ),
                        fontWeight = FontWeight.Medium
                    )
                }
                if (hasCustomBg) {
                    LiquidGlassButton(
                        onClick = onClearImage,
                        variant = LiquidGlassButtonVariant.NEUTRAL,
                        cornerRadius = 11.dp,
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_bg_clear),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = hasCustomBg,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                    )
                    // 1. 自定义模糊程度
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_bg_blur_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${blurDp.roundToInt()} dp",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LiquidGlassSlider(
                        value = blurDp,
                        valueRange = 0f..28f,
                        onValueChange = { nextBlur ->
                            ThemeState.updateCustomBackground(
                                path = ThemeState.customBgPath,
                                blurDp = nextBlur,
                                maskAlpha = ThemeState.customBgMaskAlpha,
                                maskStyle = ThemeState.customBgMaskStyle
                            )
                        },
                        onValueChangeFinished = {
                            onPersistBlur(ThemeState.customBgBlurDp)
                        }
                    )

                    // 2. 清晰蒙版色调：轻微淡白色 vs 主题微染
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_bg_mask_style_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IncrementalScopeChip(
                            label = stringResource(R.string.settings_bg_mask_white),
                            selected = maskStyle == CustomBgMaskStyle.PALE_WHITE,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                ThemeState.updateCustomBackground(
                                    path = ThemeState.customBgPath,
                                    blurDp = ThemeState.customBgBlurDp,
                                    maskAlpha = ThemeState.customBgMaskAlpha,
                                    maskStyle = CustomBgMaskStyle.PALE_WHITE
                                )
                                onPersistMaskStyle(CustomBgMaskStyle.PALE_WHITE)
                            }
                        )
                        IncrementalScopeChip(
                            label = stringResource(R.string.settings_bg_mask_theme),
                            selected = maskStyle == CustomBgMaskStyle.THEME_TINT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                ThemeState.updateCustomBackground(
                                    path = ThemeState.customBgPath,
                                    blurDp = ThemeState.customBgBlurDp,
                                    maskAlpha = ThemeState.customBgMaskAlpha,
                                    maskStyle = CustomBgMaskStyle.THEME_TINT
                                )
                                onPersistMaskStyle(CustomBgMaskStyle.THEME_TINT)
                            }
                        )
                    }

                    // 3. 蒙版浓度
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_bg_mask_alpha_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(maskAlpha * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LiquidGlassSlider(
                        value = maskAlpha,
                        valueRange = 0.12f..0.85f,
                        onValueChange = { nextAlpha ->
                            ThemeState.updateCustomBackground(
                                path = ThemeState.customBgPath,
                                blurDp = ThemeState.customBgBlurDp,
                                maskAlpha = nextAlpha,
                                maskStyle = ThemeState.customBgMaskStyle
                            )
                        },
                        onValueChangeFinished = {
                            onPersistMaskAlpha(ThemeState.customBgMaskAlpha)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun IncrementalScopeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (glassEnabled) 0.70f else 0.78f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (glassEnabled) 0.46f else 1f)
        },
        border = if (glassEnabled && selected) {
            LiquidGlass.rimBorder(
                primary = MaterialTheme.colorScheme.primary,
                outlineVariant = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                isDark = isDark,
                enabled = true,
                width = 1.dp
            )
        } else {
            BorderStroke(
                width = if (selected) 1.dp else 0.6.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
