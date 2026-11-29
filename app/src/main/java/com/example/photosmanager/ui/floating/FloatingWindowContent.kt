package com.example.photosmanager.ui.floating

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photosmanager.R
import com.example.photosmanager.data.model.AlbumInfo
import com.example.photosmanager.data.model.MoveTarget
import com.example.photosmanager.data.model.PendingMove
import com.example.photosmanager.data.model.PhotoAction
import com.example.photosmanager.data.model.PhotoSelection
import com.example.photosmanager.data.repository.PhotoRepository
import com.example.photosmanager.data.repository.PreferencesRepository
import com.example.photosmanager.data.repository.ReviewRepository
import com.example.photosmanager.data.session.SessionStore
import com.example.photosmanager.ui.components.pressScale
import com.example.photosmanager.ui.settings.SettingsActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun FloatingWindowContent(
    onDismiss: () -> Unit,
    onFocusableChange: (Boolean) -> Unit = {},
    onComplete: (List<String>, List<PendingMove>) -> Unit
) {
    val context = LocalContext.current
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val reviewRepository = remember { ReviewRepository(context) }
    val scope = rememberCoroutineScope()

    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val screenWidthPx = remember(screenWidthDp) {
        with(density) { screenWidthDp.dp.toPx() }
    }
    val swipeThreshold = remember(screenWidthPx) { screenWidthPx * 0.14f }

    var sheetVisible by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    val sheetDragOffset = remember { Animatable(0f) }
    val dismissDragThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }

    var photos by remember { mutableStateOf<List<PhotoSelection>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var enabledAlbums by remember { mutableStateOf<Set<String>>(emptySet()) }
    var photosPerSession by remember { mutableIntStateOf(5) }
    var nearbyCount by remember { mutableIntStateOf(10) }
    var isLoading by remember { mutableStateOf(true) }
    var allReviewed by remember { mutableStateOf(false) }
    var reviewedTotal by remember { mutableIntStateOf(0) }
    var reloadTick by remember { mutableIntStateOf(0) }

    var showMovePicker by remember { mutableStateOf(false) }
    var availableAlbums by remember { mutableStateOf<List<AlbumInfo>>(emptyList()) }
    var recentTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    var flaggedAlbums by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isAlbumsLoading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        sheetVisible = true
    }

    fun closeWithAnimation(afterClose: () -> Unit) {
        if (isClosing) return
        isClosing = true
        sheetVisible = false
        scope.launch {
            delay(175L)
            afterClose()
        }
    }

    fun finishOrAdvance(position: Int) {
        val snapshotQueue = SessionStore.queue
        photos = snapshotQueue
        if (position < snapshotQueue.size - 1) {
            slideDirection = 1
            val next = position + 1
            currentIndex = next
            SessionStore.setIndex(context, next)
        } else {
            val toDelete = snapshotQueue
                .filter { it.action == PhotoAction.MARK_DELETE }
                .map { it.photoInfo.uri }
            val toMove = snapshotQueue.mapNotNull { sel ->
                val target = sel.moveTarget
                if (sel.action == PhotoAction.MARK_MOVE && target != null) {
                    PendingMove(
                        uri = sel.photoInfo.uri,
                        displayName = sel.photoInfo.displayName,
                        sourceAlbum = sel.photoInfo.albumName,
                        target = target
                    )
                } else {
                    null
                }
            }
            SessionStore.finish(context)
            closeWithAnimation {
                if (toDelete.isEmpty() && toMove.isEmpty()) {
                    onDismiss()
                } else {
                    onComplete(toDelete, toMove)
                }
            }
        }
    }

    LaunchedEffect(reloadTick) {
        isLoading = true
        allReviewed = false
        try {
            val albums = preferencesRepository.enabledAlbums.first()
            val sessionCount = preferencesRepository.photosPerSession.first()
            val nearby = preferencesRepository.nearbyPhotosCount.first()
            enabledAlbums = albums
            photosPerSession = sessionCount
            nearbyCount = nearby

            SessionStore.restoreIfNeeded(context)
            if (SessionStore.isActive) {
                photos = SessionStore.queue
                currentIndex = SessionStore.currentIndex
                isLoading = false
                return@LaunchedEffect
            }

            if (albums.isNotEmpty()) {
                val allPhotos = photoRepository.getAllPhotosFromAlbums(albums)
                val uniquePhotos = allPhotos.distinctBy { it.uri }
                val reviewed = reviewRepository.getReviewedUris()
                val eligible = uniquePhotos.filterNot { it.uri in reviewed }
                if (eligible.isEmpty() && uniquePhotos.isNotEmpty()) {
                    photos = emptyList()
                    allReviewed = true
                    reviewedTotal = uniquePhotos.size
                    isLoading = false
                    return@LaunchedEffect
                }
                val photosToUse = if (eligible.size < photosPerSession) {
                    eligible
                } else {
                    eligible.shuffled().take(photosPerSession)
                }
                val selections = photosToUse.map { PhotoSelection(it) }
                SessionStore.startRound(context, selections)
                photos = SessionStore.queue
                currentIndex = 0
                isLoading = false
            } else {
                isLoading = false
            }
        } catch (e: Exception) {
            android.util.Log.e("FloatingWindowContent", "初始化失败", e)
            isLoading = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = sheetVisible,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it / 2 }
            ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(
                animationSpec = tween(170, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 2 }
            ) + fadeOut(tween(150))
        ) {
            val sheetDragModifier = Modifier.pointerInput(dismissDragThresholdPx) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (sheetDragOffset.value >= dismissDragThresholdPx) {
                            closeWithAnimation(onDismiss)
                        } else {
                            scope.launch {
                                sheetDragOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            sheetDragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val next = (sheetDragOffset.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { sheetDragOffset.snapTo(next) }
                    }
                )
            }
            val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = sheetDragOffset.value.coerceAtLeast(0f)
                    },
                shape = sheetShape,
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 1.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(
                    width = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // 顶部拖拽把手条：支持向下拖动关闭浮窗，未达阈值时弹性回位
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(sheetDragModifier)
                                .padding(top = 12.dp, bottom = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f))
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center),
                                    strokeWidth = 3.dp
                                )
                            } else if (allReviewed) {
                                SessionCompleteContent(
                                    totalPhotos = reviewedTotal,
                                    headerDragModifier = sheetDragModifier,
                                    onDismiss = { closeWithAnimation(onDismiss) },
                                    onOpenSettings = {
                                        closeWithAnimation {
                                            context.startActivity(
                                                android.content.Intent(context, SettingsActivity::class.java)
                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                            onDismiss()
                                        }
                                    },
                                    onRestartCycle = {
                                        scope.launch {
                                            reviewRepository.startNewCycle()
                                            reloadTick++
                                        }
                                    }
                                )
                            } else if (photos.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = { closeWithAnimation(onDismiss) }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.cd_close)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.float_no_photo),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else if (currentIndex < photos.size) {
                                val currentPhoto = photos[currentIndex]
                                PhotoViewerContent(
                                    photoSelection = currentPhoto,
                                    albumName = currentPhoto.photoInfo.albumName,
                                    screenWidthPx = screenWidthPx,
                                    headerDragModifier = sheetDragModifier,
                                    swipeThreshold = swipeThreshold,
                                    slideDirection = slideDirection,
                                    nearbyEnabled = !currentPhoto.fromNearby,
                                    onAction = { action ->
                                        val position = currentIndex
                                        when (action) {
                                            PhotoAction.KEEP, PhotoAction.MARK_DELETE -> {
                                                SessionStore.setAction(context, position, action)
                                                reviewRepository.markReviewedAsync(photos[position].photoInfo.uri)
                                                finishOrAdvance(position)
                                            }
                                            PhotoAction.MARK_MOVE -> {
                                                showMovePicker = true
                                                scope.launch {
                                                    isAlbumsLoading = true
                                                    try {
                                                        val all = photoRepository.getAllAlbums()
                                                        val recents = preferencesRepository.recentMoveTargets.first()
                                                        val flagged = preferencesRepository.flaggedAlbums.first()
                                                        recentTargets = recents
                                                        flaggedAlbums = flagged
                                                        availableAlbums = PhotoRepository.sortAlbumsForMove(
                                                            albums = all,
                                                            currentBucketId = currentPhoto.photoInfo.bucketId,
                                                            currentAlbumName = currentPhoto.photoInfo.albumName,
                                                            recentRelativePaths = recents
                                                        )
                                                    } catch (e: Exception) {
                                                        android.util.Log.e("FloatingWindowContent", "读取目标相册列表失败", e)
                                                        availableAlbums = emptyList()
                                                    } finally {
                                                        isAlbumsLoading = false
                                                    }
                                                }
                                            }
                                            PhotoAction.VIEW_NEARBY -> {
                                                scope.launch {
                                                    val nearby = photoRepository.getNearbyPhotos(
                                                        currentPhoto.photoInfo,
                                                        nearbyCount
                                                    )
                                                    val existingUris = photos.map { it.photoInfo.uri }.toSet()
                                                    val uniqueNearby = nearby
                                                        .filter { it.uri !in existingUris }
                                                        .map { PhotoSelection(it, fromNearby = true) }
                                                    if (uniqueNearby.isNotEmpty()) {
                                                        SessionStore.insertAfterCurrent(context, uniqueNearby)
                                                        photos = SessionStore.queue
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onDismiss = { closeWithAnimation(onDismiss) },
                                    onSwipeLeft = {
                                        if (currentIndex < photos.size - 1) {
                                            slideDirection = 1
                                            val next = currentIndex + 1
                                            currentIndex = next
                                            SessionStore.setIndex(context, next)
                                        }
                                    },
                                    onSwipeRight = {
                                        if (currentIndex > 0) {
                                            slideDirection = -1
                                            val previous = currentIndex - 1
                                            currentIndex = previous
                                            SessionStore.setIndex(context, previous)
                                        }
                                    },
                                    currentIndex = currentIndex,
                                    totalCount = photos.size
                                )
                            }
                        }
                    }

                    // 移动到目标相册浮层：柔和滑入淡入，避免生硬切屏
                    AnimatedVisibility(
                        visible = showMovePicker && currentIndex < photos.size,
                        modifier = Modifier.fillMaxSize(),
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it / 5 }
                        ) + fadeIn(tween(200)),
                        exit = slideOutVertically(
                            animationSpec = tween(170, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 5 }
                        ) + fadeOut(tween(150))
                    ) {
                        MoveAlbumPickerOverlay(
                            albums = availableAlbums,
                            recentRelativePaths = recentTargets,
                            flaggedAlbums = flaggedAlbums,
                            isLoading = isAlbumsLoading,
                            onFocusableChange = onFocusableChange,
                            onSelectTarget = { target ->
                                val position = currentIndex
                                val photoUri = photos.getOrNull(position)?.photoInfo?.uri
                                showMovePicker = false
                                SessionStore.setMove(context, position, target)
                                if (photoUri != null) {
                                    reviewRepository.markReviewedAsync(photoUri)
                                }
                                scope.launch {
                                    preferencesRepository.recordRecentMoveTarget(target.relativePath)
                                }
                                finishOrAdvance(position)
                            },
                            onClose = {
                                showMovePicker = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveAlbumPickerOverlay(
    albums: List<AlbumInfo>,
    recentRelativePaths: List<String>,
    flaggedAlbums: Set<String>,
    isLoading: Boolean,
    onFocusableChange: (Boolean) -> Unit,
    onSelectTarget: (MoveTarget) -> Unit,
    onClose: () -> Unit
) {
    var creatingNew by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }

    val invalidNameError = stringResource(R.string.move_new_album_invalid)
    val recentSet = remember(recentRelativePaths) {
        recentRelativePaths.map { PhotoRepository.normalizeRelativePath(it).lowercase() }.toSet()
    }
    val duplicateNames = remember(albums) {
        albums.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
    }

    val pickerScope = rememberCoroutineScope()
    val pickerDragOffset = remember { Animatable(0f) }
    val pickerDismissThresholdPx = with(LocalDensity.current) { 80.dp.toPx() }
    val pickerDragModifier = Modifier.pointerInput(pickerDismissThresholdPx) {
        detectVerticalDragGestures(
            onDragEnd = {
                if (pickerDragOffset.value >= pickerDismissThresholdPx) {
                    onClose()
                } else {
                    pickerScope.launch {
                        pickerDragOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                }
            },
            onDragCancel = {
                pickerScope.launch {
                    pickerDragOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            },
            onVerticalDrag = { _, dragAmount ->
                val next = (pickerDragOffset.value + dragAmount).coerceAtLeast(0f)
                pickerScope.launch { pickerDragOffset.snapTo(next) }
            }
        )
    }

    DisposableEffect(creatingNew) {
        onFocusableChange(creatingNew)
        onDispose {
            onFocusableChange(false)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = pickerDragOffset.value.coerceAtLeast(0f)
            },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(pickerDragModifier)
                    .padding(top = 2.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f))
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(pickerDragModifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.move_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            creatingNew = !creatingNew
                            nameError = null
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.move_new_album))
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = creatingNew,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(12.dp)
                ) {
                    OutlinedTextField(
                        value = newAlbumName,
                        onValueChange = {
                            newAlbumName = it
                            nameError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text(stringResource(R.string.move_new_album_hint)) },
                        isError = nameError != null,
                        supportingText = {
                            val text = nameError ?: stringResource(R.string.move_new_album_path_note)
                            Text(text)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = {
                                creatingNew = false
                                newAlbumName = ""
                                nameError = null
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.confirm_cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val sanitized = PhotoRepository.sanitizeAlbumName(newAlbumName)
                                if (sanitized == null) {
                                    nameError = invalidNameError
                                } else {
                                    val relPath = PhotoRepository.buildNewAlbumRelativePath(sanitized)
                                    val existing = albums.firstOrNull {
                                        PhotoRepository.normalizeRelativePath(it.relativePath)
                                            .equals(relPath, ignoreCase = true)
                                    }
                                    onSelectTarget(
                                        existing?.toMoveTarget() ?: MoveTarget(
                                            albumName = sanitized,
                                            relativePath = relPath
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.move_new_album_confirm))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            strokeWidth = 3.dp
                        )
                    }
                    albums.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.move_picker_empty),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = albums,
                                key = { "${it.bucketId}_${it.relativePath}" }
                            ) { album ->
                                val isRecent = PhotoRepository.normalizeRelativePath(album.relativePath)
                                    .lowercase() in recentSet
                                val showPath = album.name in duplicateNames
                                val isFlagged = album.name in flaggedAlbums
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isRecent) {
                                        MaterialTheme.colorScheme.surface
                                    } else {
                                        Color.Transparent
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectTarget(album.toMoveTarget()) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = album.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = if (isRecent) FontWeight.Medium else FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isFlagged) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_flag),
                                                        contentDescription = stringResource(R.string.cd_album_flagged),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                if (isRecent) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.move_recent_tag),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (showPath) {
                                                Text(
                                                    text = album.relativePath.trimEnd('/'),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.move_album_count, album.photoCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionCompleteContent(
    totalPhotos: Int,
    headerDragModifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onRestartCycle: () -> Unit
) {
    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { contentVisible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = contentVisible,
                enter = scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(260))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.float_done_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.float_done_body, totalPhotos),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.float_done_hint),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth(0.75f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.float_go_settings))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onRestartCycle,
                        modifier = Modifier.fillMaxWidth(0.75f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.float_restart_round))
                    }
                }
            }
        }
    }
}

