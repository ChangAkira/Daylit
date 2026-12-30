package com.changakira.daylit.ui.gallery

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import android.util.Log
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.DuplicateGroup
import com.changakira.daylit.util.DuplicateMode
import com.changakira.daylit.util.DuplicatePhotoFinder
import com.changakira.daylit.util.DuplicateScanPhase
import com.changakira.daylit.util.DuplicateScanProgress
import com.changakira.daylit.util.NotificationHelper
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoLocator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DuplicatePhotosActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                DuplicatePhotosScreen(onBack = { finish() })
            }
        }
    }

    companion object {
        fun createIntent(context: Context): Intent =
            Intent(context, DuplicatePhotosActivity::class.java)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun DuplicatePhotosScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val mediaNoteRepository = remember { MediaNoteRepository(context) }
    val mediaOcrRepository = remember { MediaOcrRepository(context) }
    val photoReminderRepository = remember { PhotoReminderRepository(context) }

    val lockedUris by preferencesRepository.lockedPhotoUris.collectAsState(initial = emptySet())
    val lockedAlbums by preferencesRepository.lockedAlbums.collectAsState(initial = emptySet())
    val likedList by preferencesRepository.likedPhotoUris.collectAsState(initial = emptyList())
    val likedUris = remember(likedList) { likedList.toSet() }
    val pinnedAlbumKeyList by preferencesRepository.pinnedAlbumKeys.collectAsState(initial = emptyList())
    val pinnedAlbumKeys = remember(pinnedAlbumKeyList) { pinnedAlbumKeyList.toSet() }
    val notesMap by mediaNoteRepository.notesMapFlow.collectAsState(initial = emptyMap())
    val taggedUris = remember(notesMap) { notesMap.keys }
    val activeRemindersByUri by photoReminderRepository.activeRemindersByUriFlow.collectAsState(initial = emptyMap())
    val remindedUris = remember(activeRemindersByUri) { activeRemindersByUri.keys }
    var pinnedBucketIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    var mode by remember { mutableStateOf(DuplicateMode.EXACT) }
    var scanNonce by remember { mutableIntStateOf(0) }
    var activeScanToken by remember { mutableIntStateOf(0) }
    var isScanning by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(DuplicateScanProgress(0, 0)) }
    var groups by remember { mutableStateOf<List<DuplicateGroup>>(emptyList()) }
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var userTouchedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isDeleting by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var pendingSystemDeleteUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var queuedSystemDeleteUris by remember { mutableStateOf<List<String>>(emptyList()) }

    val photoByUri = remember(groups) {
        groups.flatMap { it.photos }.associateBy { it.uri }
    }

    suspend fun finalizeDeletedUris(uris: List<String>) {
        if (uris.isEmpty()) return
        val deletedSet = uris.toSet()
        runCatching { preferencesRepository.removeLikedUris(deletedSet) }
        runCatching { preferencesRepository.removeLockedUris(deletedSet) }
        runCatching { mediaNoteRepository.removeNotesForUris(deletedSet) }
        runCatching { mediaOcrRepository.removeForUris(deletedSet) }
        runCatching { photoReminderRepository.cancelAndDeleteByUris(deletedSet) }
        val freedBytes = deletedSet.sumOf { photoByUri[it]?.size?.coerceAtLeast(0L) ?: 0L }
        if (freedBytes > 0L) {
            runCatching { preferencesRepository.addFreedBytes(freedBytes) }
        }
        val afterTotal = runCatching { preferencesRepository.addHandledPhotos(uris.size) }.getOrDefault(0)
        PreferencesRepository.deletedMilestone(afterTotal - uris.size, afterTotal)?.let { milestone ->
            NotificationHelper.showDeletedMilestone(context, milestone)
        }
        SessionPreloader.markMediaDirty()

        // 从当前分组列表中实时剔除已删照片，只保留仍有 2 张以上的组
        groups = groups.mapNotNull { group ->
            val remaining = group.photos.filterNot { it.uri in deletedSet }
            if (remaining.size < 2) {
                null
            } else {
                val keep = if (group.suggestedKeepUri in deletedSet) {
                    DuplicatePhotoFinder.pickBestPhotoToKeep(
                        photos = remaining,
                        lockedUris = lockedUris,
                        lockedAlbums = lockedAlbums,
                        likedUris = likedUris,
                        taggedUris = taggedUris,
                        remindedUris = remindedUris,
                        pinnedBucketIds = pinnedBucketIds,
                        pinnedAlbumKeys = pinnedAlbumKeys
                    )
                } else {
                    group.suggestedKeepUri
                }
                val reclaimable = remaining.filter { it.uri != keep }.sumOf { it.size.coerceAtLeast(0L) }
                group.copy(
                    photos = remaining,
                    suggestedKeepUri = keep,
                    reclaimableBytes = reclaimable
                )
            }
        }
        val remainingUris = groups.flatMap { g -> g.photos.map { it.uri } }.toSet()
        selectedUris = (selectedUris - deletedSet).intersect(remainingUris)
        Toast.makeText(
            context,
            context.getString(R.string.dup_deleted_toast, uris.size),
            Toast.LENGTH_SHORT
        ).show()
    }

    val maxDeleteRequestBatch = 80
    var launchSystemDeleteBatch: (List<String>) -> Unit = {}

    val deleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val candidates = pendingSystemDeleteUris
        pendingSystemDeleteUris = emptyList()
        val remainingQueue = queuedSystemDeleteUris
        queuedSystemDeleteUris = emptyList()

        if (result.resultCode == Activity.RESULT_OK && candidates.isNotEmpty()) {
            scope.launch {
                try {
                    var goneUris = photoRepository.filterGoneUris(candidates)
                    // 兼容部分 ROM（如 MagicOS）在用户授权后仍需应用侧补调 delete() 才会真正移除记录
                    if (goneUris.size < candidates.size) {
                        for (u in candidates) {
                            if (u !in goneUris) {
                                photoRepository.deletePhoto(u)
                            }
                        }
                        delay(80L)
                        goneUris = photoRepository.filterGoneUris(candidates)
                    }
                    if (goneUris.isNotEmpty()) {
                        finalizeDeletedUris(goneUris.toList())
                    } else {
                        Log.w("DuplicatePhotos", "系统删除确认后仍未检测到文件消失，候选数=${candidates.size}")
                        Toast.makeText(context, R.string.dup_delete_failed, Toast.LENGTH_SHORT).show()
                    }
                    if (remainingQueue.isNotEmpty()) {
                        launchSystemDeleteBatch(remainingQueue)
                    } else {
                        isDeleting = false
                    }
                } catch (e: Exception) {
                    Log.e("DuplicatePhotos", "系统删除回调收尾失败", e)
                    isDeleting = false
                    Toast.makeText(context, R.string.dup_delete_failed, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            isDeleting = false
        }
    }

    launchSystemDeleteBatch = { allCandidates ->
        if (allCandidates.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            isDeleting = false
        } else {
            val batch = allCandidates.take(maxDeleteRequestBatch)
            val rest = if (allCandidates.size > maxDeleteRequestBatch) {
                allCandidates.drop(maxDeleteRequestBatch)
            } else {
                emptyList()
            }
            runCatching {
                val parsedUris = batch.map { Uri.parse(it) }
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, parsedUris)
                pendingSystemDeleteUris = batch
                queuedSystemDeleteUris = rest
                deleteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
            }.onFailure { err ->
                Log.e("DuplicatePhotos", "createDeleteRequest 失败 (batch=${batch.size})", err)
                pendingSystemDeleteUris = emptyList()
                queuedSystemDeleteUris = emptyList()
                // 若因单条失效 URI 或 ROM 限制导致系统批量删除窗创建失败，回退逐张尝试删除
                scope.launch {
                    try {
                        val fallbackSucceeded = mutableSetOf<String>()
                        for (uri in batch) {
                            if (photoRepository.deletePhoto(uri)) {
                                fallbackSucceeded.add(uri)
                            }
                        }
                        fallbackSucceeded.addAll(photoRepository.filterGoneUris(batch))
                        if (fallbackSucceeded.size < batch.size) {
                            delay(150L)
                            fallbackSucceeded.addAll(photoRepository.filterGoneUris(batch))
                        }
                        if (fallbackSucceeded.isNotEmpty()) {
                            finalizeDeletedUris(fallbackSucceeded.toList())
                        } else {
                            Toast.makeText(context, R.string.dup_delete_failed, Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        isDeleting = false
                    }
                }
            }
        }
    }

    fun executeBatchDelete(targetUris: List<String>) {
        if (targetUris.isEmpty() || isDeleting) return
        val unlocked = targetUris.filter { uri ->
            val info = photoByUri[uri]
            info != null && !PreferencesRepository.isItemLocked(info.uri, info.albumName, lockedUris, lockedAlbums)
        }
        if (unlocked.isEmpty()) {
            Toast.makeText(context, R.string.locked_delete_blocked, Toast.LENGTH_SHORT).show()
            return
        }

        isDeleting = true
        scope.launch {
            try {
                // 先剔除已在外部被删除/移走的过期 URI，防止污染系统批量删除请求
                val alreadyGone = photoRepository.filterGoneUris(unlocked)
                if (alreadyGone.isNotEmpty()) {
                    finalizeDeletedUris(alreadyGone.toList())
                }
                val liveUris = unlocked.filterNot { it in alreadyGone }
                if (liveUris.isEmpty()) {
                    isDeleting = false
                    return@launch
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionHelper.canDeleteWithoutConfirm(context)) {
                    launchSystemDeleteBatch(liveUris)
                    return@launch
                }

                val succeeded = mutableSetOf<String>()
                for (uri in liveUris) {
                    if (photoRepository.deletePhoto(uri)) {
                        succeeded.add(uri)
                    }
                }
                // 与 MediaStore 二次核对：兼容部分 ROM（如 MagicOS）返回 0/异常但实际上已异步删除文件的情况
                succeeded.addAll(photoRepository.filterGoneUris(liveUris))
                if (succeeded.size < liveUris.size) {
                    delay(150L)
                    succeeded.addAll(photoRepository.filterGoneUris(liveUris))
                }
                if (succeeded.isNotEmpty()) {
                    finalizeDeletedUris(succeeded.toList())
                }
                val stillRemaining = liveUris.filterNot { it in succeeded }
                if (stillRemaining.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // 即使已授所有文件访问权限，部分 ROM（如 MagicOS）仍可能拦截直接删除，自动回退系统删除确认窗
                    Log.w(
                        "DuplicatePhotos",
                        "直接删除仍有 ${stillRemaining.size}/${liveUris.size} 张未成功，回退系统 createDeleteRequest"
                    )
                    launchSystemDeleteBatch(stillRemaining)
                    return@launch
                }
                if (succeeded.isEmpty()) {
                    Toast.makeText(context, R.string.dup_delete_failed, Toast.LENGTH_SHORT).show()
                }
                isDeleting = false
            } catch (e: Exception) {
                Log.e("DuplicatePhotos", "批量删除异常", e)
                isDeleting = false
                Toast.makeText(context, R.string.dup_delete_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(mode, scanNonce) {
        val myToken = activeScanToken + 1
        activeScanToken = myToken
        isScanning = true
        groups = emptyList()
        progress = DuplicateScanProgress(0, 0)
        selectedUris = emptySet()
        userTouchedUris = emptySet()

        // 在 IO/协程中一次性读取最新持久化快照，避免首帧 collectAsState 初始空集合导致推荐优先级漏判
        val lockedUrisSnap = preferencesRepository.lockedPhotoUris.first()
        val lockedAlbumsSnap = preferencesRepository.lockedAlbums.first()
        val likedUrisSnap = preferencesRepository.likedPhotoUris.first().toSet()
        val pinnedKeysSnap = preferencesRepository.pinnedAlbumKeys.first().toSet()
        val taggedUrisSnap = mediaNoteRepository.notesMapFlow.first().keys
        val remindedUrisSnap = photoReminderRepository.activeRemindersByUriFlow.first().keys
        val resolvedPinnedBuckets = if (pinnedKeysSnap.isEmpty()) {
            emptySet()
        } else {
            runCatching { photoRepository.getGalleryAlbums() }
                .getOrDefault(emptyList())
                .filter {
                    PhotoRepository.galleryAlbumStableKey(it.bucketId, it.relativePath, it.name) in pinnedKeysSnap
                }
                .map { it.bucketId }
                .filter { it > 0L }
                .toSet()
        }
        pinnedBucketIds = resolvedPinnedBuckets

        val allPhotos = photoRepository.getAllPhotos()
        if (activeScanToken != myToken) return@LaunchedEffect
        val totalImageCount = allPhotos.count { !it.isVideo }
        progress = DuplicateScanProgress(
            scanned = 0,
            total = totalImageCount,
            phase = if (mode == DuplicateMode.SIMILAR) DuplicateScanPhase.SIMILARITY else DuplicateScanPhase.HASHING
        )
        val found = DuplicatePhotoFinder.scanDuplicates(
            context = context,
            photos = allPhotos,
            mode = mode,
            lockedUris = lockedUrisSnap,
            lockedAlbums = lockedAlbumsSnap,
            likedUris = likedUrisSnap,
            taggedUris = taggedUrisSnap,
            remindedUris = remindedUrisSnap,
            pinnedBucketIds = resolvedPinnedBuckets,
            pinnedAlbumKeys = pinnedKeysSnap,
            onProgress = { nextProgress ->
                scope.launch {
                    if (activeScanToken == myToken) {
                        progress = nextProgress
                    }
                }
            },
            onBatchUpdated = { partialGroups ->
                scope.launch {
                    if (activeScanToken != myToken) return@launch
                    groups = partialGroups
                    selectedUris = DuplicatePhotoFinder.reconcileStreamingSelection(
                        groups = partialGroups,
                        currentSelection = selectedUris,
                        userTouchedUris = userTouchedUris,
                        lockedUris = lockedUrisSnap,
                        lockedAlbums = lockedAlbumsSnap
                    )
                }
            }
        )
        if (activeScanToken != myToken) return@LaunchedEffect
        groups = found
        selectedUris = if (found.isEmpty()) {
            emptySet()
        } else {
            DuplicatePhotoFinder.reconcileStreamingSelection(
                groups = found,
                currentSelection = selectedUris,
                userTouchedUris = userTouchedUris,
                lockedUris = lockedUrisSnap,
                lockedAlbums = lockedAlbumsSnap
            )
        }
        isScanning = false
    }

    val totalReclaimableBytes = remember(groups) {
        groups.sumOf { it.reclaimableBytes }
    }
    val selectedBytes = remember(selectedUris, photoByUri) {
        selectedUris.sumOf { photoByUri[it]?.size?.coerceAtLeast(0L) ?: 0L }
    }

    LiquidGlassAmbientBackdropBox { _ ->
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LiquidGlassTopBar(
                    title = { Text(stringResource(R.string.dup_title)) },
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
                            onClick = { if (!isDeleting) scanNonce++ },
                            enabled = !isDeleting
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.dup_rescan)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (groups.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        tonalElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.dup_selected_count, selectedUris.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(
                                        R.string.dup_reclaimable_size,
                                        DuplicatePhotoFinder.formatBytes(selectedBytes)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LiquidGlassButton(
                                onClick = {
                                    if (selectedUris.isNotEmpty() && !isDeleting) {
                                        showConfirmDialog = true
                                    }
                                },
                                enabled = selectedUris.isNotEmpty() && !isDeleting && !isScanning,
                                variant = LiquidGlassButtonVariant.DANGER,
                                cornerRadius = 12.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                if (isDeleting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.dup_delete_selected),
                                    maxLines = 1,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                // 模式切换条：完全重复 / 相似图片
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModeTogglePill(
                        label = stringResource(R.string.dup_mode_exact),
                        selected = mode == DuplicateMode.EXACT,
                        onClick = { if (!isDeleting) mode = DuplicateMode.EXACT },
                        modifier = Modifier.weight(1f)
                    )
                    ModeTogglePill(
                        label = stringResource(R.string.dup_mode_similar),
                        selected = mode == DuplicateMode.SIMILAR,
                        onClick = { if (!isDeleting) mode = DuplicateMode.SIMILAR },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isScanning) {
                    PaletteCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(
                                    if (mode == DuplicateMode.EXACT) R.string.dup_scanning_exact else R.string.dup_scanning_similar
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (groups.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.dup_scan_found_so_far, groups.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val progressDenom = when {
                            mode == DuplicateMode.EXACT && progress.phase == DuplicateScanPhase.HASHING && progress.candidateCount > 0 ->
                                progress.candidateCount
                            else -> progress.total
                        }
                        if (progressDenom > 0) {
                            LinearProgressIndicator(
                                progress = { (progress.scanned.toFloat() / progressDenom.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val progressText = when {
                                mode == DuplicateMode.EXACT && progress.phase == DuplicateScanPhase.HASHING && progress.candidateCount > 0 ->
                                    stringResource(
                                        R.string.dup_scan_progress_exact_candidates,
                                        progress.total,
                                        progress.candidateCount,
                                        progress.scanned
                                    )
                                mode == DuplicateMode.EXACT ->
                                    stringResource(
                                        R.string.dup_scan_progress_exact_index,
                                        progress.total
                                    )
                                else ->
                                    stringResource(R.string.dup_scan_progress, progress.scanned, progress.total)
                            }
                            Text(
                                text = progressText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                if (!isScanning && groups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        PaletteCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(24.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (mode == DuplicateMode.EXACT) R.string.dup_empty_exact else R.string.dup_empty_similar
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.dup_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // 汇总条 + 智能勾选 / 取消全选
                    PaletteCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.dup_summary_title,
                                        groups.size,
                                        DuplicatePhotoFinder.formatBytes(totalReclaimableBytes)
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.dup_long_press_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        userTouchedUris = emptySet()
                                        selectedUris = DuplicatePhotoFinder.computeDefaultDeleteSelection(
                                            groups, lockedUris, lockedAlbums
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(stringResource(R.string.dup_smart_select), fontSize = 12.sp)
                                }
                                TextButton(
                                    onClick = {
                                        userTouchedUris = groups.flatMap { g -> g.photos.map { it.uri } }.toSet()
                                        selectedUris = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(stringResource(R.string.dup_clear_select), fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(groups, key = { it.id }) { group ->
                            DuplicateGroupCard(
                                group = group,
                                selectedUris = selectedUris,
                                lockedUris = lockedUris,
                                lockedAlbums = lockedAlbums,
                                onToggleSelect = { photo ->
                                    if (PreferencesRepository.isItemLocked(photo.uri, photo.albumName, lockedUris, lockedAlbums)) {
                                        Toast.makeText(context, R.string.locked_delete_blocked, Toast.LENGTH_SHORT).show()
                                    } else {
                                        userTouchedUris = userTouchedUris + photo.uri
                                        selectedUris = if (photo.uri in selectedUris) {
                                            selectedUris - photo.uri
                                        } else {
                                            selectedUris + photo.uri
                                        }
                                    }
                                },
                                onLocatePhoto = { photo ->
                                    PhotoLocator.openPhotoInGallery(context, photo, returnToCaller = true)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text(stringResource(R.string.dup_confirm_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dup_confirm_delete_body,
                        selectedUris.size,
                        DuplicatePhotoFinder.formatBytes(selectedBytes)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        executeBatchDelete(selectedUris.toList())
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    selectedUris: Set<String>,
    lockedUris: Set<String>,
    lockedAlbums: Set<String>,
    onToggleSelect: (PhotoInfo) -> Unit,
    onLocatePhoto: (PhotoInfo) -> Unit
) {
    val context = LocalContext.current
    PaletteCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(
                    R.string.dup_group_header,
                    group.photos.size,
                    DuplicatePhotoFinder.formatBytes(group.reclaimableBytes)
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(
                    if (group.mode == DuplicateMode.EXACT) R.string.dup_badge_exact else R.string.dup_badge_similar
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(group.photos, key = { it.uri }) { photo ->
                val isSelected = photo.uri in selectedUris
                val isSuggestedKeep = photo.uri == group.suggestedKeepUri
                val isLocked = PreferencesRepository.isItemLocked(photo.uri, photo.albumName, lockedUris, lockedAlbums)
                val borderColor = when {
                    isSelected -> MaterialTheme.colorScheme.error
                    isSuggestedKeep -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                }

                Column(
                    modifier = Modifier
                        .width(126.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (isSelected || isSuggestedKeep) 2.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .combinedClickable(
                            onClick = { onToggleSelect(photo) },
                            onLongClick = { onLocatePhoto(photo) }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(Uri.parse(photo.uri))
                                .crossfade(true)
                                .build(),
                            contentDescription = photo.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isSuggestedKeep) {
                            Surface(
                                shape = RoundedCornerShape(bottomEnd = 10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                                modifier = Modifier.align(Alignment.TopStart)
                            ) {
                                Text(
                                    text = stringResource(R.string.dup_suggested_keep),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isLocked -> Color.Black.copy(alpha = 0.65f)
                                        isSelected -> MaterialTheme.colorScheme.error
                                        else -> Color.Black.copy(alpha = 0.35f)
                                    }
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLocked) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            } else if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            text = photo.albumName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val dimText = if (photo.width > 0 && photo.height > 0) {
                            "${photo.width}×${photo.height} · ${DuplicatePhotoFinder.formatBytes(photo.size)}"
                        } else {
                            DuplicatePhotoFinder.formatBytes(photo.size)
                        }
                        Text(
                            text = dimText,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
