package com.changakira.daylit.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.OcrDetectedLine
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * 原位 OCR 逐字符锚点（`lineIndex` 为阅读序行号，`charIndex` 为行内 UTF-16 字符下标 `0 .. text.length - 1`）。
 */
data class OcrCharAnchor(
    val lineIndex: Int,
    val charIndex: Int
) : Comparable<OcrCharAnchor> {
    override fun compareTo(other: OcrCharAnchor): Int {
        val lc = lineIndex.compareTo(other.lineIndex)
        return if (lc != 0) lc else charIndex.compareTo(other.charIndex)
    }
}

/**
 * 原位 OCR 选区区间（包含两端点字符，自动按阅读序归一化）。
 */
data class OcrTextSelection(
    val anchor: OcrCharAnchor,
    val focus: OcrCharAnchor
) {
    val normalized: Pair<OcrCharAnchor, OcrCharAnchor>
        get() = if (anchor <= focus) anchor to focus else focus to anchor
}

@Stable
class InPlaceOcrSessionState(
    val photoUri: String
) {
    var lines by mutableStateOf<List<OcrDetectedLine>>(emptyList())
        internal set
    var isLoading by mutableStateOf(false)
        internal set
    var imageAspectRatio by mutableFloatStateOf(0f)
        internal set
    var selection by mutableStateOf<OcrTextSelection?>(null)
    private var rescanNonce by mutableIntStateOf(0)
        internal set

    val fullText: String
        get() = lines.joinToString("\n") { it.text }

    val selectedText: String
        get() {
            val sel = selection ?: return ""
            return extractSelectedOcrText(lines, sel)
        }

    val isAllSelected: Boolean
        get() {
            val all = buildSelectAllOcrSelection(lines) ?: return false
            val cur = selection ?: return false
            return cur.normalized == all.normalized
        }

    fun selectAll() {
        selection = buildSelectAllOcrSelection(lines)
    }

    fun clearSelection() {
        selection = null
    }

    fun requestRescan() {
        selection = null
        rescanNonce++
    }

    internal val currentNonce: Int
        get() = rescanNonce
}

@Composable
fun rememberInPlaceOcrSession(
    photo: PhotoInfo?,
    active: Boolean,
    mediaOcrRepository: MediaOcrRepository
): InPlaceOcrSessionState {
    val uriKey = photo?.uri.orEmpty()
    val state = remember(uriKey) {
        InPlaceOcrSessionState(photoUri = uriKey).apply {
            if (photo != null && photo.width > 0 && photo.height > 0) {
                imageAspectRatio = photo.width.toFloat() / photo.height.toFloat()
            }
        }
    }

    LaunchedEffect(uriKey, active, state.currentNonce) {
        if (!active || photo == null) {
            state.selection = null
            return@LaunchedEffect
        }
        state.isLoading = true
        val force = state.currentNonce > 0
        val visual = runCatching {
            mediaOcrRepository.recognizeVisualAndIndex(photo, forceRefresh = force)
        }.getOrNull()
        if (visual != null) {
            state.lines = visual.lines
            if (visual.aspectRatio > 0f) {
                state.imageAspectRatio = visual.aspectRatio
            }
        } else {
            state.lines = emptyList()
        }
        state.isLoading = false
    }

    return state
}

/**
 * 系统相册式「原位 OCR 镂空高亮与逐字拖选」画布层。
 *
 * - 当 [fitAspectRatio] 为 `null` 时，假定宿主容器本身与渲染后的图片等宽等高（如弹窗页 `FillWidth` 图片包裹盒）；
 * - 当 [fitAspectRatio] `> 0f` 时，自动按 `ContentScale.Fit` 计算图片在容器内的居中贴合矩形（如内置相册大图查看页与视频帧）；
 * - 放置在与图片相同的缩放/平移/滚动变换容器内，双指缩放与长图上下滚动时，所有文字镂空窗与水滴游标均 1:1 像素级同步跟随。
 */
