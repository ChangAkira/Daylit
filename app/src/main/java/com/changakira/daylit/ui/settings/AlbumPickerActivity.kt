package com.changakira.daylit.ui.settings

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import android.widget.Toast
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changakira.daylit.R
import com.changakira.daylit.ui.components.CompactAlbumSearchBar
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import com.changakira.daylit.ui.components.EmptyState
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassCheckbox
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 相册选择从设置主页收进来的一级页面。
 */
class AlbumPickerActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    companion object {
        private const val EXTRA_INCREMENTAL_MODE = "extra_incremental_mode"

        fun createIncrementalIntent(context: Context): Intent =
            Intent(context, AlbumPickerActivity::class.java).apply {
                putExtra(EXTRA_INCREMENTAL_MODE, true)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val isIncrementalMode = intent?.getBooleanExtra(EXTRA_INCREMENTAL_MODE, false) == true
        setContent {
            PHOTOSMANAGERTheme {
                AlbumPickerScreen(
                    isIncrementalMode = isIncrementalMode,
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerScreen(
    isIncrementalMode: Boolean = false,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()
    var allAlbums by remember { mutableStateOf<List<String>>(emptyList()) }
    var isForceRefreshing by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val filteredAlbums = remember(allAlbums, searchQuery) {
        PhotoRepository.filterAlbumNames(allAlbums, searchQuery)
    }
    val enabledAlbums by preferencesRepository.enabledAlbums.collectAsState(initial = emptySet())
    val incrementalAlbums by preferencesRepository.incrementalAlbums.collectAsState(initial = emptySet())
    val activeSelectedAlbums = if (isIncrementalMode) incrementalAlbums else enabledAlbums
    val flaggedAlbums by preferencesRepository.flaggedAlbums.collectAsState(initial = emptySet())
    val incrementalFlaggedAlbums by preferencesRepository.incrementalFlaggedAlbums.collectAsState(initial = emptySet())

    suspend fun refreshAlbumsAndSync(forceMediaSync: Boolean, forceRefresh: Boolean = false) {
        try {
            if (forceRefresh) {
                PhotoRepository.invalidateAlbumCache()
            }
            val latestAlbums = withContext(Dispatchers.IO) {
                photoRepository.getAllAlbumNames(forceRefresh = forceRefresh)
            }
            allAlbums = latestAlbums
            if (!isIncrementalMode && forceMediaSync) {
                withContext(Dispatchers.IO) {
                    val cleanedEnabled = photoRepository.syncStoredAlbums(
                        preferencesRepository,
                        forceRefresh = forceRefresh
                    )
                    SessionStore.syncWithMediaStore(context, cleanedEnabled)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("AlbumPickerActivity", "读取相册失败", e)
        }
    }

    LaunchedEffect(Unit) {
        refreshAlbumsAndSync(forceMediaSync = true, forceRefresh = true)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { refreshAlbumsAndSync(forceMediaSync = true, forceRefresh = true) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        var debounceJob: Job? = null
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                SessionPreloader.markMediaDirty()
                debounceJob?.cancel()
                debounceJob = scope.launch {
                    delay(300L)
                    refreshAlbumsAndSync(forceMediaSync = true, forceRefresh = true)
                }
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            context.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
        }

        onDispose {
            debounceJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
        }
    }

    fun toggle(album: String) {
        if (isIncrementalMode) {
            val next = if (incrementalAlbums.contains(album)) incrementalAlbums - album else incrementalAlbums + album
            scope.launch {
                preferencesRepository.setIncrementalAlbums(next)
            }
        } else {
            val next = if (enabledAlbums.contains(album)) enabledAlbums - album else enabledAlbums + album
            scope.launch {
                preferencesRepository.setEnabledAlbums(next)
                SessionStore.syncWithMediaStore(context, next)
            }
        }
    }

    fun toggleFlag(album: String) {
        if (isIncrementalMode) {
            val next = if (incrementalFlaggedAlbums.contains(album)) {
                incrementalFlaggedAlbums - album
            } else {
                incrementalFlaggedAlbums + album
            }
            scope.launch { preferencesRepository.setIncrementalFlaggedAlbums(next) }
        } else {
            val next = if (flaggedAlbums.contains(album)) flaggedAlbums - album else flaggedAlbums + album
            scope.launch { preferencesRepository.setFlaggedAlbums(next) }
        }
        detentTick(context)
    }

    LiquidGlassAmbientBackdropBox { _ ->
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LiquidGlassTopBar(
                title = {
                    Text(
                        stringResource(
                            if (isIncrementalMode) R.string.settings_incremental_albums_title
                            else R.string.album_title
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isForceRefreshing,
                        onClick = {
                            if (!isForceRefreshing) {
                                isForceRefreshing = true
                                scope.launch {
                                    Toast.makeText(
                                        context.applicationContext,
                                        R.string.gallery_force_refreshing_albums,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    try {
                                        val result = photoRepository.forceRefreshAllAlbumNames(
                                            preferencesRepository = preferencesRepository
                                        )
                                        val latestNames = withContext(Dispatchers.IO) {
                                            photoRepository.getAllAlbumNames(forceRefresh = true)
                                        }
                                        allAlbums = latestNames
                                        if (!isIncrementalMode) {
                                            withContext(Dispatchers.IO) {
                                                val cleanedEnabled = photoRepository.syncStoredAlbums(
                                                    preferencesRepository,
                                                    forceRefresh = true
                                                )
                                                SessionStore.syncWithMediaStore(context, cleanedEnabled)
                                            }
                                        }
                                        SessionPreloader.markMediaDirty()
                                        Toast.makeText(
                                            context.applicationContext,
                                            context.getString(
                                                R.string.gallery_force_refresh_done,
                                                result.totalCount
                                            ),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } finally {
                                        isForceRefreshing = false
                                    }
                                }
                            }
                        }
                    ) {
                        if (isForceRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.album_refresh_cd)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (allAlbums.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                EmptyState(stringResource(R.string.album_empty))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                CompactAlbumSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                if (filteredAlbums.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        EmptyState(stringResource(R.string.album_search_empty))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        item(key = "album_hold_hint") {
                            Text(
                                text = stringResource(
                                    if (isIncrementalMode) R.string.album_incremental_hold_hint
                                    else R.string.album_hold_hint
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                        items(items = filteredAlbums, key = { it }) { album ->
                            AlbumRow(
                                album = album,
                                checked = activeSelectedAlbums.contains(album),
                                flagged = flaggedAlbums.contains(album),
                                incrementalFlagged = incrementalFlaggedAlbums.contains(album),
                                onToggleCheck = { toggle(album) },
                                onToggleFlag = { toggleFlag(album) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * 一行相册：点一下勾选／取消，长按到底则在选框前插一面小旗当记号。
 * 小旗出现/消失采用轻弹缩放动效，长按进度条随当前主题色柔和铺满。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumRow(
    album: String,
    checked: Boolean,
    flagged: Boolean,
    incrementalFlagged: Boolean,
    onToggleCheck: () -> Unit,
    onToggleFlag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    var pressing by remember { mutableStateOf(false) }
    val holdMillis = remember { longPressTimeoutMillis() }
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val progress by animateFloatAsState(
        targetValue = if (pressing) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (pressing) holdMillis else 150,
            easing = LinearEasing
        ),
        label = "albumFlagHold"
    )

    LaunchedEffect(interaction) {
        interaction.interactions.collect { value ->
            pressing = value is PressInteraction.Press
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        if (progress > 0.001f) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRect(color = fillColor, size = Size(size.width * progress, size.height))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onLongClickLabel = stringResource(R.string.cd_album_flagged),
                    onClick = onToggleCheck,
                    onLongClick = onToggleFlag
                )
                .heightIn(min = 50.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = album,
                modifier = Modifier.weight(1f),
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            AnimatedVisibility(
                visible = flagged,
                enter = scaleIn(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120))
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_flag),
                    contentDescription = stringResource(R.string.cd_album_flagged),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(
                visible = incrementalFlagged,
                enter = scaleIn(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(150)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120))
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_incremental_flag),
                    contentDescription = stringResource(R.string.cd_album_incremental_flagged),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(18.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
            LiquidGlassCheckbox(
                checked = checked,
                onCheckedChange = { onToggleCheck() }
            )
        }
    }
}

private fun longPressTimeoutMillis(): Int {
    val millis = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        @Suppress("DEPRECATION")
        ViewConfiguration.getLongPressTimeout()
    } else {
        500
    }
    return millis.coerceAtLeast(250)
}
