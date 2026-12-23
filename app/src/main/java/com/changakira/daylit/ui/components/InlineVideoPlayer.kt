package com.changakira.daylit.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Dimension
import coil.size.Size as CoilSize
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.session.SessionPreloader
import kotlinx.coroutines.delay

@Composable
fun InlineVideoPlayer(
    uriString: String,
    isActive: Boolean,
    initialDurationMs: Long = 0L,
    autoPlay: Boolean = false,
    showControls: Boolean = true,
    modifier: Modifier = Modifier,
    onTapSurface: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var isPlaying by remember(uriString) { mutableStateOf(false) }
    var pendingPlay by remember(uriString) { mutableStateOf(autoPlay && isActive) }
    var isMuted by remember(uriString) { mutableStateOf(false) }
    var isPrepared by remember(uriString) { mutableStateOf(false) }
    var hasRenderedVideoFrame by remember(uriString) { mutableStateOf(false) }
    var hasSeekedFrame by remember(uriString) { mutableStateOf(false) }
    var durationMs by remember(uriString) { mutableLongStateOf(initialDurationMs.coerceAtLeast(0L)) }
    var positionMs by remember(uriString) { mutableLongStateOf(0L) }
    var isSeeking by remember(uriString) { mutableStateOf(false) }
    var seekFraction by remember(uriString) { mutableFloatStateOf(0f) }
    var videoWidth by remember(uriString) { mutableIntStateOf(0) }
    var videoHeight by remember(uriString) { mutableIntStateOf(0) }

    val latestIsActive by rememberUpdatedState(isActive)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestHasSeeked by rememberUpdatedState(hasSeekedFrame)

    // 与 SessionPreloader 完全对齐的解码宽度与第一帧（0ms）参数，命中预热缓存即可零延迟直出首帧
    val targetDecodeWidthPx = remember { SessionPreloader.photoViewportWidthPx() }
    val firstFrameRequest = remember(uriString, context, targetDecodeWidthPx) {
        ImageRequest.Builder(context)
            .data(Uri.parse(uriString))
            .videoFrameMillis(0L)
            .size(CoilSize(Dimension.Pixels(targetDecodeWidthPx), Dimension.Undefined))
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    val playerHolder = remember(uriString) {
        object {
            var player: MediaPlayer? = null
            var surface: Surface? = null
        }
    }

    fun seekPlayerToFirstFrame(mp: MediaPlayer) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(0L, MediaPlayer.SEEK_CLOSEST)
            } else {
                mp.seekTo(1)
            }
        }
    }

    fun togglePlayPause() {
        val mp = playerHolder.player
        if (mp != null && isPrepared) {
            runCatching {
                if (mp.isPlaying) {
                    mp.pause()
                    isPlaying = false
                    pendingPlay = false
                } else {
                    mp.start()
                    isPlaying = true
                    pendingPlay = false
                }
            }
        } else {
            pendingPlay = !pendingPlay
        }
    }

    fun applyFitCenterTransform(view: TextureView, vw: Int, vh: Int) {
        if (vw <= 0 || vh <= 0 || view.width <= 0 || view.height <= 0) return
        val viewRatio = view.width.toFloat() / view.height.toFloat()
        val videoRatio = vw.toFloat() / vh.toFloat()
        var scaleX = 1f
        var scaleY = 1f
        if (videoRatio > viewRatio) {
            scaleY = viewRatio / videoRatio
        } else {
            scaleX = videoRatio / viewRatio
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, view.width / 2f, view.height / 2f)
        view.setTransform(matrix)
    }

    fun releasePlayer() {
        runCatching {
            playerHolder.player?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        playerHolder.player = null
        runCatching { playerHolder.surface?.release() }
        playerHolder.surface = null
        isPlaying = false
        pendingPlay = false
        isPrepared = false
        hasRenderedVideoFrame = false
    }

    LaunchedEffect(isActive, isPrepared) {
        if (!isActive) {
            pendingPlay = false
            runCatching {
                val mp = playerHolder.player
                if (mp != null && mp.isPlaying) {
                    mp.pause()
                    isPlaying = false
                }
            }
        } else if (autoPlay && isPrepared && !isPlaying) {
            runCatching {
                val mp = playerHolder.player
                if (mp != null && !mp.isPlaying) {
                    mp.start()
                    isPlaying = true
                    pendingPlay = false
                }
            }
        }
    }

    LaunchedEffect(isPlaying, isPrepared, isSeeking) {
        while (isPlaying && isPrepared) {
            if (!isSeeking) {
                val cur = runCatching { playerHolder.player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                positionMs = cur
            }
            delay(200L)
        }
    }

    DisposableEffect(uriString) {
        onDispose { releasePlayer() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (onTapSurface != null) {
                    onTapSurface()
                } else {
                    togglePlayPause()
                }
            }
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (hasRenderedVideoFrame) 1f else 0f),
            factory = { ctx ->
                TextureView(ctx).apply {
                    val textureView = this
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            val surface = Surface(st)
                            playerHolder.surface = surface
                            runCatching {
                                val mp = MediaPlayer().apply {
                                    setDataSource(ctx, Uri.parse(uriString))
                                    setSurface(surface)
                                    isLooping = true
                                    setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        videoWidth = vw
                                        videoHeight = vh
                                        post { applyFitCenterTransform(textureView, vw, vh) }
                                    }
                                    setOnPreparedListener { readyPlayer ->
                                        isPrepared = true
                                        val d = readyPlayer.duration.toLong()
                                        if (d > 0L) durationMs = d
                                        val vw = readyPlayer.videoWidth
                                        val vh = readyPlayer.videoHeight
                                        if (vw > 0 && vh > 0) {
                                            videoWidth = vw
                                            videoHeight = vh
                                            post { applyFitCenterTransform(textureView, vw, vh) }
                                        }
                                        if ((autoPlay || pendingPlay) && latestIsActive) {
                                            pendingPlay = false
                                            readyPlayer.start()
                                            isPlaying = true
                                        } else {
                                            seekPlayerToFirstFrame(readyPlayer)
                                        }
                                    }
                                    prepareAsync()
                                }
                                playerHolder.player = mp
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            applyFitCenterTransform(this@apply, videoWidth, videoHeight)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            releasePlayer()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                            if (latestIsPlaying || latestHasSeeked) {
                                hasRenderedVideoFrame = true
                            }
                        }
                    }
                }
            },
            update = { view -> applyFitCenterTransform(view, videoWidth, videoHeight) }
        )

        // 视频预览第一帧封面层：在未开始播放或解码器首帧尚未渲染到 Surface 前始终展示清晰第一帧画面
        if (!hasRenderedVideoFrame) {
            AsyncImage(
                model = firstFrameRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        if (!isPlaying) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
                    .clip(CircleShape)
                    .clickable { togglePlayPause() },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.48f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_video_play),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        if (showControls && (isPrepared || durationMs > 0L)) {
            val total = durationMs.coerceAtLeast(1L)
            val progress = if (isSeeking) seekFraction else (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.48f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(if (isPlaying) R.drawable.ic_video_pause else R.drawable.ic_video_play),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = PhotoInfo.formatDuration(if (isSeeking) (seekFraction * total).toLong() else positionMs),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp
                    )
                    Slider(
                        value = progress,
                        enabled = isPrepared,
                        onValueChange = { frac ->
                            isSeeking = true
                            seekFraction = frac
                        },
                        onValueChangeFinished = {
                            val targetMs = (seekFraction * total).toInt()
                            hasSeekedFrame = true
                            runCatching {
                                val mp = playerHolder.player
                                if (mp != null) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        mp.seekTo(targetMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                                    } else {
                                        mp.seekTo(targetMs)
                                    }
                                }
                            }
                            positionMs = targetMs.toLong()
                            isSeeking = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                        )
                    )
                    Text(
                        text = PhotoInfo.formatDuration(durationMs),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable {
                                val nextMuted = !isMuted
                                isMuted = nextMuted
                                val vol = if (nextMuted) 0f else 1f
                                runCatching { playerHolder.player?.setVolume(vol, vol) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoDurationBadge(
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = Color.Black.copy(alpha = 0.56f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_video_play),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(10.dp)
            )
            Text(
                text = PhotoInfo.formatDuration(durationMs),
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 12.sp
            )
        }
    }
}
