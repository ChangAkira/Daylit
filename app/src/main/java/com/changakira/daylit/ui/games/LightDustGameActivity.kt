package com.changakira.daylit.ui.games

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.components.PaletteCard
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.ThemeState
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class LightOrb(
    val xFrac: Float,
    val yFrac: Float,
    val speedFrac: Float,
    val radiusDp: Float,
    val swayPhase: Float,
    val swayAmp: Float,
    val color: Color,
    val points: Int
)

private data class DustSpark(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val radius: Float,
    val color: Color,
    val life: Float
)

class LightDustGameActivity : ComponentActivity() {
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
                    LightDustGameScreen(onBack = { finish() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LightDustGameScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesRepository = remember { PreferencesRepository(context.applicationContext) }
    val bestScore by preferencesRepository.lightDustBestScore.collectAsState(initial = 0)

    val isDark = isSystemInDarkTheme()
    val paletteColors = remember(ThemeState.palette, isDark) {
        val base = if (isDark) ThemeState.palette.cardDarkColors else ThemeState.palette.cardLightColors
        (base + listOf(Color(0xFFF2C97D), Color(0xFF9AC5E8), Color(0xFFE7A9B8))).distinct()
    }
    val goldColor = Color(0xFFFFD166)

    var isEndless by remember { mutableStateOf(false) }
    var roundToken by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var caughtCount by remember { mutableIntStateOf(0) }
    var remainingSec by remember { mutableFloatStateOf(45f) }
    var isFinished by remember { mutableStateOf(false) }

    var paddleXFrac by remember { mutableFloatStateOf(0.5f) }
    var canvasWidthPx by remember { mutableFloatStateOf(1f) }
    var canvasHeightPx by remember { mutableFloatStateOf(1f) }

    val orbs = remember { mutableStateListOf<LightOrb>() }
    val sparks = remember { mutableStateListOf<DustSpark>() }

    fun restartRound() {
        orbs.clear()
        sparks.clear()
        score = 0
        caughtCount = 0
        remainingSec = 45f
        isFinished = false
        paddleXFrac = 0.5f
        roundToken++
    }

    LaunchedEffect(isFinished, score, isEndless) {
        if (isFinished && !isEndless && score > 0) {
            scope.launch { preferencesRepository.updateLightDustBestScore(score) }
        }
    }

    LaunchedEffect(roundToken, isEndless) {
        var lastNanos = 0L
        var spawnTimer = 0f
        var elapsed = 0f
        while (!isFinished) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = frameNanos
                elapsed += dt

                if (!isEndless) {
                    remainingSec = (remainingSec - dt).coerceAtLeast(0f)
                    if (remainingSec <= 0f) {
                        isFinished = true
                        return@withFrameNanos
                    }
                }

                // 生成莫奈光尘
                spawnTimer -= dt
                if (spawnTimer <= 0f) {
                    spawnTimer = Random.nextFloat() * 0.42f + 0.34f
                    val isGold = Random.nextFloat() < 0.16f
                    val orbColor = if (isGold) goldColor else paletteColors[Random.nextInt(paletteColors.size)]
                    orbs.add(
                        LightOrb(
                            xFrac = Random.nextFloat() * 0.84f + 0.08f,
                            yFrac = -0.04f,
                            speedFrac = if (isGold) Random.nextFloat() * 0.14f + 0.28f else Random.nextFloat() * 0.13f + 0.19f,
                            radiusDp = if (isGold) 13f else Random.nextFloat() * 6f + 10f,
                            swayPhase = Random.nextFloat() * (2f * PI.toFloat()),
                            swayAmp = Random.nextFloat() * 0.045f + 0.015f,
                            color = orbColor,
                            points = if (isGold) 3 else 1
                        )
                    )
                }

                val paddleYFrac = 0.86f
                val paddleHalfWFrac = 0.135f
                val w = canvasWidthPx.coerceAtLeast(1f)
                val h = canvasHeightPx.coerceAtLeast(1f)

                var i = orbs.lastIndex
                while (i >= 0) {
                    val orb = orbs[i]
                    val nextY = orb.yFrac + orb.speedFrac * dt
                    val drawXFrac = (orb.xFrac + sin(elapsed * 2.2f + orb.swayPhase) * orb.swayAmp).coerceIn(0.05f, 0.95f)
                    val hitPaddle = nextY in (paddleYFrac - 0.032f)..(paddleYFrac + 0.032f) &&
                        kotlin.math.abs(drawXFrac - paddleXFrac) <= paddleHalfWFrac + 0.035f
                    if (hitPaddle) {
                        score += orb.points
                        caughtCount++
                        val cx = drawXFrac * w
                        val cy = paddleYFrac * h
                        val sparkCount = if (orb.points > 1) 14 else 9
                        repeat(sparkCount) {
                            val angle = Random.nextFloat() * PI.toFloat() * 1.4f - PI.toFloat() * 1.2f
                            val speed = Random.nextFloat() * 190f + 70f
                            sparks.add(
                                DustSpark(
                                    x = cx,
                                    y = cy,
                                    vx = cos(angle) * speed,
                                    vy = sin(angle) * speed - 40f,
                                    radius = Random.nextFloat() * 5f + 2.5f,
                                    color = orb.color,
                                    life = 1f
                                )
                            )
                        }
                        orbs.removeAt(i)
                    } else if (nextY > 1.08f) {
                        orbs.removeAt(i)
                    } else {
                        orbs[i] = orb.copy(yFrac = nextY)
                    }
                    i--
                }

                var sIdx = sparks.lastIndex
                while (sIdx >= 0) {
                    val sp = sparks[sIdx]
                    val nextLife = sp.life - dt * 1.75f
                    if (nextLife <= 0f) {
                        sparks.removeAt(sIdx)
                    } else {
                        sparks[sIdx] = sp.copy(
                            x = sp.x + sp.vx * dt,
                            y = sp.y + sp.vy * dt,
                            vy = sp.vy - 25f * dt,
                            life = nextLife
                        )
                    }
                    sIdx--
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val rimColor = if (isDark) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.85f)

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.game_dust_title),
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
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 模式切换 + 实时分数 / 倒计时
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false, true).forEach { endlessOption ->
                        val selected = isEndless == endlessOption
                        Surface(
                            onClick = {
                                if (isEndless != endlessOption) {
                                    isEndless = endlessOption
                                    restartRound()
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
                                text = stringResource(
                                    if (endlessOption) R.string.game_dust_mode_endless
                                    else R.string.game_dust_mode_timed
                                ),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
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

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isEndless) {
                            stringResource(R.string.game_dust_score_only, score)
                        } else {
                            stringResource(R.string.game_dust_score_time, score, remainingSec.toInt())
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isEndless && bestScore > 0) {
                        Text(
                            text = stringResource(R.string.game_dust_best, maxOf(bestScore, score)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 莫奈光尘画布
            PaletteCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .onSizeChanged { sz ->
                            canvasWidthPx = sz.width.toFloat().coerceAtLeast(1f)
                            canvasHeightPx = sz.height.toFloat().coerceAtLeast(1f)
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaFrac = dragAmount / canvasWidthPx.coerceAtLeast(1f)
                                paddleXFrac = (paddleXFrac + deltaFrac).coerceIn(0.14f, 0.86f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val tNow = (45f - remainingSec).coerceAtLeast(0f)

                        // 光尘本体与柔光晕
                        for (orb in orbs) {
                            val drawXFrac = (orb.xFrac + sin(tNow * 2.2f + orb.swayPhase) * orb.swayAmp)
                                .coerceIn(0.05f, 0.95f)
                            val cx = drawXFrac * w
                            val cy = orb.yFrac * h
                            val rPx = orb.radiusDp.dp.toPx()

                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        orb.color.copy(alpha = 0.55f),
                                        orb.color.copy(alpha = 0.12f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, cy),
                                    radius = rPx * 2.4f
                                ),
                                radius = rPx * 2.4f,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = orb.color.copy(alpha = 0.92f),
                                radius = rPx,
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.55f),
                                radius = rPx * 0.36f,
                                center = Offset(cx - rPx * 0.25f, cy - rPx * 0.25f)
                            )
                        }

                        // 见光成尘散射粒子
                        for (sp in sparks) {
                            drawCircle(
                                color = sp.color.copy(alpha = (sp.life * 0.32f).coerceIn(0f, 1f)),
                                radius = sp.radius * 2f,
                                center = Offset(sp.x, sp.y)
                            )
                            drawCircle(
                                color = sp.color.copy(alpha = (sp.life * 0.88f).coerceIn(0f, 1f)),
                                radius = sp.radius,
                                center = Offset(sp.x, sp.y)
                            )
                        }

                        // 底部液态玻璃折光板
                        val paddleW = w * 0.27f
                        val paddleH = 16.dp.toPx()
                        val paddleLeft = paddleXFrac * w - paddleW / 2f
                        val paddleTop = h * 0.86f - paddleH / 2f
                        val corner = CornerRadius(paddleH / 2f, paddleH / 2f)

                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.32f),
                                    primaryColor.copy(alpha = 0.62f),
                                    primaryColor.copy(alpha = 0.32f)
                                ),
                                startX = paddleLeft,
                                endX = paddleLeft + paddleW
                            ),
                            topLeft = Offset(paddleLeft, paddleTop),
                            size = Size(paddleW, paddleH),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = rimColor,
                            topLeft = Offset(paddleLeft, paddleTop),
                            size = Size(paddleW, paddleH),
                            cornerRadius = corner,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }

                    if (isFinished) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            PaletteCard(
                                modifier = Modifier
                                    .fillMaxWidth(0.78f),
                                contentPadding = PaddingValues(20.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.game_dust_finished_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.game_dust_finished_summary, score, caughtCount),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { restartRound() },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(R.string.game_dust_play_again))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.game_dust_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