@Composable
fun InPlaceOcrCanvasOverlay(
    state: InPlaceOcrSessionState,
    currentZoomScale: Float = 1f,
    fitAspectRatio: Float? = null,
    allowVerticalScrollPassthrough: Boolean = false,
    onExitOcrMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val latestLines by rememberUpdatedState(state.lines)
    val latestIsLoading by rememberUpdatedState(state.isLoading)
    val latestZoom by rememberUpdatedState(currentZoomScale.coerceAtLeast(1f))
    val latestFitAspect by rememberUpdatedState(fitAspectRatio)
    val latestAllowVerticalScroll by rememberUpdatedState(allowVerticalScrollPassthrough)
    val latestOnExit by rememberUpdatedState(onExitOcrMode)

    val scanTransition = rememberInfiniteTransition(label = "inPlaceOcrScan")
    val scanBandFrac by scanTransition.animateFloat(
        initialValue = -0.15f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inPlaceOcrScanBand"
    )

    Canvas(
        modifier = modifier
            .pointerInput(state.photoUri) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // 双指缩放交给父级手势处理
                    val canvasW = size.width.toFloat()
                    val canvasH = size.height.toFloat()
                    if (canvasW <= 2f || canvasH <= 2f) return@awaitEachGesture

                    val imgRect = resolveRenderedImageRect(
                        canvasWidth = canvasW,
                        canvasHeight = canvasH,
                        fitAspectRatio = latestFitAspect
                    )
                    if (imgRect.width <= 2f || imgRect.height <= 2f) return@awaitEachGesture

                    val invZoom = 1f / latestZoom
                    val touchSlop = viewConfiguration.touchSlop * invZoom
                    val handleGrabRadiusPx = 28.dp.toPx() * invZoom
                    val hitPadXFrac = (6.dp.toPx() * invZoom) / imgRect.width
                    val hitPadYFrac = (5.dp.toPx() * invZoom) / imgRect.height

                    val linesSnapshot = latestLines
                    val downPos = down.position
                    val downNormX = (downPos.x - imgRect.left) / imgRect.width
                    val downNormY = (downPos.y - imgRect.top) / imgRect.height

                    // 1. 检查是否直接按在现有选区的起止水滴手柄上
                    val curSel = state.selection
                    var draggingHandleFixedAnchor: OcrCharAnchor? = null
                    if (!latestIsLoading && curSel != null && linesSnapshot.isNotEmpty()) {
                        val (s, e) = curSel.normalized
                        val handles = computeSelectionHandleCenters(
                            lines = linesSnapshot,
                            start = s,
                            end = e,
                            imgRect = imgRect,
                            handleRadiusPx = 6.5.dp.toPx() * invZoom
                        )
                        if (handles != null) {
                            val dStart = (downPos - handles.first).getDistance()
                            val dEnd = (downPos - handles.second).getDistance()
                            if (dStart <= handleGrabRadiusPx || dEnd <= handleGrabRadiusPx) {
                                draggingHandleFixedAnchor = if (dStart <= dEnd) e else s
                                down.consume()
                            }
                        }
                    }

                    if (draggingHandleFixedAnchor != null) {
                        val fixed = draggingHandleFixedAnchor
                        var hadMultiTouch = false
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                hadMultiTouch = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed) {
                                val nx = ((change.position.x - imgRect.left) / imgRect.width).coerceIn(0f, 1f)
                                val ny = ((change.position.y - imgRect.top) / imgRect.height).coerceIn(0f, 1f)
                                val moving = findNearestOcrCharAnchor(
                                    lines = linesSnapshot,
                                    normX = nx,
                                    normY = ny,
                                    padYFrac = hitPadYFrac
                                )
                                if (moving != null) {
                                    state.selection = OcrTextSelection(anchor = fixed, focus = moving)
                                }
                                if (change.positionChanged()) change.consume()
                            } else {
                                change.consume()
                            }
                        } while (!hadMultiTouch && event.changes.any { it.pressed })
                        return@awaitEachGesture
                    }

                    // 2. 检查落点是否命中某行文字
                    val tappedLineIdx = if (!latestIsLoading && linesSnapshot.isNotEmpty()) {
                        findTappedOcrLineIndex(
                            lines = linesSnapshot,
                            normX = downNormX,
                            normY = downNormY,
                            padXFrac = hitPadXFrac,
                            padYFrac = hitPadYFrac
                        )
                    } else {
                        -1
                    }

                    val downAnchor = if (tappedLineIdx >= 0) {
                        val line = linesSnapshot[tappedLineIdx]
                        OcrCharAnchor(
                            lineIndex = tappedLineIdx,
                            charIndex = line.nearestCharIndex(downNormX, downNormY)
                        )
                    } else {
                        null
                    }

                    // 在非长图（无需竖向滚动穿透）且直接按在文字行上时，立即消费按下事件以阻止外层翻页/下拉抢占
                    if (downAnchor != null && !latestAllowVerticalScroll) {
                        down.consume()
                    }

                    val downTimeMs = down.uptimeMillis
                    var maxDrift = 0f
                    var hadMultiTouch = false
                    var dragSelectionActive = false
                    var yieldedToScroll = false

                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            hadMultiTouch = true
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dx = change.position.x - downPos.x
                        val dy = change.position.y - downPos.y
                        val dist = hypot(dx, dy)
                        if (dist > maxDrift) maxDrift = dist

                        if (!yieldedToScroll && downAnchor != null && change.pressed) {
                            if (!dragSelectionActive && dist > touchSlop * 0.72f) {
                                val heldMs = change.uptimeMillis - downTimeMs
                                val isMostlyVerticalQuickFlick = latestAllowVerticalScroll &&
                                    heldMs < 105L &&
                                    abs(dy) > abs(dx) * 1.25f
                                if (isMostlyVerticalQuickFlick) {
                                    yieldedToScroll = true
                                } else {
                                    dragSelectionActive = true
                                }
                            }
                            if (dragSelectionActive) {
                                val nx = ((change.position.x - imgRect.left) / imgRect.width).coerceIn(0f, 1f)
                                val ny = ((change.position.y - imgRect.top) / imgRect.height).coerceIn(0f, 1f)
                                val focus = findNearestOcrCharAnchor(
                                    lines = linesSnapshot,
                                    normX = nx,
                                    normY = ny,
                                    padYFrac = hitPadYFrac
                                )
                                if (focus != null) {
                                    state.selection = OcrTextSelection(anchor = downAnchor, focus = focus)
                                }
                                if (change.positionChanged()) change.consume()
                            }
                        }
                        if (!change.pressed && (dragSelectionActive || downAnchor != null) && !yieldedToScroll) {
                            change.consume()
                        }
                    } while (!hadMultiTouch && event.changes.any { it.pressed })

                    if (hadMultiTouch || yieldedToScroll || dragSelectionActive) {
                        return@awaitEachGesture
                    }

                    // 3. 轻点处理：点文字行即整行选中（带两端水滴手柄可微调）；点空白处先清选区、再点退出原位识图
                    if (maxDrift <= touchSlop * 1.25f) {
                        if (tappedLineIdx >= 0) {
                            val line = linesSnapshot[tappedLineIdx]
                            if (line.text.isNotEmpty()) {
                                val fullLineSel = OcrTextSelection(
                                    anchor = OcrCharAnchor(tappedLineIdx, 0),
                                    focus = OcrCharAnchor(tappedLineIdx, line.text.length - 1)
                                )
                                state.selection = if (state.selection?.normalized == fullLineSel.normalized) {
                                    // 再次轻点已整行选中的行 -> 精准缩窄到所点单字附近，方便拖动手柄
                                    val cIdx = line.nearestCharIndex(downNormX, downNormY)
                                    OcrTextSelection(
                                        anchor = OcrCharAnchor(tappedLineIdx, cIdx),
                                        focus = OcrCharAnchor(tappedLineIdx, cIdx)
                                    )
                                } else {
                                    fullLineSel
                                }
                            }
                        } else {
                            if (state.selection != null) {
                                state.clearSelection()
                            } else {
                                latestOnExit()
                            }
                        }
                    }
                }
            }
    ) {
        val canvasW = size.width
        val canvasH = size.height
        if (canvasW <= 2f || canvasH <= 2f) return@Canvas

        val imgRect = resolveRenderedImageRect(
            canvasWidth = canvasW,
            canvasHeight = canvasH,
            fitAspectRatio = fitAspectRatio
        )
        val invZoom = 1f / currentZoomScale.coerceAtLeast(1f)

        if (state.isLoading) {
            // 原位轻量流光扫描态：不遮挡图片阅读
            drawRect(color = Color.Black.copy(alpha = 0.16f))
            val bandCenterY = imgRect.top + imgRect.height * scanBandFrac
            val halfBand = (imgRect.height * 0.14f).coerceIn(28.dp.toPx(), 96.dp.toPx())
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        primaryColor.copy(alpha = 0.26f),
                        Color.White.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    startY = bandCenterY - halfBand,
                    endY = bandCenterY + halfBand
                ),
                topLeft = Offset(imgRect.left, (bandCenterY - halfBand).coerceAtLeast(imgRect.top)),
                size = Size(imgRect.width, (halfBand * 2f).coerceAtMost(imgRect.height))
            )
            return@Canvas
        }

        val detected = state.lines
        if (detected.isEmpty()) {
            drawRect(color = Color.Black.copy(alpha = 0.24f))
            return@Canvas
        }

        val padX = 3.2.dp.toPx() * invZoom
        val padY = 2.2.dp.toPx() * invZoom
        val cornerPx = 5.dp.toPx() * invZoom
        val cornerRadius = CornerRadius(cornerPx, cornerPx)

        // 1. 压暗非文字背景，同时精确镂空所有识别出的文字行，让原图清晰像素原位亮起
        val fullScrimPath = Path().apply {
            addRect(Rect(0f, 0f, canvasW, canvasH))
        }
        val cutoutsPath = Path()
        for (line in detected) {
            val l = (imgRect.left + line.leftFrac * imgRect.width - padX).coerceAtLeast(imgRect.left)
            val t = (imgRect.top + line.topFrac * imgRect.height - padY).coerceAtLeast(imgRect.top)
            val r = (imgRect.left + line.rightFrac * imgRect.width + padX).coerceAtMost(imgRect.right)
            val b = (imgRect.top + line.bottomFrac * imgRect.height + padY).coerceAtMost(imgRect.bottom)
            if (r > l + 1f && b > t + 1f) {
                cutoutsPath.addRoundRect(RoundRect(Rect(l, t, r, b), cornerRadius))
            }
        }
        val diffPath = Path().apply {
            op(fullScrimPath, cutoutsPath, PathOperation.Difference)
        }
        drawPath(
            path = diffPath,
            color = Color.Black.copy(alpha = 0.43f)
        )

        // 为每个镂空文字窗描一圈柔和细白边，深底白字与浅底黑字均清晰可辨
        val frameStroke = Stroke(width = 0.85.dp.toPx() * invZoom)
        for (line in detected) {
            val l = (imgRect.left + line.leftFrac * imgRect.width - padX).coerceAtLeast(imgRect.left)
            val t = (imgRect.top + line.topFrac * imgRect.height - padY).coerceAtLeast(imgRect.top)
            val r = (imgRect.left + line.rightFrac * imgRect.width + padX).coerceAtMost(imgRect.right)
            val b = (imgRect.top + line.bottomFrac * imgRect.height + padY).coerceAtMost(imgRect.bottom)
            if (r > l + 1f && b > t + 1f) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.44f),
                    topLeft = Offset(l, t),
                    size = Size(r - l, b - t),
                    cornerRadius = cornerRadius,
                    style = frameStroke
                )
            }
        }

        // 2. 绘制当前已选字符区间高亮与起止可拖拽水滴游标
        val activeSel = state.selection
        if (activeSel != null) {
            val (s, e) = activeSel.normalized
            val selPadX = 1.6.dp.toPx() * invZoom
            val selPadY = 1.4.dp.toPx() * invZoom
            val selCornerPx = 4.dp.toPx() * invZoom
            val selCorner = CornerRadius(selCornerPx, selCornerPx)
            val selStroke = Stroke(width = 1.25.dp.toPx() * invZoom)

            for (lineIdx in s.lineIndex..e.lineIndex) {
                val line = detected.getOrNull(lineIdx) ?: continue
                if (line.text.isEmpty()) continue
                val c0 = if (lineIdx == s.lineIndex) s.charIndex else 0
                val c1 = if (lineIdx == e.lineIndex) e.charIndex + 1 else line.text.length
                val sub = line.subRangeRect(c0, c1)
                val l = imgRect.left + sub.left * imgRect.width - selPadX
                val t = imgRect.top + sub.top * imgRect.height - selPadY
                val r = imgRect.left + sub.right * imgRect.width + selPadX
                val b = imgRect.top + sub.bottom * imgRect.height + selPadY
                if (r > l + 0.5f && b > t + 0.5f) {
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.34f),
                        topLeft = Offset(l, t),
                        size = Size(r - l, b - t),
                        cornerRadius = selCorner
                    )
                    drawRoundRect(
                        color = primaryColor.copy(alpha = 0.92f),
                        topLeft = Offset(l, t),
                        size = Size(r - l, b - t),
                        cornerRadius = selCorner,
                        style = selStroke
                    )
                }
            }

            // 绘制起止游标竖线与水滴手柄
            val startLine = detected.getOrNull(s.lineIndex)
            val endLine = detected.getOrNull(e.lineIndex)
            if (startLine != null && endLine != null && startLine.text.isNotEmpty() && endLine.text.isNotEmpty()) {
                val startCharRect = startLine.subRangeRect(s.charIndex, s.charIndex + 1)
                val endCharRect = endLine.subRangeRect(e.charIndex, e.charIndex + 1)
                val stemW = 2.1.dp.toPx() * invZoom
                val handleR = 6.5.dp.toPx() * invZoom
                val whiteOutline = Stroke(width = 1.3.dp.toPx() * invZoom)

                val sx = imgRect.left + startCharRect.left * imgRect.width
                val syTop = imgRect.top + startCharRect.top * imgRect.height - selPadY
                val syBot = imgRect.top + startCharRect.bottom * imgRect.height + selPadY
                drawLine(
                    color = primaryColor,
                    start = Offset(sx, syTop),
                    end = Offset(sx, syBot + handleR * 0.4f),
                    strokeWidth = stemW
                )
                val startBallCenter = Offset(sx - handleR * 0.55f, syBot + handleR * 1.15f)
                drawCircle(color = primaryColor, radius = handleR, center = startBallCenter)
                drawCircle(color = Color.White, radius = handleR, center = startBallCenter, style = whiteOutline)

                val ex = imgRect.left + endCharRect.right * imgRect.width
                val eyTop = imgRect.top + endCharRect.top * imgRect.height - selPadY
                val eyBot = imgRect.top + endCharRect.bottom * imgRect.height + selPadY
                drawLine(
                    color = primaryColor,
                    start = Offset(ex, eyTop),
                    end = Offset(ex, eyBot + handleR * 0.4f),
                    strokeWidth = stemW
                )
                val endBallCenter = Offset(ex + handleR * 0.55f, eyBot + handleR * 1.15f)
                drawCircle(color = primaryColor, radius = handleR, center = endBallCenter)
                drawCircle(color = Color.White, radius = handleR, center = endBallCenter, style = whiteOutline)
            }
        }
    }
}

