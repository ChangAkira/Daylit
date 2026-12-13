package com.changakira.daylit.ui.games

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.components.DaylitBackdrop
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.gallery.GalleryBrowserActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/**
 * 纯函数华容道滑块拼图引擎（保证 100% 可解且初始不处于已完成状态）。
 * 约定：0..N-2 表示对应切片，N-1 表示空格。
 */
object SlidingPuzzleEngine {

    fun solvedBoard(gridSize: Int): List<Int> {
        require(gridSize >= 2) { "gridSize must be >= 2" }
        return List(gridSize * gridSize) { it }
    }

    fun isSolved(board: List<Int>): Boolean {
        for (i in board.indices) {
            if (board[i] != i) return false
        }
        return board.isNotEmpty()
    }

    fun canMove(board: List<Int>, gridSize: Int, index: Int): Boolean {
        val total = gridSize * gridSize
        if (board.size != total || index !in 0 until total) return false
        val blankValue = total - 1
        val blankIndex = board.indexOf(blankValue)
        if (blankIndex < 0 || blankIndex == index) return false
        val r1 = index / gridSize
        val c1 = index % gridSize
        val r2 = blankIndex / gridSize
        val c2 = blankIndex % gridSize
        return abs(r1 - r2) + abs(c1 - c2) == 1
    }

    fun moveTile(board: List<Int>, gridSize: Int, index: Int): List<Int>? {
        if (!canMove(board, gridSize, index)) return null
        val blankValue = gridSize * gridSize - 1
        val blankIndex = board.indexOf(blankValue)
        val next = board.toMutableList()
        next[blankIndex] = next[index]
        next[index] = blankValue
        return next
    }

    /**
     * 通过从完成态出发执行合法随机步来打乱，严格满足可解性奇偶不变量。
     */
    fun createSolvableBoard(gridSize: Int, random: Random = Random.Default): List<Int> {
        val total = gridSize * gridSize
        val blankValue = total - 1
        val board = MutableList(total) { it }
        var blankIndex = blankValue
        var lastBlankIndex = -1
        val steps = if (gridSize <= 3) 96 else 180

        repeat(steps) {
            val r = blankIndex / gridSize
            val c = blankIndex % gridSize
            val neighbors = buildList {
                if (r > 0) add((r - 1) * gridSize + c)
                if (r < gridSize - 1) add((r + 1) * gridSize + c)
                if (c > 0) add(r * gridSize + (c - 1))
                if (c < gridSize - 1) add(r * gridSize + (c + 1))
            }
            val candidates = neighbors.filter { it != lastBlankIndex }.ifEmpty { neighbors }
            val pick = candidates[random.nextInt(candidates.size)]
            board[blankIndex] = board[pick]
            board[pick] = blankValue
            lastBlankIndex = blankIndex
            blankIndex = pick
        }

        if (isSolved(board)) {
            // 极低概率回到完成态时，做两步合法移动保证未完成
            val swap1 = blankIndex - 1
            if (swap1 >= 0 && swap1 / gridSize == blankIndex / gridSize) {
                board[blankIndex] = board[swap1]
                board[swap1] = blankValue
            }
        }
        return board.toList()
    }

    /**
     * 标准 N-puzzle 逆序数可解性校验（用于单元测试与防御校验）。
     */
    fun isSolvable(board: List<Int>, gridSize: Int): Boolean {
        val total = gridSize * gridSize
        if (board.size != total) return false
        val blankValue = total - 1
        val tiles = board.filter { it != blankValue }
        if (tiles.size != total - 1) return false
        var inversions = 0
        for (i in tiles.indices) {
            for (j in i + 1 until tiles.size) {
                if (tiles[i] > tiles[j]) inversions++
            }
        }
        return if (gridSize % 2 == 1) {
            inversions % 2 == 0
        } else {
            val blankIndex = board.indexOf(blankValue)
            val blankRowFromBottom = gridSize - (blankIndex / gridSize)
            // 完成态空格在最后一行（fromBottom = 1, 奇数），逆序数 = 0（偶数）-> (inversions + blankRowFromBottom) 为奇数
            (inversions + blankRowFromBottom) % 2 == 1
        }
    }
}

