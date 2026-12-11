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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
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
    val incrementalEnabled by preferencesRepository.incrementalEnabled
        .collectAsState(initial = PreferencesRepository.DEFAULT_INCREMENTAL_ENABLED)
    val incrementalScope by preferencesRepository.incrementalScope
        .collectAsState(initial = PreferencesRepository.DEFAULT_INCREMENTAL_SCOPE)
    val incrementalAlbums by preferencesRepository.incrementalAlbums
        .collectAsState(initial = emptySet())
    val liquidGlassEnabled by preferencesRepository.liquidGlassEnabled
        .collectAsState(initial = ThemeState.liquidGlassEnabled)
    val deleteEffect by preferencesRepository.deleteEffect
        .collectAsState(initial = PreferencesRepository.DEFAULT_DELETE_EFFECT)

    var activeDndPicker by remember { mutableStateOf<DndPickerTarget?>(null) }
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
            // ① 两个旋钮并排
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

            // ② 权限组：权限授予（上方）+ 无感删除（下方），样式完全对齐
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

            // ③ 外观与动效组：液态玻璃开关 + 主题颜色（折叠展开）+ 删除时（折叠展开）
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

            // ④ 免打扰时段
            item {
                PaletteCard {
                    SettingRow(
                        label = stringResource(R.string.dnd_title),
                        trailing = {
                            Switch(
                                checked = dndEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch { preferencesRepository.setDndEnabled(enabled) }
                                }
                            )
                        }
                    )
                    Text(
                        text = stringResource(R.string.dnd_system_follow_note),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
            }

            // ⑤ 增量模式：新保存的照片自动加入整理队列（不受每次张数限制，默认关闭）
            item {
                PaletteCard {
                    SettingRow(
                        label = stringResource(R.string.settings_incremental_title),
                        trailing = {
                            Switch(
                                checked = incrementalEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        preferencesRepository.setIncrementalEnabled(enabled)
                                    }
                                }
                            )
                        }
                    )
                    Text(
                        text = stringResource(R.string.settings_incremental_desc),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedVisibility(
                        visible = incrementalEnabled,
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
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DeleteEffectOptionRow(
                                    title = stringResource(R.string.settings_incremental_scope_all),
                                    description = stringResource(R.string.settings_incremental_scope_all_desc),
                                    selected = incrementalScope == IncrementalScope.ALL_ALBUMS,
                                    onClick = {
                                        scope.launch {
                                            preferencesRepository.setIncrementalScope(IncrementalScope.ALL_ALBUMS)
                                        }
                                    }
                                )
                                DeleteEffectOptionRow(
                                    title = stringResource(R.string.settings_incremental_scope_selected),
                                    description = stringResource(R.string.settings_incremental_scope_selected_desc),
                                    selected = incrementalScope == IncrementalScope.SELECTED_ALBUMS,
                                    onClick = {
                                        scope.launch {
                                            preferencesRepository.setIncrementalScope(IncrementalScope.SELECTED_ALBUMS)
                                        }
                                    }
                                )
                            }
                            AnimatedVisibility(
                                visible = incrementalScope == IncrementalScope.SELECTED_ALBUMS,
                                enter = expandVertically(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                            ) {
                                Column {
                                    SectionDivider()
                                    SettingRow(
                                        label = stringResource(R.string.settings_incremental_albums),
                                        value = if (incrementalAlbums.isEmpty()) {
                                            stringResource(R.string.settings_album_none)
                                        } else {
                                            stringResource(R.string.settings_album_count, incrementalAlbums.size)
                                        },
                                        onClick = {
                                            context.startActivity(
                                                AlbumPickerActivity.createIncrementalIntent(context)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ⑥ 相册与其他次级入口
            item {
                PaletteCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    SettingRow(
                        label = stringResource(R.string.settings_album),
                        value = if (enabledAlbums.isEmpty()) stringResource(R.string.settings_album_none)
                        else stringResource(R.string.settings_album_count, enabledAlbums.size),
                        onClick = {
                            context.startActivity(Intent(context, AlbumPickerActivity::class.java))
                        }
                    )
                    SettingRow(
                        label = stringResource(R.string.main_open_guide),
                        onClick = {
                            context.startActivity(
                                Intent(context, OnboardingActivity::class.java)
                                    .putExtra(OnboardingActivity.EXTRA_FROM_SETTINGS, true)
                            )
                        }
                    )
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
