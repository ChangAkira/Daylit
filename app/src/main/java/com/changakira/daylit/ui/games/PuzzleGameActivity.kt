package com.changakira.daylit.ui.games

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.media.ExifInterface
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.gallery.GalleryBrowserActivity
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/**
 * 拼图玩法：
 * - [SWAP] 普通拼图（无空格，点选任意两块直接互换位置，轻松休闲）
 * - [SLIDING] 华容道滑块（右下角留空，点选相邻拼块滑入空位，更具挑战）
 */
enum class PuzzleMode {
    SWAP,
    SLIDING
}

/**
 * 普通拼图（自由互换）纯引擎：完整显示全部拼块，任意两块互换，保证初始未完成。
 */
object SwapPuzzleEngine {

    fun isSolved(board: List<Int>): Boolean {
        if (board.isEmpty()) return false
        for (i in board.indices) {
            if (board[i] != i) return false
        }
        return true
    }

    fun swapTiles(board: List<Int>, firstIndex: Int, secondIndex: Int): List<Int>? {
        if (firstIndex !in board.indices || secondIndex !in board.indices) return null
        if (firstIndex == secondIndex) return null
        val next = board.toMutableList()
        val tmp = next[firstIndex]
        next[firstIndex] = next[secondIndex]
        next[secondIndex] = tmp
        return next
    }

    fun createShuffledBoard(gridSize: Int, random: Random = Random.Default): List<Int> {
        val total = gridSize * gridSize
        if (total <= 1) return List(total.coerceAtLeast(0)) { it }
        val board = MutableList(total) { it }
        for (attempt in 0 until 8) {
            for (i in total - 1 downTo 1) {
                val j = random.nextInt(i + 1)
                val tmp = board[i]
                board[i] = board[j]
                board[j] = tmp
            }
            val misplaced = board.indices.count { board[it] != it }
            if (!isSolved(board) && misplaced >= (total + 1) / 2) {
                return board.toList()
            }
        }
        if (isSolved(board)) {
            val tmp = board[0]
            board[0] = board[total - 1]
            board[total - 1] = tmp
        }
        return board.toList()
    }
}

/**
 * 华容道滑块拼图纯引擎（无 Android 依赖，便于单元测试验证可解性不变量）。
 */
object SlidingPuzzleEngine {

    fun solvedBoard(gridSize: Int): List<Int> = List(gridSize * gridSize) { it }

    fun isSolved(board: List<Int>): Boolean {
        if (board.isEmpty()) return false
        for (i in board.indices) {
            if (board[i] != i) return false
        }
        return true
    }