private data class PuzzleArtwork(
    val photo: PhotoInfo,
    val fullImage: ImageBitmap,
    val tiles: List<ImageBitmap>
)

class PuzzleGameActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                DaylitBackdrop {
                    PuzzleGameScreen(onBack = { finish() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PuzzleGameScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferencesRepository = remember { PreferencesRepository(context.applicationContext) }
    val photoRepository = remember { PhotoRepository(context.applicationContext) }

    var likedPhotos by remember { mutableStateOf<List<PhotoInfo>>(emptyList()) }
    var isLoadingLikes by remember { mutableStateOf(true) }
    var currentPhotoIndex by remember { mutableIntStateOf(0) }
    var gridSize by remember { mutableIntStateOf(3) }
    var roundToken by remember { mutableIntStateOf(0) }

    var artwork by remember { mutableStateOf<PuzzleArtwork?>(null) }
    var isDecodingArtwork by remember { mutableStateOf(false) }
    var board by remember { mutableStateOf<List<Int>>(emptyList()) }
    var moves by remember { mutableIntStateOf(0) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var showPreview by remember { mutableStateOf(false) }

    val isSolved = remember(board) { board.isNotEmpty() && SlidingPuzzleEngine.isSolved(board) }

    // 仅从「喜欢」相册读取图片（自动过滤视频）
    LaunchedEffect(Unit) {
        isLoadingLikes = true
        val loaded = withContext(Dispatchers.IO) {
            val likedUris = preferencesRepository.likedPhotoUris.first()
            if (likedUris.isEmpty()) emptyList()
            else photoRepository.getPhotosByUris(likedUris).filter { !it.isVideo }.shuffled()
        }
        likedPhotos = loaded
        currentPhotoIndex = 0
        isLoadingLikes = false
    }

    val activePhoto = likedPhotos.getOrNull(currentPhotoIndex)

    LaunchedEffect(activePhoto?.uri, gridSize, roundToken) {
        val photo = activePhoto ?: run {
            artwork = null
            board = emptyList()
            return@LaunchedEffect
        }
        isDecodingArtwork = true
        showPreview = false
        val decoded = withContext(Dispatchers.IO) {
            decodeAndSlicePhoto(context, photo, gridSize)
        }
        artwork = decoded
        board = if (decoded != null) SlidingPuzzleEngine.createSolvableBoard(gridSize) else emptyList()
        moves = 0
        elapsedSec = 0
        isDecodingArtwork = false
    }

    LaunchedEffect(artwork, isSolved, roundToken) {
        if (artwork == null || isSolved) return@LaunchedEffect
        while (!isSolved) {
            delay(1000L)
            elapsedSec++
        }
    }

    val veilAlpha by animateFloatAsState(
        targetValue = if (isSolved || showPreview) 0f else 0.14f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "puzzleMonetVeil"
    )

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.game_puzzle_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isLoadingLikes) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp)
                }
                return@Column
            }

            if (likedPhotos.isEmpty()) {
                Spacer(modifier = Modifier.weight(1f))
                PaletteCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.game_puzzle_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.game_puzzle_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                context.startActivity(
                                    Intent(context, GalleryBrowserActivity::class.java)
                                        .putExtra(GalleryBrowserActivity.EXTRA_OPEN_ALBUM_LIST, true)
                                )
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.game_puzzle_go_gallery))
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                return@Column
            }

            // 难度切换 + 步数/计时
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 4).forEach { size ->
                        val selected = gridSize == size
                        Surface(
                            onClick = {
                                if (gridSize != size) {
                                    gridSize = size
                                    roundToken++
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                0.8.dp,
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Text(
                                text = "${size}×${size}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                val mm = elapsedSec / 60
                val ss = elapsedSec % 60
                Text(
                    text = stringResource(
                        R.string.game_puzzle_stats,
                        moves,
                        String.format(Locale.US, "%02d:%02d", mm, ss)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 正方形拼图盘
            PaletteCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                contentPadding = PaddingValues(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center
                ) {
                    val art = artwork
                    if (isDecodingArtwork || art == null) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp)
                    } else if (isSolved || showPreview) {
                        Image(
                            bitmap = art.fullImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val blankValue = gridSize * gridSize - 1
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (row in 0 until gridSize) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    for (col in 0 until gridSize) {
                                        val idx = row * gridSize + col
                                        val tileId = board.getOrNull(idx) ?: blankValue
                                        val isBlank = tileId == blankValue
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    if (isBlank) {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                                                    } else {
                                                        Color.Transparent
                                                    }
                                                )
                                                .then(
                                                    if (!isBlank) {
                                                        Modifier
                                                            .border(
                                                                0.5.dp,
                                                                Color.White.copy(alpha = 0.28f),
                                                                RoundedCornerShape(6.dp)
                                                            )
                                                            .clickable {
                                                                val moved = SlidingPuzzleEngine.moveTile(board, gridSize, idx)
                                                                if (moved != null) {
                                                                    board = moved
                                                                    moves++
                                                                }
                                                            }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                        ) {
                                            if (!isBlank) {
                                                art.tiles.getOrNull(tileId)?.let { bmp ->
                                                    Image(
                                                        bitmap = bmp,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                if (veilAlpha > 0.005f) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                MaterialTheme.colorScheme.primary.copy(alpha = veilAlpha)
                                                            )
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

            // 拼完「见光」展示照片信息
            AnimatedVisibility(
                visible = isSolved && artwork != null,
                enter = fadeIn(tween(320)),
                exit = fadeOut(tween(160))
            ) {
                val photo = artwork?.photo
                if (photo != null) {
                    val ts = if (photo.dateModified > 0L) photo.dateModified else photo.dateAdded
                    val dateText = remember(ts) {
                        if (ts > 0L) {
                            runCatching {
                                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ts))
                            }.getOrNull().orEmpty()
                        } else ""
                    }
                    PaletteCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.game_puzzle_solved_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = listOfNotNull(
                                    photo.albumName.takeIf { it.isNotBlank() },
                                    dateText.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 底部控制按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showPreview = !showPreview },
                    enabled = artwork != null && !isSolved,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (showPreview) R.string.game_puzzle_hide_preview
                            else R.string.game_puzzle_preview
                        ),
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = { roundToken++ },
                    enabled = artwork != null,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.game_puzzle_restart), maxLines = 1)
                }
                Button(
                    onClick = {
                        if (likedPhotos.size > 1) {
                            currentPhotoIndex = (currentPhotoIndex + 1) % likedPhotos.size
                        } else {
                            roundToken++
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.game_puzzle_next), maxLines = 1)
                }
            }
        }
    }
}

private fun decodeAndSlicePhoto(
    context: Context,
    photo: PhotoInfo,
    gridSize: Int
): PuzzleArtwork? {
    val uri = runCatching { Uri.parse(photo.uri) }.getOrNull() ?: return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val targetPx = 900
        var sample = 1
        while (rawW / (sample * 2) >= targetPx && rawH / (sample * 2) >= targetPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val rotation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)

        val oriented = if (rotation != 0f) {
            val matrix = Matrix().apply { postRotate(rotation) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val side = min(oriented.width, oriented.height)
        val xOff = (oriented.width - side) / 2
        val yOff = (oriented.height - side) / 2
        val square = Bitmap.createBitmap(oriented, xOff, yOff, side, side)
        if (square !== oriented) oriented.recycle()

        val tileSize = (side / gridSize).coerceAtLeast(1)
        val tiles = ArrayList<ImageBitmap>(gridSize * gridSize)
        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val tileBmp = Bitmap.createBitmap(
                    square,
                    c * tileSize,
                    r * tileSize,
                    tileSize,
                    tileSize
                )
                tiles.add(tileBmp.asImageBitmap())
            }
        }
        PuzzleArtwork(
            photo = photo,
            fullImage = square.asImageBitmap(),
            tiles = tiles
        )
    }.getOrNull()
}
