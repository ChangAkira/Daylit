package com.changakira.daylit.ui.confirm

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.changakira.daylit.ui.components.pressScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.flow.first
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PendingMove
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.ReviewRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.LiquidGlassCheckbox
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.ThumbnailSize
import com.changakira.daylit.ui.components.liquidGlassSurface
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.NotificationHelper
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConfirmDeleteActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    companion object {
        const val EXTRA_PHOTOS_TO_DELETE = "photos_to_delete"
        const val EXTRA_PHOTOS_TO_MOVE_JSON = "photos_to_move_json"
        const val EXTRA_AUTO_EXECUTE = "extra_auto_execute"

        private const val TAG = "ConfirmDeleteActivity"
        private const val REQUEST_DELETE_BATCH = 1001
        private const val REQUEST_MOVE_WRITE_BATCH = 1002
        private const val REQUEST_MOVE_SINGLE_Q = 1003
    }

    private val requestedDeletes: ArrayList<String> by lazy {
        intent.getStringArrayListExtra(EXTRA_PHOTOS_TO_DELETE) ?: arrayListOf()
    }

    private val requestedMoves: List<PendingMove> by lazy {
        PendingMove.fromJson(intent.getStringExtra(EXTRA_PHOTOS_TO_MOVE_JSON))
    }

    private val photoRepository by lazy { PhotoRepository(this) }
    private val reviewRepository by lazy { ReviewRepository(this) }
    private val preferencesRepository by lazy { PreferencesRepository(this) }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var selectedForDelete: List<String> = emptyList()
    private var selectedForMove: List<PendingMove> = emptyList()
    private var nextMoveIndex: Int = 0
    private var movedSuccessCount: Int = 0
    private val moveFailedUris = mutableListOf<String>()
    private var deletedGoneCount: Int = 0
    private var deleteFailedCount: Int = 0
    private var roundFreedBytes: Long = 0L
    private var showCompletionEpilogue: Boolean = false
    @Volatile private var milestoneRecorded: Boolean = false
    private var isProcessingState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (requestedDeletes.isEmpty() && requestedMoves.isEmpty()) {
            finishAndRemoveTask()
            return
        }
        val autoExecute = intent.getBooleanExtra(EXTRA_AUTO_EXECUTE, false)
        if (autoExecute) {
            // 弹窗内最后一页已完成用户核对确认：此处仅作为透明无界面宿主直接拉起系统 MediaStore 授权框
            startExecution(requestedDeletes, requestedMoves)
            return
        }
        setContent {
            PHOTOSMANAGERTheme {
                ConfirmActionsScreen(
                    photosToDelete = requestedDeletes,
                    photosToMove = requestedMoves,
                    isProcessing = isProcessingState.value,
                    onConfirm = { selectedDeletes, selectedMoves ->
                        if (!isProcessingState.value) {
                            startExecution(selectedDeletes, selectedMoves)
                        }
                    },
                    onCancel = {
                        val allUris = requestedDeletes + requestedMoves.map { it.uri }
                        reviewRepository.releaseAsync(allUris)
                        finishAndRemoveTask()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (movedSuccessCount > 0 || deletedGoneCount > 0) {
            SessionPreloader.markMediaDirty()
            SessionPreloader.prepareAsync(applicationContext, forceSync = true)
        }
    }

    private fun startExecution(deletes: List<String>, moves: List<PendingMove>) {
        isProcessingState.value = true
        ioScope.launch {
            val lockedUris = preferencesRepository.lockedPhotoUris.first()
            val lockedAlbums = preferencesRepository.lockedAlbums.first()
            val deleteAlbumMap = if (deletes.isNotEmpty() && lockedAlbums.isNotEmpty()) {
                photoRepository.getPhotosByUris(deletes).associate { it.uri to it.albumName }
            } else {
                emptyMap()
            }
            val safeDeletes = mutableListOf<String>()
            val blockedDeletes = mutableListOf<String>()
            for (u in deletes) {
                if (PreferencesRepository.isItemLocked(u, deleteAlbumMap[u].orEmpty(), lockedUris, lockedAlbums)) {
                    blockedDeletes.add(u)
                } else {
                    safeDeletes.add(u)
                }
            }
            withContext(Dispatchers.Main) {
                if (blockedDeletes.isNotEmpty()) {
                    Toast.makeText(
                        applicationContext,
                        getString(R.string.lock_delete_skipped_batch, blockedDeletes.size),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                selectedForDelete = safeDeletes
                selectedForMove = moves
                nextMoveIndex = 0
                movedSuccessCount = 0
                moveFailedUris.clear()
                deletedGoneCount = 0
                deleteFailedCount = 0

                val uncheckedDeletes = requestedDeletes - safeDeletes.toSet()
                val selectedMoveUris = moves.map { it.uri }.toSet()
                val uncheckedMoves = requestedMoves.map { it.uri }.filterNot { it in selectedMoveUris }
                reviewRepository.releaseAsync(uncheckedDeletes + uncheckedMoves)

                if (moves.isEmpty() && safeDeletes.isEmpty()) {
                    finishAndRemoveTask()
                    return@withContext
                }

                if (moves.isNotEmpty()) {
                    beginMovePhase()
                } else {
                    beginDeletePhase()
                }
            }
        }
    }

    private fun beginMovePhase() {
        val needsBatchWriteRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !PermissionHelper.canDeleteWithoutConfirm(this)
        if (needsBatchWriteRequest) {
            try {
                val uris = selectedForMove.map { Uri.parse(it.uri) }
                val writeRequest = MediaStore.createWriteRequest(contentResolver, uris)
                startIntentSenderForResult(
                    writeRequest.intentSender,
                    REQUEST_MOVE_WRITE_BATCH,
                    null,
                    0,
                    0,
                    0,
                    null
                )
                return
            } catch (e: Exception) {
                Log.e(TAG, "创建批量移动授权请求失败，回退直接尝试移动", e)
            }
        }
        processNextMove()
    }

    private fun processNextMove() {
        ioScope.launch {
            while (nextMoveIndex < selectedForMove.size) {
                val item = selectedForMove[nextMoveIndex]
                when (val result = photoRepository.movePhoto(item.uri, item.target)) {
                    is PhotoRepository.MoveResult.Success -> {
                        movedSuccessCount++
                        nextMoveIndex++
                    }
                    is PhotoRepository.MoveResult.NeedsPermission -> {
                        withContext(Dispatchers.Main) {
                            try {
                                startIntentSenderForResult(
                                    result.intentSender,
                                    REQUEST_MOVE_SINGLE_Q,
                                    null,
                                    0,
                                    0,
                                    0,
                                    null
                                )
                            } catch (e: Exception) {
                                Log.e(TAG, "发起 Android 10 移动授权失败", e)
                                moveFailedUris.add(item.uri)
                                nextMoveIndex++
                                processNextMove()
                            }
                        }
                        return@launch
                    }
                    is PhotoRepository.MoveResult.Failure -> {
                        Log.w(TAG, "移动失败: ${item.uri} -> ${item.target.relativePath}, reason=${result.reason}")
                        moveFailedUris.add(item.uri)
                        nextMoveIndex++
                    }
                }
            }

            if (moveFailedUris.isNotEmpty()) {
                reviewRepository.release(moveFailedUris)
            }

            withContext(Dispatchers.Main) {
                beginDeletePhase()
            }
        }
    }

    private fun beginDeletePhase() {
        if (selectedForDelete.isEmpty()) {
            completeAndFinish()
            return
        }
        val needsSystemConfirm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !PermissionHelper.canDeleteWithoutConfirm(this)
        if (needsSystemConfirm) {
            try {
                val photoUris = selectedForDelete.map { Uri.parse(it) }
                val deleteRequest = MediaStore.createDeleteRequest(contentResolver, photoUris)
                startIntentSenderForResult(
                    deleteRequest.intentSender,
                    REQUEST_DELETE_BATCH,
                    null,
                    0,
                    0,
                    0,
                    null
                )
            } catch (e: Exception) {
                Log.e(TAG, "创建删除请求失败", e)
                performActualDelete(selectedForDelete)
            }
        } else {
            performActualDelete(selectedForDelete)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_MOVE_WRITE_BATCH -> {
                if (resultCode == RESULT_OK) {
                    processNextMove()
                } else {
                    Log.w(TAG, "用户拒绝移动授权")
                    val refused = selectedForMove.map { it.uri }
                    moveFailedUris.addAll(refused)
                    reviewRepository.releaseAsync(refused)
                    beginDeletePhase()
                }
            }
            REQUEST_MOVE_SINGLE_Q -> {
                if (resultCode == RESULT_OK) {
                    processNextMove()
                } else {
                    selectedForMove.getOrNull(nextMoveIndex)?.let {
                        moveFailedUris.add(it.uri)
                    }
                    nextMoveIndex++
                    processNextMove()
                }
            }
            REQUEST_DELETE_BATCH -> {
                if (resultCode == RESULT_OK) {
                    performActualDelete(selectedForDelete)
                } else {
                    Log.w(TAG, "用户拒绝删除权限")
                    deleteFailedCount = selectedForDelete.size
                    reviewRepository.releaseAsync(selectedForDelete)
                    completeAndFinish()
                }
            }
        }
    }

    private fun performActualDelete(photos: List<String>) {
        ioScope.launch {
            val sizeByUri = runCatching {
                photoRepository.getPhotosByUris(photos).associate { it.uri to it.size.coerceAtLeast(0L) }
            }.getOrDefault(emptyMap())
            val failed = mutableListOf<String>()
            photos.forEach { uri ->
                if (!photoRepository.deletePhoto(uri)) {
                    failed.add(uri)
                }
            }
            val goneUris = photoRepository.filterGoneUris(photos)
            val goneCount = goneUris.size
            roundFreedBytes = goneUris.sumOf { sizeByUri[it] ?: 0L }
            if (goneUris.isNotEmpty()) {
                runCatching {
                    PhotoReminderRepository(this@ConfirmDeleteActivity).cancelAndDeleteByUris(goneUris)
                }
                runCatching {
                    MediaOcrRepository(this@ConfirmDeleteActivity).removeForUris(goneUris)
                }
            }
            deletedGoneCount = goneCount
            deleteFailedCount = (photos.size - goneCount).coerceAtLeast(0)
            val stillThere = if (goneCount < photos.size) failed else emptyList()
            if (stillThere.isNotEmpty()) {
                reviewRepository.release(stillThere)
            }
            recordHandledMilestone()
            withContext(Dispatchers.Main) {
                finishWithSummary()
            }
        }
    }

    private suspend fun recordHandledMilestone() {
        showCompletionEpilogue = runCatching {
            preferencesRepository.completionEpilogueEnabled.first()
        }.getOrDefault(false)
        if (milestoneRecorded) return
        milestoneRecorded = true
        val handledCount = movedSuccessCount + deletedGoneCount
        if (handledCount <= 0) return
        val after = preferencesRepository.addHandledPhotos(handledCount)
        if (roundFreedBytes > 0L) {
            preferencesRepository.addFreedBytes(roundFreedBytes)
        }
        PreferencesRepository.deletedMilestone(after - handledCount, after)?.let { milestone ->
            NotificationHelper.showDeletedMilestone(this@ConfirmDeleteActivity, milestone)
        }
    }

    private fun completeAndFinish() {
        ioScope.launch {
            recordHandledMilestone()
            withContext(Dispatchers.Main) {
                finishWithSummary()
            }
        }
    }

    private fun finishWithSummary() {
        val message = when {
            showCompletionEpilogue && roundFreedBytes > 0L ->
                getString(
                    R.string.epilogue_toast_with_freed,
                    PreferencesRepository.formatStorageSize(roundFreedBytes)
                )
            showCompletionEpilogue && movedSuccessCount > 0 && moveFailedUris.isEmpty() ->
                getString(R.string.epilogue_toast_moved_put_down, movedSuccessCount)
            movedSuccessCount > 0 && deletedGoneCount > 0 ->
                getString(R.string.confirm_toast_moved_and_deleted, movedSuccessCount, deletedGoneCount)
            movedSuccessCount > 0 && moveFailedUris.isNotEmpty() ->
                getString(R.string.confirm_toast_moved_partial, movedSuccessCount, moveFailedUris.size)
            movedSuccessCount > 0 ->
                getString(R.string.confirm_toast_moved_only, movedSuccessCount)
            moveFailedUris.isNotEmpty() && deletedGoneCount == 0 ->
                getString(R.string.confirm_toast_move_failed, moveFailedUris.size)
            else -> null
        }
        if (message != null) {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
        finishAndRemoveTask()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmActionsScreen(
    photosToDelete: List<String>,
    photosToMove: List<PendingMove>,
    isProcessing: Boolean,
    onConfirm: (List<String>, List<PendingMove>) -> Unit,
    onCancel: () -> Unit
) {
    var selectedDeletes by remember { mutableStateOf(photosToDelete.toSet()) }
    var selectedMoveUris by remember { mutableStateOf(photosToMove.map { it.uri }.toSet()) }

    val hasDeletes = photosToDelete.isNotEmpty()
    val hasMoves = photosToMove.isNotEmpty()
    val totalSelected = selectedDeletes.size + selectedMoveUris.size

    val titleText = when {
        hasMoves && hasDeletes -> stringResource(R.string.confirm_title_mixed)
        hasMoves -> stringResource(R.string.confirm_title_move)
        else -> stringResource(R.string.confirm_title)
    }

    val confirmButtonText = when {
        selectedMoveUris.isNotEmpty() && selectedDeletes.isNotEmpty() ->
            stringResource(R.string.confirm_mixed_n, selectedMoveUris.size, selectedDeletes.size)
        selectedMoveUris.isNotEmpty() ->
            stringResource(R.string.confirm_move_n, selectedMoveUris.size)
        else ->
            stringResource(R.string.confirm_delete_n, selectedDeletes.size)
    }

    val confirmBgColor by animateColorAsState(
        targetValue = if (selectedDeletes.isNotEmpty()) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(220),
        label = "confirmBgColor"
    )
    val confirmFgColor by animateColorAsState(
        targetValue = if (selectedDeletes.isNotEmpty()) {
            MaterialTheme.colorScheme.onError
        } else {
            MaterialTheme.colorScheme.onPrimary
        },
        animationSpec = tween(220),
        label = "confirmFgColor"
    )

    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    LiquidGlassAmbientBackdropBox { pageBackdrop ->
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LiquidGlassTopBar(title = { Text(titleText) })
        },
        bottomBar = {
            val bottomTint = LiquidGlass.floatingChromeColor(
                chromeBase = MaterialTheme.colorScheme.surface,
                isDark = isDark,
                enabled = glassEnabled
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (glassEnabled) {
                            Modifier.liquidGlassSurface(
                                backdrop = pageBackdrop,
                                shape = RectangleShape,
                                tint = bottomTint,
                                isDark = isDark,
                                enabled = true,
                                cornerRadius = 0.dp,
                                blurRadius = 20.dp,
                                flatSheet = true
                            )
                        } else {
                            Modifier.background(MaterialTheme.colorScheme.surface)
                        }
                    )
            ) {
                if (glassEnabled) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
                    )
                }
                BottomAppBar(
                    containerColor = Color.Transparent
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = onCancel,
                            enabled = !isProcessing,
                            variant = LiquidGlassButtonVariant.NEUTRAL,
                            cornerRadius = 12.dp,
                            backdrop = pageBackdrop,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(stringResource(R.string.confirm_cancel), fontWeight = FontWeight.Medium)
                        }
                        LiquidGlassButton(
                            onClick = {
                                val chosenDeletes = photosToDelete.filter { it in selectedDeletes }
                                val chosenMoves = photosToMove.filter { it.uri in selectedMoveUris }
                                onConfirm(chosenDeletes, chosenMoves)
                            },
                            enabled = !isProcessing && totalSelected > 0,
                            variant = if (selectedDeletes.isNotEmpty()) {
                                LiquidGlassButtonVariant.DANGER
                            } else {
                                LiquidGlassButtonVariant.PRIMARY
                            },
                            cornerRadius = 12.dp,
                            backdrop = pageBackdrop,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            AnimatedContent(
                                targetState = isProcessing to confirmButtonText,
                                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                                label = "confirmBtnContent"
                            ) { (processing, label) ->
                                if (processing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = LocalContentColor.current
                                    )
                                } else {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hasMoves) {
                item(key = "section_moves") {
                    ConfirmSectionHeader(
                        text = stringResource(R.string.confirm_section_move, selectedMoveUris.size),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                items(photosToMove, key = { "move_${it.uri}" }) { pendingMove ->
                    PhotoMoveItem(
                        pendingMove = pendingMove,
                        isSelected = pendingMove.uri in selectedMoveUris,
                        enabled = !isProcessing,
                        modifier = Modifier.animateItem(),
                        onToggle = {
                            selectedMoveUris = if (pendingMove.uri in selectedMoveUris) {
                                selectedMoveUris - pendingMove.uri
                            } else {
                                selectedMoveUris + pendingMove.uri
                            }
                        }
                    )
                }
            }

            if (hasDeletes) {
                if (hasMoves) {
                    item(key = "section_divider") {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                    item(key = "section_deletes") {
                        ConfirmSectionHeader(
                            text = stringResource(R.string.confirm_section_delete, selectedDeletes.size),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                items(photosToDelete, key = { "delete_$it" }) { uri ->
                    PhotoDeleteItem(
                        uri = uri,
                        isSelected = selectedDeletes.contains(uri),
                        enabled = !isProcessing,
                        modifier = Modifier.animateItem(),
                        onToggle = {
                            selectedDeletes = if (selectedDeletes.contains(uri)) {
                                selectedDeletes - uri
                            } else {
                                selectedDeletes + uri
                            }
                        }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun ConfirmSectionHeader(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun PhotoMoveItem(
    pendingMove: PendingMove,
    isSelected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val itemAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.48f,
        animationSpec = tween(180),
        label = "moveItemAlpha"
    )
    val rowBg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.surface
        else Color.Transparent,
        animationSpec = tween(180),
        label = "moveRowBg"
    )
    val imageRequest = remember(pendingMove.uri, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(pendingMove.uri))
            .videoFrameMillis(0L)
            .crossfade(180)
            .build()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = rowBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onToggle)
                .heightIn(min = ThumbnailSize + 16.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(ThumbnailSize)
                    .graphicsLayer { alpha = itemAlpha }
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = stringResource(R.string.dialog_preview),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (pendingMove.uri.contains("/video/")) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_video_play),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = itemAlpha }
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = pendingMove.displayName.ifBlank {
                        Uri.parse(pendingMove.uri).lastPathSegment ?: pendingMove.uri
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = stringResource(
                            R.string.confirm_move_route,
                            pendingMove.sourceAlbum,
                            pendingMove.target.albumName
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            LiquidGlassCheckbox(
                checked = isSelected,
                enabled = enabled,
                onCheckedChange = { onToggle() }
            )
        }
    }
}

@Composable
fun PhotoDeleteItem(
    uri: String,
    isSelected: Boolean,
    enabled: Boolean = true,
    displayName: String = "",
    sourceAlbum: String = "",
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val itemAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.48f,
        animationSpec = tween(180),
        label = "deleteItemAlpha"
    )
    val rowBg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.surface
        else Color.Transparent,
        animationSpec = tween(180),
        label = "deleteRowBg"
    )
    val imageRequest = remember(uri, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(uri))
            .videoFrameMillis(0L)
            .crossfade(180)
            .build()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = rowBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onToggle)
                .heightIn(min = ThumbnailSize + 16.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(ThumbnailSize)
                    .graphicsLayer { alpha = itemAlpha }
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = stringResource(R.string.dialog_preview),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (uri.contains("/video/")) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.52f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_video_play),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = itemAlpha }
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = displayName.ifBlank { Uri.parse(uri).lastPathSegment ?: uri },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (sourceAlbum.isNotBlank()) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (sourceAlbum.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = stringResource(R.string.float_album_from, sourceAlbum),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            LiquidGlassCheckbox(
                checked = isSelected,
                enabled = enabled,
                onCheckedChange = { onToggle() }
            )
        }
    }
}
