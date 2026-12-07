package com.changakira.daylit.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.ui.about.AboutActivity
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.components.SectionDivider
import com.changakira.daylit.ui.components.SectionTitle
import com.changakira.daylit.ui.components.SettingRow
import com.changakira.daylit.ui.components.pressScale
import com.changakira.daylit.ui.onboarding.OnboardingActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.Palette
import com.changakira.daylit.ui.theme.PaletteCatalog
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.launch
import java.util.Locale

private enum class DndPickerTarget { START, END }

/**
 * 设置页五块：
 * ① 启用服务 ② 旋钮 ③ 无感删除 ④ 免打扰时段 ⑤ 主题颜色 + 次级入口。
 */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PHOTOSMANAGERTheme {
                SettingsScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()

    val photosPerSession by preferencesRepository.photosPerSession
        .collectAsState(initial = PreferencesRepository.DEFAULT_PHOTOS_PER_SESSION)
    val nearbyCount by preferencesRepository.nearbyPhotosCount
        .collectAsState(initial = PreferencesRepository.DEFAULT_NEARBY_PHOTOS_COUNT)
    val isServiceEnabled by preferencesRepository.isServiceEnabled
        .collectAsState(initial = false)
    val dndEnabled by preferencesRepository.dndEnabled
        .collectAsState(initial = false)
    val dndStart by preferencesRepository.dndStartMinute
        .collectAsState(initial = PreferencesRepository.DEFAULT_DND_START)
    val dndEnd by preferencesRepository.dndEndMinute
        .collectAsState(initial = PreferencesRepository.DEFAULT_DND_END)
    val enabledAlbums by preferencesRepository.enabledAlbums
        .collectAsState(initial = emptySet())

    var activeDndPicker by remember { mutableStateOf<DndPickerTarget?>(null) }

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
            // ① 启用服务
            item {
                PaletteCard {
                    SettingRow(
                        label = stringResource(R.string.main_service_switch),
                        trailing = {
                            Switch(
                                checked = isServiceEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        preferencesRepository.setServiceEnabled(enabled)
                                        if (enabled) startServices(context) else stopServices(context)
                                    }
                                }
                            )
                        }
                    )
                }
            }

            // ② 两个旋钮并排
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

            // ③ 无感删除（Android 11+）
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                item {
                    var showCostDialog by remember { mutableStateOf(false) }
                    PaletteCard {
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
                            confirmButton = {
                                TextButton(onClick = { showCostDialog = false }) {
                                    Text(stringResource(R.string.settings_all_files_warn_ok))
                                }
                            }
                        )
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

            // ⑤ 主题颜色 + 次级入口
            item {
                PaletteCard(contentPadding = PaddingValues(vertical = 12.dp)) {
                    SectionTitle(stringResource(R.string.settings_theme))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PaletteCatalog.ordered.forEach { palette ->
                            ThemeSwatch(
                                palette = palette,
                                isSelected = palette.id == ThemeState.palette.id,
                                onClick = {
                                    scope.launch { preferencesRepository.setThemePalette(palette.id) }
                                }
                            )
                        }
                    }
                    SectionDivider(verticalMargin = 8.dp)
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
                        label = stringResource(R.string.settings_album),
                        value = if (enabledAlbums.isEmpty()) stringResource(R.string.settings_album_none)
                        else stringResource(R.string.settings_album_count, enabledAlbums.size),
                        onClick = {
                            context.startActivity(Intent(context, AlbumPickerActivity::class.java))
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

    // 随当前应用配色动态着色的 Material 3 时间选择框（替换系统默认绿色 TimePickerDialog）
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

private fun startServices(context: Context) {
    val intent = Intent(context, BackgroundService::class.java)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

private fun stopServices(context: Context) {
    listOf(
        BackgroundService::class.java,
        FloatingWindowService::class.java
    ).forEach { context.stopService(Intent(context, it)) }
}

@Composable
private fun ThemeSwatch(
    palette: Palette,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val name = stringResource(palette.nameRes)
    val interactionSource = remember { MutableInteractionSource() }
    val ringColor by animateColorAsState(
        targetValue = if (isSelected) palette.swatch else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
        animationSpec = tween(220),
        label = "swatchRingColor"
    )
    val ringWidth by animateDpAsState(
        targetValue = if (isSelected) 2.5.dp else 1.25.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "swatchRingWidth"
    )
    val innerScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swatchInnerScale"
    )

    Box(
        modifier = Modifier
            .size(42.dp)
            .pressScale(interactionSource, pressedScale = 0.90f)
            .clip(CircleShape)
            .border(ringWidth, ringColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics {
                role = Role.RadioButton
                selected = isSelected
                contentDescription = name
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .graphicsLayer {
                    scaleX = innerScale
                    scaleY = innerScale
                }
                .clip(CircleShape)
                .background(palette.swatch),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = isSelected,
                enter = scaleIn(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120))
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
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