/**
 * 原位 OCR 底部悬浮液态玻璃快捷操作栏（置于缩放层之外，永不随双指放大跑出屏幕）。
 */
@Composable
fun InPlaceOcrFloatingToolbar(
    state: InPlaceOcrSessionState,
    currentNote: String,
    backdrop: LiquidGlassBackdrop? = null,
    onUpdateNote: (String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val hasBackdrop = backdrop != null
    val shape = RoundedCornerShape(18.dp)
    val barTint = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.surface,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = glassEnabled
    ).copy(alpha = if (isDark) 0.88f else 0.92f)

    val activeTagKeys = remember(currentNote) {
        MediaNoteRepository.parseTags(currentNote)
            .map { it.lowercase(Locale.ROOT) }
            .toSet()
    }
    val selectedText = state.selectedText
    val tagCandidate = remember(selectedText) { sanitizeLineToTagCandidate(selectedText) }
    val isTagged = tagCandidate.isNotEmpty() && tagCandidate.lowercase(Locale.ROOT) in activeTagKeys

    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .clip(shape)
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = shape,
                        tint = barTint,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = 18.dp,
                        blurRadius = 20.dp,
                        flatSheet = true,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = if (hasBackdrop) Color.Transparent else barTint,
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = glassEnabled,
            width = if (glassEnabled) 0.95.dp else 0.6.dp
        ),
        tonalElevation = if (glassEnabled) 0.dp else 2.dp,
        shadowElevation = 0.dp
    ) {
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
            when {
                state.isLoading -> {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.ocr_recognizing_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OcrMiniIconBtn(
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            onClick = onExit
                        )
                    }
                }

                state.lines.isEmpty() -> {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ocr_empty_result),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        OcrActionChip(
                            label = stringResource(R.string.ocr_rescan),
                            primary = true,
                            onClick = { state.requestRescan() }
                        )
                        OcrMiniIconBtn(
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            onClick = onExit
                        )
                    }
                }

                selectedText.isNotBlank() -> {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = selectedText.replace('\n', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OcrActionChip(
                                label = stringResource(R.string.ocr_inplace_copy_selected),
                                primary = true,
                                onClick = {
                                    copyOcrTextToClipboard(context, selectedText)
                                    Toast.makeText(
                                        context.applicationContext,
                                        context.getString(R.string.ocr_inplace_copied_selected_toast),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            OcrActionChip(
                                label = stringResource(
                                    if (state.isAllSelected) R.string.gallery_deselect_all
                                    else R.string.gallery_select_all
                                ),
                                primary = false,
                                onClick = {
                                    if (state.isAllSelected) state.clearSelection() else state.selectAll()
                                }
                            )
                            if (tagCandidate.isNotEmpty()) {
                                OcrActionChip(
                                    label = stringResource(
                                        if (isTagged) R.string.ocr_added_tag else R.string.ocr_add_as_tag
                                    ),
                                    primary = isTagged,
                                    onClick = {
                                        val nextRaw = MediaNoteRepository.toggleTagInInput(
                                            currentRaw = currentNote,
                                            targetTag = tagCandidate
                                        )
                                        onUpdateNote(MediaNoteRepository.normalizeNote(nextRaw))
                                        Toast.makeText(
                                            context.applicationContext,
                                            context.getString(
                                                if (isTagged) R.string.ocr_tag_removed_toast
                                                else R.string.ocr_tag_added_toast,
                                                tagCandidate
                                            ),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                            OcrMiniIconBtn(
                                icon = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.ocr_rescan),
                                onClick = { state.requestRescan() }
                            )
                            OcrMiniIconBtn(
                                icon = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                onClick = onExit
                            )
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ocr_inplace_hint_lines, state.lines.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        OcrActionChip(
                            label = stringResource(R.string.ocr_copy_all),
                            primary = true,
                            onClick = {
                                copyOcrTextToClipboard(context, state.fullText)
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(R.string.ocr_copied_all_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        OcrActionChip(
                            label = stringResource(R.string.gallery_select_all),
                            primary = false,
                            onClick = { state.selectAll() }
                        )
                        OcrMiniIconBtn(
                            icon = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.ocr_rescan),
                            onClick = { state.requestRescan() }
                        )
                        OcrMiniIconBtn(
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            onClick = onExit
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrActionChip(
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = if (primary) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
        },
        border = if (primary) {
            null
        } else {
            BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        },
        modifier = Modifier
            .height(30.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
                color = if (primary) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OcrMiniIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

internal fun resolveRenderedImageRect(
    canvasWidth: Float,
    canvasHeight: Float,
    fitAspectRatio: Float?
): Rect {
    val aspect = fitAspectRatio
    if (aspect == null || aspect <= 0f || !aspect.isFinite()) {
        return Rect(0f, 0f, canvasWidth, canvasHeight)
    }
    val canvasAspect = canvasWidth / canvasHeight.coerceAtLeast(1f)
    return if (aspect >= canvasAspect) {
        val drawnW = canvasWidth
        val drawnH = (canvasWidth / aspect).coerceAtLeast(1f)
        val top = (canvasHeight - drawnH) * 0.5f
        Rect(0f, top, drawnW, top + drawnH)
    } else {
        val drawnH = canvasHeight
        val drawnW = (canvasHeight * aspect).coerceAtLeast(1f)
        val left = (canvasWidth - drawnW) * 0.5f
        Rect(left, 0f, left + drawnW, drawnH)
    }
}

private fun computeSelectionHandleCenters(
    lines: List<OcrDetectedLine>,
    start: OcrCharAnchor,
    end: OcrCharAnchor,
    imgRect: Rect,
    handleRadiusPx: Float
): Pair<Offset, Offset>? {
    val startLine = lines.getOrNull(start.lineIndex) ?: return null
    val endLine = lines.getOrNull(end.lineIndex) ?: return null
    if (startLine.text.isEmpty() || endLine.text.isEmpty()) return null
    val sRect = startLine.subRangeRect(start.charIndex, start.charIndex + 1)
    val eRect = endLine.subRangeRect(end.charIndex, end.charIndex + 1)
    val startCenter = Offset(
        x = imgRect.left + sRect.left * imgRect.width - handleRadiusPx * 0.55f,
        y = imgRect.top + sRect.bottom * imgRect.height + handleRadiusPx * 1.15f
    )
    val endCenter = Offset(
        x = imgRect.left + eRect.right * imgRect.width + handleRadiusPx * 0.55f,
        y = imgRect.top + eRect.bottom * imgRect.height + handleRadiusPx * 1.15f
    )
    return startCenter to endCenter
}

internal fun findTappedOcrLineIndex(
    lines: List<OcrDetectedLine>,
    normX: Float,
    normY: Float,
    padXFrac: Float = 0.01f,
    padYFrac: Float = 0.008f
): Int {
    var bestIdx = -1
    var bestDistSq = Float.MAX_VALUE
    for (i in lines.indices) {
        val line = lines[i]
        if (line.text.isEmpty()) continue
        if (normX in (line.leftFrac - padXFrac)..(line.rightFrac + padXFrac) &&
            normY in (line.topFrac - padYFrac)..(line.bottomFrac + padYFrac)
        ) {
            val clampedX = normX.coerceIn(line.leftFrac, line.rightFrac)
            val clampedY = normY.coerceIn(line.topFrac, line.bottomFrac)
            val dx = normX - clampedX
            val dy = normY - clampedY
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestIdx = i
            }
        }
    }
    return bestIdx
}

internal fun findNearestOcrCharAnchor(
    lines: List<OcrDetectedLine>,
    normX: Float,
    normY: Float,
    padYFrac: Float = 0.008f
): OcrCharAnchor? {
    if (lines.isEmpty()) return null
    var bestLineIdx = -1
    var bestScore = Float.MAX_VALUE

    // 优先匹配垂直区间覆盖当前手指 Y 坐标的行（同一水平行内选距离 X 最近的块）
    for (i in lines.indices) {
        val line = lines[i]
        if (line.text.isEmpty()) continue
        if (normY in (line.topFrac - padYFrac)..(line.bottomFrac + padYFrac)) {
            val dx = when {
                normX < line.leftFrac -> line.leftFrac - normX
                normX > line.rightFrac -> normX - line.rightFrac
                else -> 0f
            }
            if (dx < bestScore) {
                bestScore = dx
                bestLineIdx = i
            }
        }
    }

    // 若手指处于段落之间的空白行距中，匹配垂直距离最近的行
    if (bestLineIdx < 0) {
        for (i in lines.indices) {
            val line = lines[i]
            if (line.text.isEmpty()) continue
            val dy = when {
                normY < line.topFrac -> line.topFrac - normY
                normY > line.bottomFrac -> normY - line.bottomFrac
                else -> 0f
            }
            val dx = when {
                normX < line.leftFrac -> line.leftFrac - normX
                normX > line.rightFrac -> normX - line.rightFrac
                else -> 0f
            }
            val score = dy * 4f + dx
            if (score < bestScore) {
                bestScore = score
                bestLineIdx = i
            }
        }
    }

    if (bestLineIdx < 0) return null
    val targetLine = lines[bestLineIdx]
    val charIdx = when {
        normX <= targetLine.leftFrac && targetLine.orientation == 0 -> 0
        normX >= targetLine.rightFrac && targetLine.orientation == 0 -> targetLine.text.length - 1
        else -> targetLine.nearestCharIndex(normX, normY)
    }
    return OcrCharAnchor(bestLineIdx, charIdx.coerceIn(0, (targetLine.text.length - 1).coerceAtLeast(0)))
}

internal fun extractSelectedOcrText(
    lines: List<OcrDetectedLine>,
    selection: OcrTextSelection
): String {
    if (lines.isEmpty()) return ""
    val (s, e) = selection.normalized
    if (s.lineIndex !in lines.indices || e.lineIndex !in lines.indices) return ""
    if (s.lineIndex == e.lineIndex) {
        val text = lines[s.lineIndex].text
        if (text.isEmpty()) return ""
        val c0 = s.charIndex.coerceIn(0, text.length - 1)
        val c1 = (e.charIndex + 1).coerceIn(c0 + 1, text.length)
        return text.substring(c0, c1)
    }
    val sb = StringBuilder()
    for (idx in s.lineIndex..e.lineIndex) {
        val text = lines[idx].text
        if (text.isEmpty()) continue
        val piece = when (idx) {
            s.lineIndex -> text.substring(s.charIndex.coerceIn(0, text.length - 1), text.length)
            e.lineIndex -> text.substring(0, (e.charIndex + 1).coerceIn(1, text.length))
            else -> text
        }
        if (piece.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(piece)
        }
    }
    return sb.toString()
}

internal fun buildSelectAllOcrSelection(lines: List<OcrDetectedLine>): OcrTextSelection? {
    val firstIdx = lines.indexOfFirst { it.text.isNotEmpty() }
    val lastIdx = lines.indexOfLast { it.text.isNotEmpty() }
    if (firstIdx < 0 || lastIdx < 0) return null
    return OcrTextSelection(
        anchor = OcrCharAnchor(firstIdx, 0),
        focus = OcrCharAnchor(lastIdx, lines[lastIdx].text.length - 1)
    )
}

internal fun sanitizeLineToTagCandidate(rawLine: String, maxLen: Int = 36): String {
    val cleaned = rawLine
        .replace(';', ' ')
        .replace('；', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    if (cleaned.isEmpty()) return ""
    return if (cleaned.length <= maxLen) cleaned else cleaned.take(maxLen).trim()
}

private fun copyOcrTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Daylit OCR", text))
}