    fun canMove(board: List<Int>, gridSize: Int, index: Int): Boolean {
        if (index !in board.indices) return false
        val blankValue = gridSize * gridSize - 1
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
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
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
    val scope = rememberCoroutineScope()
    val preferencesRepository = remember { PreferencesRepository(context.applicationContext) }
    val photoRepository = remember { PhotoRepository(context.applicationContext) }

    var likedPhotos by remember { mutableStateOf<List<PhotoInfo>>(emptyList()) }
    var isLoadingLikes by remember { mutableStateOf(true) }
    var currentPhotoIndex by remember { mutableIntStateOf(0) }
    var puzzleMode by remember { mutableStateOf(PuzzleMode.SWAP) }
    var gridSize by remember { mutableIntStateOf(3) }
    var roundToken by remember { mutableIntStateOf(0) }

    var artwork by remember { mutableStateOf<PuzzleArtwork?>(null) }
    var isDecodingArtwork by remember { mutableStateOf(false) }
    var board by remember { mutableStateOf<List<Int>>(emptyList()) }
    var selectedSwapIndex by remember { mutableStateOf<Int?>(null) }
    var moves by remember { mutableIntStateOf(0) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var showPreview by remember { mutableStateOf(false) }

    val isSolved = remember(board, puzzleMode) {
        board.isNotEmpty() && when (puzzleMode) {
            PuzzleMode.SWAP -> SwapPuzzleEngine.isSolved(board)
            PuzzleMode.SLIDING -> SlidingPuzzleEngine.isSolved(board)
        }
    }

    val activePhoto = likedPhotos.getOrNull(currentPhotoIndex)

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

    LaunchedEffect(activePhoto?.uri, gridSize, puzzleMode, roundToken) {
        val photo = activePhoto ?: run {
            artwork = null
            board = emptyList()
            selectedSwapIndex = null
            return@LaunchedEffect
        }
        isDecodingArtwork = true
        showPreview = false
        selectedSwapIndex = null
        val decoded = withContext(Dispatchers.IO) {
            decodeAndSlicePhoto(context, photo, gridSize)
        }
        artwork = decoded
        board = if (decoded != null) {
            when (puzzleMode) {
                PuzzleMode.SWAP -> SwapPuzzleEngine.createShuffledBoard(gridSize)
                PuzzleMode.SLIDING -> SlidingPuzzleEngine.createSolvableBoard(gridSize)
            }
        } else {
            emptyList()
        }
        moves = 0
        elapsedSec = 0
        isDecodingArtwork = false
    }

    LaunchedEffect(artwork, isSolved, roundToken, puzzleMode, gridSize) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            textAlign = TextAlign.Center,
                            lineHeight = 20.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                context.startActivity(
                                    GalleryBrowserActivity.createAlbumListIntent(context)
                                )
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.game_puzzle_go_gallery))
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1.2f))
                return@Column
            }

            // 顶部玩法切换（普通拼图 / 华容道）与网格尺寸（3×3 / 4×4）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PuzzleOptionChip(
                        label = stringResource(R.string.game_puzzle_mode_swap),
                        selected = puzzleMode == PuzzleMode.SWAP,
                        onClick = {
                            if (puzzleMode != PuzzleMode.SWAP) {
                                puzzleMode = PuzzleMode.SWAP
                                roundToken++
                            }
                        }
                    )
                    PuzzleOptionChip(
                        label = stringResource(R.string.game_puzzle_mode_sliding),
                        selected = puzzleMode == PuzzleMode.SLIDING,
                        onClick = {
                            if (puzzleMode != PuzzleMode.SLIDING) {
                                puzzleMode = PuzzleMode.SLIDING
                                roundToken++
                            }
                        }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 4).forEach { size ->
                        PuzzleOptionChip(
                            label = "${size}×${size}",
                            selected = gridSize == size,
                            onClick = {
                                if (gridSize != size) {
                                    gridSize = size
                                    roundToken++
                                }
                            }
                        )
                    }
                }
            }

            // 玩法提示与步数计时
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (puzzleMode == PuzzleMode.SWAP) R.string.game_puzzle_hint_swap
                        else R.string.game_puzzle_hint_sliding
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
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
                                        val isBlank = puzzleMode == PuzzleMode.SLIDING && tileId == blankValue
                                        val isSelectedSwap = puzzleMode == PuzzleMode.SWAP && selectedSwapIndex == idx
                                        val tileShape = RoundedCornerShape(6.dp)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .clip(tileShape)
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
                                                                width = if (isSelectedSwap) 2.5.dp else 0.5.dp,
                                                                color = if (isSelectedSwap) {
                                                                    MaterialTheme.colorScheme.primary
                                                                } else {
                                                                    Color.White.copy(alpha = 0.28f)
                                                                },
                                                                shape = tileShape
                                                            )
                                                            .clickable {
                                                                if (puzzleMode == PuzzleMode.SWAP) {
                                                                    val picked = selectedSwapIndex
                                                                    if (picked == null) {
                                                                        selectedSwapIndex = idx
                                                                    } else if (picked == idx) {
                                                                        selectedSwapIndex = null
                                                                    } else {
                                                                        val swapped = SwapPuzzleEngine.swapTiles(board, picked, idx)
                                                                        if (swapped != null) {
                                                                            board = swapped
                                                                            moves++
                                                                        }
                                                                        selectedSwapIndex = null
                                                                    }
                                                                } else {
                                                                    val moved = SlidingPuzzleEngine.moveTile(board, gridSize, idx)
                                                                    if (moved != null) {
                                                                        board = moved
                                                                        moves++
                                                                    }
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
                                                if (isSelectedSwap) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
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

@Composable
private fun PuzzleOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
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
            text = label,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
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
