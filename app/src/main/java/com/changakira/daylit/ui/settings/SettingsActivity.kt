package com.changakira.daylit.ui.settings

import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.DeferOption
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import com.changakira.daylit.ui.about.AboutActivity
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.SectionDivider
import com.changakira.daylit.ui.components.SettingRow
import com.changakira.daylit.ui.onboarding.OnboardingActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.PaletteCatalog
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.PermissionHelper
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DndPickerTarget { START, END }

@StringRes
private fun deleteEffectNameRes(effect: DeleteEffect): Int = when (effect) {
    DeleteEffect.DUST -> R.string.delete_effect_dust
    DeleteEffect.FADE -> R.string.delete_effect_fade
    DeleteEffect.FOLD -> R.string.delete_effect_fold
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
private fun deferOptionLabelRes(option: DeferOption): Int = when (option) {
    DeferOption.ROUNDS_1 -> R.string.defer_opt_r1
    DeferOption.ROUNDS_3 -> R.string.defer_opt_r3
    DeferOption.ROUNDS_5 -> R.string.defer_opt_r5
    DeferOption.ROUNDS_7 -> R.string.defer_opt_r7
    DeferOption.ROUNDS_10 -> R.string.defer_opt_r10
    DeferOption.ROUNDS_15 -> R.string.defer_opt_r15
    DeferOption.DAYS_1 -> R.string.defer_opt_d1
    DeferOption.DAYS_3 -> R.string.defer_opt_d3
    DeferOption.DAYS_5 -> R.string.defer_opt_d5
    DeferOption.DAYS_7 -> R.string.defer_opt_d7
    DeferOption.DAYS_10 -> R.string.defer_opt_d10
    DeferOption.DAYS_15 -> R.string.defer_opt_d15
    DeferOption.YEAR_1 -> R.string.defer_opt_y1
    DeferOption.YEARS_5 -> R.string.defer_opt_y5
}

@StringRes
private fun deleteEffectDescRes(effect: DeleteEffect): Int = when (effect) {
    DeleteEffect.DUST -> R.string.delete_effect_dust_desc
    DeleteEffect.FADE -> R.string.delete_effect_fade_desc
    DeleteEffect.FOLD -> R.string.delete_effect_fold_desc
}

/**
 * 设置页五块：
 * ① 两个旋钮 ② 权限组（权限授予 + 无感删除）③ 外观与动效组（液态玻璃开关 + 主题颜色折叠 + 删除时折叠）
 * ④ 免打扰时段 ⑤ 相册与次级入口。
 */
class SettingsActivity : ComponentActivity() {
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
    val deferOption by preferencesRepository.deferOption
        .collectAsState(initial = PreferencesRepository.DEFAULT_DEFER_OPTION)
    val liquidGlassEnabled by preferencesRepository.liquidGlassEnabled
        .collectAsState(initial = ThemeState.liquidGlassEnabled)
    val deleteEffect by preferencesRepository.deleteEffect
        .collectAsState(initial = PreferencesRepository.DEFAULT_DELETE_EFFECT)

    var activeDndPicker by remember { mutableStateOf<DndPickerTarget?>(null) }
    var showDeferPicker by remember { mutableStateOf(false) }
    var modeExpanded by remember { mutableStateOf(false) }
    var themeExpanded by remember { mutableStateOf(false) }
    var deleteEffectExpanded by remember { mutableStateOf(false) }

    var allFilesGranted by remember {
        mutableStateOf(PermissionHelper.canDeleteWithoutConfirm(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allFilesGranted = PermissionHelper.canDeleteWithoutConfirm(context)
                scope.launch {
                    val cleaned = photoRepository.syncStoredAlbums(preferencesRepository)
                    SessionStore.syncWithMediaStore(context, cleaned)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        var syncJob: Job? = null
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                syncJob?.cancel()
                syncJob = scope.launch {
                    delay(350L)
                    val cleaned = photoRepository.syncStoredAlbums(preferencesRepository)
                    SessionStore.syncWithMediaStore(context, cleaned)
                }
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
        }

        onDispose {
            syncJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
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
            // ① 模式：可折叠单选列表放在最开始（两个旋钮上方）
            item {
                val modeArrowRotation by animateFloatAsState(
                    targetValue = if (modeExpanded) 180f else 0f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "modeChevron"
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
                        Column {
                            SortingMode.ordered.forEach { mode ->
                                SectionDivider()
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
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = {
                                            scope.launch {
                                                preferencesRepository.setSortingMode(mode)
                                                SessionPreloader.invalidatePreparedRound()
                                            }
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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
                                                .padding(start = 54.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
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
                }
            }

            // ② 相册设置与增量相册设置（紧跟模式下方，带感叹号说明）
            item {
                var showAlbumInfoDialog by remember { mutableStateOf(false) }
                var showIncrementalInfoDialog by remember { mutableStateOf(false) }
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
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
                    SettingRow(
                        label = stringResource(R.string.settings_incremental_albums),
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
                        value = when {
                            usingAllIncrementalAlbums -> stringResource(R.string.settings_incremental_albums_all_mode)
                            incrementalAlbums.isEmpty() -> stringResource(R.string.settings_album_none)
                            else -> stringResource(R.string.settings_album_count, incrementalAlbums.size)
                        },
                        onClick = {
                            context.startActivity(AlbumPickerActivity.createIncrementalIntent(context))
                        }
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
            }

            // ③ 两个旋钮并排
            item {
                PaletteCard(contentPadding = PaddingValues(horizontal = 2.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                }
            }

            // ④ 延迟处理（紧跟两个旋钮下方，单行排布）
            item {
                PaletteCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_defer_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_defer_prefix),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val selectorShape = RoundedCornerShape(10.dp)
                            Surface(
                                modifier = Modifier
                                    .clip(selectorShape)
                                    .clickable { showDeferPicker = true },
                                shape = selectorShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                border = BorderStroke(
                                    0.8.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(deferOptionLabelRes(deferOption)),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.settings_defer_suffix_short),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ⑤ 免打扰时段（紧跟延迟处理下方，说明文字收进感叹号中）
            item {
                var showDndInfoDialog by remember { mutableStateOf(false) }
                PaletteCard {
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
                            Switch(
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
                        Column {
                            SectionDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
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
                val isDark = isSystemInDarkTheme()
                val previewDots = if (isDark) activePalette.cardDarkColors else activePalette.cardLightColors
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
                            Switch(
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

                    // 主题颜色（可折叠内联色卡网格）
                    ExpandableSettingRow(
                        label = stringResource(R.string.settings_theme),
                        value = stringResource(activePalette.nameRes),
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
                            PaletteCatalog.ordered.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { palette ->
                                        MonetSwatchCard(
                                            palette = palette,
                                            isDark = isDark,
                                            isSelected = palette.id == activePalette.id,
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
                }
            }

            // ⑦ 权限组：权限授予（上方）+ 无感删除（下方），样式完全对齐
            item {
                var showCostDialog by remember { mutableStateOf(false) }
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
            }

            // ⑧ 其他次级入口
            item {
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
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
                    SettingRow(
                        label = stringResource(R.string.settings_about),
                        onClick = {
                            context.startActivity(Intent(context, AboutActivity::class.java))
                        }
                    )
                }
            }
        }
    }

    if (showDeferPicker) {
        DeferOptionPickerDialog(
            selected = deferOption,
            onDismiss = { showDeferPicker = false },
            onSelect = { chosen ->
                showDeferPicker = false
                scope.launch {
                    preferencesRepository.setDeferOption(chosen)
                }
            }
        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemedTimePickerDialog(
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
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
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
                )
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
private fun IncrementalScopeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (selected) 1.dp else 0.6.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        )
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

@Composable
private fun DeferOptionPickerDialog(
    selected: DeferOption,
    onDismiss: () -> Unit,
    onSelect: (DeferOption) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.background,
            tonalElevation = 2.dp,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.defer_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )

                // 分组 1：按整理轮数
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.defer_group_rounds),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    DeferOption.roundOptions.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { opt ->
                                DeferOptionChip(
                                    label = stringResource(deferOptionLabelRes(opt)),
                                    selected = opt == selected,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelect(opt) }
                                )
                            }
                        }
                    }
                }

                // 分组 2：按天数
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.defer_group_days),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    DeferOption.dayOptions.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { opt ->
                                DeferOptionChip(
                                    label = stringResource(deferOptionLabelRes(opt)),
                                    selected = opt == selected,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelect(opt) }
                                )
                            }
                        }
                    }
                }

                // 分组 3：其他（不保证可靠性），两个并排排列
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.defer_group_joke),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DeferOption.jokeOptions.forEach { opt ->
                            DeferOptionChip(
                                label = stringResource(deferOptionLabelRes(opt)),
                                selected = opt == selected,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelect(opt) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeferOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (selected) 1.2.dp else 0.6.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