@Composable
fun PhotoViewerContent(
    photoSelection: PhotoSelection,
    albumName: String,
    screenWidthPx: Float,
    headerDragModifier: Modifier = Modifier,
    swipeThreshold: Float,
    slideDirection: Int,
    nearbyEnabled: Boolean,
    onAction: (PhotoAction) -> Unit,
    onDismiss: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    currentIndex: Int,
    totalCount: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }

    LaunchedEffect(photoSelection.photoInfo.uri) {
        dragOffset.snapTo(0f)
    }

    val statusHint = when (photoSelection.action) {
        PhotoAction.MARK_MOVE -> photoSelection.moveTarget?.let {
            stringResource(R.string.float_status_move_to, it.albumName)
        }
        PhotoAction.MARK_DELETE -> stringResource(R.string.float_status_marked_delete)
        else -> null
    }
    val isDeleteStatus = photoSelection.action == PhotoAction.MARK_DELETE

    val targetProgress = if (totalCount > 0) {
        ((currentIndex + 1).toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "floatProgress"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
    ) {
        // 顶部相册信息与当前标记状态（同样支持下拉关闭）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.float_album_from, albumName),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AnimatedVisibility(
                    visible = statusHint != null,
                    enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                ) {
                    statusHint?.let { hint ->
                        val badgeContainer by animateColorAsState(
                            targetValue = if (isDeleteStatus) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            animationSpec = tween(200),
                            label = "statusBadgeContainer"
                        )
                        val badgeContent by animateColorAsState(
                            targetValue = if (isDeleteStatus) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            animationSpec = tween(200),
                            label = "statusBadgeContent"
                        )
                        Surface(
                            modifier = Modifier.padding(top = 4.dp),
                            shape = RoundedCornerShape(6.dp),
                            color = badgeContainer
                        ) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 照片视口：支持实时水平跟手拖动、边缘阻尼回弹、方向感知切换动画，且不与长图竖向滚动冲突
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .pointerInput(swipeThreshold, currentIndex, totalCount) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val offset = dragOffset.value
                            if (offset > swipeThreshold && currentIndex > 0) {
                                onSwipeRight()
                            } else if (offset < -swipeThreshold && currentIndex < totalCount - 1) {
                                onSwipeLeft()
                            }
                            scope.launch {
                                dragOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            val atLeftEdge = currentIndex == 0 && (dragOffset.value + dragAmount) > 0f
                            val atRightEdge = currentIndex >= totalCount - 1 && (dragOffset.value + dragAmount) < 0f
                            val resistance = if (atLeftEdge || atRightEdge) 0.25f else 1f
                            val maxOffset = (screenWidthPx * 0.65f).coerceAtLeast(180f)
                            val next = (dragOffset.value + dragAmount * resistance)
                                .coerceIn(-maxOffset, maxOffset)
                            scope.launch {
                                dragOffset.snapTo(next)
                            }
                        }
                    )
                }
        ) {
            AnimatedContent(
                targetState = photoSelection.photoInfo.uri,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val dx = dragOffset.value
                        translationX = dx
                        rotationZ = (dx / 72f).coerceIn(-3.5f, 3.5f)
                        val norm = abs(dx) / screenWidthPx.coerceAtLeast(1f)
                        alpha = (1f - norm * 0.45f).coerceIn(0.65f, 1f)
                    },
                transitionSpec = {
                    val forward = slideDirection >= 0
                    val enter = slideInHorizontally(
                        animationSpec = tween(230, easing = FastOutSlowInEasing),
                        initialOffsetX = { if (forward) it / 4 else -it / 4 }
                    ) + fadeIn(tween(220)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = tween(220)
                    )
                    val exit = slideOutHorizontally(
                        animationSpec = tween(170, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (forward) -it / 5 else it / 5 }
                    ) + fadeOut(tween(150)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(150)
                    )
                    enter togetherWith exit
                },
                label = "photoTransition"
            ) { photoUriString ->
                val scrollState = rememberScrollState()
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                        contentAlignment = Alignment.Center
                    ) {
                        val imageUri = remember(photoUriString) {
                            runCatching { Uri.parse(photoUriString) }.getOrNull()
                        }
                        if (imageUri != null) {
                            val request = remember(imageUri, context) {
                                ImageRequest.Builder(context)
                                    .data(imageUri)
                                    .crossfade(200)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.float_load_failed),
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (scrollState.maxValue > 0) {
                        val scrollProgress = scrollState.value.toFloat() / scrollState.maxValue.toFloat()
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(4.dp)
                                .padding(vertical = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .background(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(scrollProgress.coerceIn(0.05f, 1f))
                                    .background(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                                    .align(Alignment.TopCenter)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 四个主操作按钮：清晰区分常规 / 辅助 / 危险操作，并在回滑时高亮当前已标记状态
        val actionShape = RoundedCornerShape(12.dp)
        val compactPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)

        val keepActive = photoSelection.action == PhotoAction.KEEP
        val moveActive = photoSelection.action == PhotoAction.MARK_MOVE
        val deleteActive = photoSelection.action == PhotoAction.MARK_DELETE

        val keepBg by animateColorAsState(
            targetValue = if (keepActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primaryContainer,
            animationSpec = tween(200),
            label = "keepBg"
        )
        val keepFg by animateColorAsState(
            targetValue = if (keepActive) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onPrimaryContainer,
            animationSpec = tween(200),
            label = "keepFg"
        )

        val moveBg by animateColorAsState(
            targetValue = if (moveActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.secondaryContainer,
            animationSpec = tween(200),
            label = "moveBg"
        )
        val moveFg by animateColorAsState(
            targetValue = if (moveActive) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSecondaryContainer,
            animationSpec = tween(200),
            label = "moveFg"
        )

        val deleteBg by animateColorAsState(
            targetValue = if (deleteActive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.errorContainer,
            animationSpec = tween(200),
            label = "deleteBg"
        )
        val deleteFg by animateColorAsState(
            targetValue = if (deleteActive) MaterialTheme.colorScheme.onError
            else MaterialTheme.colorScheme.onErrorContainer,
            animationSpec = tween(200),
            label = "deleteFg"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val keepInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { onAction(PhotoAction.KEEP) },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(keepInteraction),
                interactionSource = keepInteraction,
                shape = actionShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = keepBg,
                    contentColor = keepFg
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = compactPadding
            ) {
                Text(
                    text = stringResource(R.string.float_keep),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
            }

            val moveInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { onAction(PhotoAction.MARK_MOVE) },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(moveInteraction),
                interactionSource = moveInteraction,
                shape = actionShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = moveBg,
                    contentColor = moveFg
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = compactPadding
            ) {
                Text(
                    text = stringResource(R.string.float_move),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
            }

            val nearbyInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = { onAction(PhotoAction.VIEW_NEARBY) },
                enabled = nearbyEnabled,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(nearbyInteraction),
                interactionSource = nearbyInteraction,
                shape = actionShape,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (nearbyEnabled) {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    }
                ),
                contentPadding = compactPadding
            ) {
                Text(
                    text = stringResource(R.string.float_nearby),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
            }

            val deleteInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { onAction(PhotoAction.MARK_DELETE) },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(deleteInteraction),
                interactionSource = deleteInteraction,
                shape = actionShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = deleteBg,
                    contentColor = deleteFg
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = compactPadding
            ) {
                Text(
                    text = stringResource(R.string.float_delete),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 底部柔和进度条与计数
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            AnimatedContent(
                targetState = currentIndex to totalCount,
                transitionSpec = {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                },
                label = "progressLabel"
            ) { (idx, total) ->
                Text(
                    text = stringResource(R.string.float_progress, idx + 1, total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
