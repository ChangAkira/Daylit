package com.changakira.daylit.ui.components

import android.graphics.Bitmap
import android.graphics.RenderEffect as FrameworkRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import coil.transform.Transformation
import com.changakira.daylit.data.repository.CustomBgMaskStyle
import com.changakira.daylit.ui.theme.ThemeState
import org.intellij.lang.annotations.Language
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 全应用共享的实时光学背景树句柄：
 * 任意子层级卡片（[PaletteCard]）、搜索框（[CompactAlbumSearchBar]）、按钮（[LiquidGlassButton]）、
 * 顶栏（[LiquidGlassTopBar]）、开关（[LiquidGlassSwitch]）与滑杆（[LiquidGlassSlider]）均可自动感知并实时折射底层背景。
 */
val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

class LiquidGlassBackdrop internal constructor(
    internal val graphicsLayer: GraphicsLayer,
    sharedBlurMediumLayer: GraphicsLayer,
    sharedBlurHeavyLayer: GraphicsLayer
) {
    internal var rootPosition: Offset = Offset.Zero
    internal var layerSize: IntSize by mutableStateOf(IntSize.Zero)
    internal var baseColor: Color = Color.Unspecified
    internal var recordGeneration: Long = 0L

    internal val mediumBlurSlot = SharedBlurSlot(sharedBlurMediumLayer)
    internal val heavyBlurSlot = SharedBlurSlot(sharedBlurHeavyLayer)

    internal fun obtainBlurredSlot(
        drawScope: androidx.compose.ui.graphics.drawscope.DrawScope,
        useHeavy: Boolean,
        slotBlurPx: Float,
        slotPadPx: Int,
        baseFill: Color
    ): SharedBlurSlot {
        val slot = if (useHeavy) heavyBlurSlot else mediumBlurSlot
        val srcW = layerSize.width
        val srcH = layerSize.height
        val targetW = srcW + slotPadPx * 2
        val targetH = srcH + slotPadPx * 2
        if (slot.recordedGen != recordGeneration ||
            slot.recordedWidth != targetW ||
            slot.recordedHeight != targetH ||
            slot.recordedPadPx != slotPadPx ||
            abs(slot.recordedBlurPx - slotBlurPx) > 0.5f ||
            slot.recordedBaseFillValue != baseFill.value
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                abs(slot.recordedBlurPx - slotBlurPx) > 0.5f
            ) {
                slot.layer.renderEffect = BlurEffect(slotBlurPx, slotBlurPx, TileMode.Clamp)
                slot.recordedBlurPx = slotBlurPx
            }
            slot.layer.record(
                density = drawScope,
                layoutDirection = drawScope.layoutDirection,
                size = IntSize(targetW, targetH)
            ) {
                drawRect(color = baseFill)
                translate(left = slotPadPx.toFloat(), top = slotPadPx.toFloat()) {
                    drawLayer(graphicsLayer)
                }
            }
            slot.recordedGen = recordGeneration
            slot.recordedWidth = targetW
            slot.recordedHeight = targetH
            slot.recordedPadPx = slotPadPx
            slot.recordedBaseFillValue = baseFill.value
        }
        return slot
    }
}

internal class SharedBlurSlot(val layer: GraphicsLayer) {
    var recordedGen: Long = -1L
    var recordedWidth: Int = -1
    var recordedHeight: Int = -1
    var recordedPadPx: Int = 0
    var recordedBlurPx: Float = -1f
    var recordedBaseFillValue: ULong = Color.Unspecified.value
}

private class SampleLayerCache {
    var lastGen: Long = -1L
    var lastRelX: Int = Int.MIN_VALUE
    var lastRelY: Int = Int.MIN_VALUE
    var lastBufW: Int = -1
    var lastBufH: Int = -1
    var lastBaseFillValue: ULong = Color.Unspecified.value

    fun needsRecord(
        gen: Long,
        relX: Int,
        relY: Int,
        bufW: Int,
        bufH: Int,
        baseFill: Color
    ): Boolean {
        return lastGen != gen ||
            lastRelX != relX ||
            lastRelY != relY ||
            lastBufW != bufW ||
            lastBufH != bufH ||
            lastBaseFillValue != baseFill.value
    }

    fun markRecorded(
        gen: Long,
        relX: Int,
        relY: Int,
        bufW: Int,
        bufH: Int,
        baseFill: Color
    ) {
        lastGen = gen
        lastRelX = relX
        lastRelY = relY
        lastBufW = bufW
        lastBufH = bufH
        lastBaseFillValue = baseFill.value
    }
}

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop {
    val sourceLayer = rememberGraphicsLayer()
    val sharedBlurMediumLayer = rememberGraphicsLayer()
    val sharedBlurHeavyLayer = rememberGraphicsLayer()
    return remember(sourceLayer, sharedBlurMediumLayer, sharedBlurHeavyLayer) {
        LiquidGlassBackdrop(
            graphicsLayer = sourceLayer,
            sharedBlurMediumLayer = sharedBlurMediumLayer,
            sharedBlurHeavyLayer = sharedBlurHeavyLayer
        )
    }
}

private fun packIntOffset(x: Int, y: Int): Long =
    (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)

private fun unpackX(packed: Long): Int = (packed shr 32).toInt()
private fun unpackY(packed: Long): Int = packed.toInt()

/**
 * 将当前组件画布录制为液态玻璃光学背景源（零 Bitmap 拷贝，纯硬件 DisplayList 转发）。
 */
fun Modifier.liquidGlassSource(
    backdrop: LiquidGlassBackdrop?,
    enabled: Boolean = true,
    backgroundColor: Color = Color.Unspecified
): Modifier {
    if (backdrop == null) return this
    backdrop.baseColor = backgroundColor
    return this
        .onGloballyPositioned { coords ->
            backdrop.rootPosition = coords.positionInRoot()
            if (backdrop.layerSize != coords.size) {
                backdrop.layerSize = coords.size
            }
        }
        .drawWithContent {
            if (!enabled) {
                drawContent()
                return@drawWithContent
            }
            backdrop.graphicsLayer.record {
                if (backgroundColor != Color.Unspecified) {
                    drawRect(color = backgroundColor)
                }
                this@drawWithContent.drawContent()
            }
            backdrop.recordGeneration++
            drawLayer(backdrop.graphicsLayer)
        }
}

enum class GlassSurfaceMode {
    LIQUID_GLASS,
    GAUSSIAN_BLUR
}

/**
 * 移植自 Kyant0/AndroidLiquidGlass 的高性能实时光学液态玻璃修饰符：
 * 1. 每个组件仅编译一次 [RuntimeShader]，复用实例更新 uniform，彻底杜绝滚动与切色时的着色器重复编译卡顿；
 * 2. 屏幕坐标采用打包 `Long` 状态且仅在 `onDrawBehind` 阶段读取，列表滚动时 **零重组、零测量、零 drawWithCache 重建**；
 * 3. 外扩 `padPx` 安全采样区 + 基底色填充，彻底消除边缘灰黑晕影；
 * 4. 开启液态玻璃时使用解析式圆角 SDF 凸透镜折射 + 微色散 + 菲涅尔高光；关闭时通过 `gaussianBlurOnly = true` 降级为纯净高斯模糊磨砂。
 */
fun Modifier.liquidGlassSurface(
    backdrop: LiquidGlassBackdrop?,
    shape: Shape,
    tint: Color,
    isDark: Boolean,
    enabled: Boolean = true,
    cornerRadius: Dp = 20.dp,
    blurRadius: Dp = 16.dp,
    refraction: Dp = 10.dp,
    dispersion: Dp = 1.35.dp,
    flatSheet: Boolean = false,
    gaussianBlurOnly: Boolean = false
): Modifier = composed {
    if ((!enabled && !gaussianBlurOnly) || backdrop == null) return@composed this

    val density = LocalDensity.current
    val sampleLayer = rememberGraphicsLayer()
    val sampleCache = remember { SampleLayerCache() }
    var selfPosPacked by remember { mutableLongStateOf(0L) }
    val cachedShader = remember(gaussianBlurOnly) {
        if (!gaussianBlurOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGlassShaderCache.newOpticalShader()
        } else {
            null
        }
    }

    val blurPx = with(density) { blurRadius.toPx() }.coerceAtLeast(1f)
    val useHeavySlot = blurRadius > 17.dp
    val slotBlurPx = with(density) { (if (useHeavySlot) 20.dp else 15.5.dp).toPx() }.coerceAtLeast(1f)
    val slotPadPx = ceil(slotBlurPx * 1.75f).roundToInt().coerceIn(12, 84)
    val sharedBlurMinAreaPx = with(density) { (110.dp.toPx() * 44.dp.toPx()).toLong() }.coerceAtLeast(1L)
    val cornerPx = with(density) { cornerRadius.toPx() }.coerceAtLeast(0f)
    val refractionPx = if (flatSheet || gaussianBlurOnly) 0f else with(density) { refraction.toPx() }.coerceAtLeast(0f)
    val dispersionPx = if (flatSheet || gaussianBlurOnly) 0f else with(density) { dispersion.toPx() }.coerceAtLeast(0f)
    val fullPadPx = ceil(blurPx * 1.75f + refractionPx).roundToInt().coerceIn(10, 84)
    val lensOnlyPadPx = ceil(refractionPx + dispersionPx + 2f).roundToInt().coerceIn(8, 44)
    val defaultBaseFill = if (isDark) Color(0xFF121316) else Color(0xFFFCFCFD)

    this
        .onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            val nx = pos.x.roundToInt()
            val ny = pos.y.roundToInt()
            val packed = packIntOffset(nx, ny)
            if (selfPosPacked != packed) {
                selfPosPacked = packed
            }
        }
        .drawWithCache {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            val useSharedBlur = flatSheet || (w.toLong() * h.toLong() >= sharedBlurMinAreaPx)
            val useDirectSharedDraw = useSharedBlur && (
                gaussianBlurOnly ||
                    flatSheet ||
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    cachedShader == null
                )
            val activePadPx = if (useSharedBlur && !useDirectSharedDraw) lensOnlyPadPx else fullPadPx
            val bufW = w + activePadPx * 2
            val bufH = h + activePadPx * 2
            val outline = shape.createOutline(size, layoutDirection, this)
            val clipOutlinePath = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }

            if (!useDirectSharedDraw) {
                sampleLayer.renderEffect = when {
                    w <= 1 || h <= 1 -> null
                    useSharedBlur && !gaussianBlurOnly &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cachedShader != null -> {
                        LiquidGlassShaderCache.bindOpticalLensOnlyEffect(
                            shader = cachedShader,
                            bufferWidth = bufW.toFloat(),
                            bufferHeight = bufH.toFloat(),
                            boxOffsetX = activePadPx.toFloat(),
                            boxOffsetY = activePadPx.toFloat(),
                            boxWidth = size.width,
                            boxHeight = size.height,
                            cornerRadiusPx = cornerPx,
                            refractionPx = refractionPx,
                            dispersionPx = dispersionPx,
                            tint = tint,
                            isDark = isDark,
                            flatSheet = flatSheet
                        )
                    }
                    !gaussianBlurOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cachedShader != null -> {
                        LiquidGlassShaderCache.bindOpticalEffect(
                            shader = cachedShader,
                            bufferWidth = bufW.toFloat(),
                            bufferHeight = bufH.toFloat(),
                            boxOffsetX = activePadPx.toFloat(),
                            boxOffsetY = activePadPx.toFloat(),
                            boxWidth = size.width,
                            boxHeight = size.height,
                            cornerRadiusPx = cornerPx,
                            blurRadiusPx = blurPx,
                            refractionPx = refractionPx,
                            dispersionPx = dispersionPx,
                            tint = tint,
                            isDark = isDark,
                            flatSheet = flatSheet
                        ) ?: BlurEffect(blurPx, blurPx, TileMode.Clamp)
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                        BlurEffect(blurPx, blurPx, TileMode.Clamp)
                    }
                    else -> null
                }
                // 参数或尺寸变更导致 RenderEffect 重绑时，使本地采样纹理缓存重新录制一次
                sampleCache.lastGen = -1L
            }

            val fallbackOverlayTint = if (useDirectSharedDraw || gaussianBlurOnly || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                tint
            } else {
                Color.Transparent
            }
            val topSheen = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.10f else 0.36f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = (size.height * 0.50f).coerceAtLeast(1f)
            )

            onDrawBehind {
                val packed = selfPosPacked
                val selfX = unpackX(packed).toFloat()
                val selfY = unpackY(packed).toFloat()
                val srcSize = backdrop.layerSize
                val baseFill = if (backdrop.baseColor != Color.Unspecified) {
                    backdrop.baseColor
                } else {
                    defaultBaseFill
                }
                if (w > 1 && h > 1 && srcSize.width > 1 && srcSize.height > 1 &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ) {
                    val relX = selfX - backdrop.rootPosition.x
                    val relY = selfY - backdrop.rootPosition.y
                    if (useDirectSharedDraw) {
                        val slot = backdrop.obtainBlurredSlot(
                            drawScope = this,
                            useHeavy = useHeavySlot,
                            slotBlurPx = slotBlurPx,
                            slotPadPx = slotPadPx,
                            baseFill = baseFill
                        )
                        clipPath(clipOutlinePath) {
                            translate(
                                left = -relX - slot.recordedPadPx,
                                top = -relY - slot.recordedPadPx
                            ) {
                                drawLayer(slot.layer)
                            }
                            if (fallbackOverlayTint.alpha > 0.001f) {
                                drawRect(color = fallbackOverlayTint)
                                if (!flatSheet && !gaussianBlurOnly) {
                                    drawRect(brush = topSheen)
                                }
                            }
                        }
                    } else if (useSharedBlur) {
                        val slot = backdrop.obtainBlurredSlot(
                            drawScope = this,
                            useHeavy = useHeavySlot,
                            slotBlurPx = slotBlurPx,
                            slotPadPx = slotPadPx,
                            baseFill = baseFill
                        )
                        val relXInt = relX.roundToInt()
                        val relYInt = relY.roundToInt()
                        val gen = backdrop.recordGeneration
                        if (sampleCache.needsRecord(gen, relXInt, relYInt, bufW, bufH, baseFill)) {
                            sampleLayer.record(size = IntSize(bufW, bufH)) {
                                drawRect(color = baseFill)
                                translate(
                                    left = (-relXInt - slot.recordedPadPx + activePadPx).toFloat(),
                                    top = (-relYInt - slot.recordedPadPx + activePadPx).toFloat()
                                ) {
                                    drawLayer(slot.layer)
                                }
                            }
                            sampleCache.markRecorded(gen, relXInt, relYInt, bufW, bufH, baseFill)
                        }
                        clipPath(clipOutlinePath) {
                            translate(left = -activePadPx.toFloat(), top = -activePadPx.toFloat()) {
                                drawLayer(sampleLayer)
                            }
                        }
                    } else {
                        val relXInt = relX.roundToInt()
                        val relYInt = relY.roundToInt()
                        val gen = backdrop.recordGeneration
                        if (sampleCache.needsRecord(gen, relXInt, relYInt, bufW, bufH, baseFill)) {
                            sampleLayer.record(size = IntSize(bufW, bufH)) {
                                drawRect(color = baseFill)
                                translate(
                                    left = (-relXInt + activePadPx).toFloat(),
                                    top = (-relYInt + activePadPx).toFloat()
                                ) {
                                    drawLayer(backdrop.graphicsLayer)
                                }
                            }
                            sampleCache.markRecorded(gen, relXInt, relYInt, bufW, bufH, baseFill)
                        }
                        clipPath(clipOutlinePath) {
                            translate(left = -activePadPx.toFloat(), top = -activePadPx.toFloat()) {
                                drawLayer(sampleLayer)
                            }
                            if (fallbackOverlayTint.alpha > 0.001f) {
                                drawRect(color = fallbackOverlayTint)
                                if (!flatSheet && !gaussianBlurOnly) {
                                    drawRect(brush = topSheen)
                                }
                            }
                        }
                    }
                } else {
                    clipPath(clipOutlinePath) {
                        drawRect(color = tint.copy(alpha = (tint.alpha * 1.12f).coerceAtMost(0.92f)))
                        if (!flatSheet && !gaussianBlurOnly) {
                            drawRect(brush = topSheen)
                        }
                    }
                }
            }
        }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object LiquidGlassShaderCache {
    @Language("AGSL")
    private const val OPTICAL_LENS_AGSL = """
        uniform shader content;
        uniform float2 bufferSize;
        uniform float2 boxOffset;
        uniform float2 boxSize;
        uniform float cornerRadius;
        uniform float refractionStrength;
        uniform float dispersionStrength;
        uniform float4 tintColor;
        uniform float isDark;
        uniform float isFlatSheet;

        half4 main(float2 fragCoord) {
            float2 localPos = fragCoord - boxOffset;
            float2 halfSize = boxSize * 0.5;
            float r = min(cornerRadius, min(halfSize.x, halfSize.y));
            float2 p = localPos - halfSize;

            float2 sampleCoord = fragCoord;
            float2 dispVec = float2(0.0, 0.0);
            float spec = 0.0;

            if (isFlatSheet < 0.5) {
                float2 b = max(halfSize - float2(r, r), float2(0.0, 0.0));
                float2 ap = abs(p);
                float2 q = ap - b;
                float outsideLen = length(max(q, float2(0.0, 0.0)));
                float insideDist = min(max(q.x, q.y), 0.0);
                float dist = outsideLen + insideDist - r;

                float2 signP = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
                float2 gradLocal = (q.x > 0.0 || q.y > 0.0)
                    ? normalize(max(q, float2(0.0001, 0.0001)))
                    : ((q.x > q.y) ? float2(1.0, 0.0) : float2(0.0, 1.0));
                float2 normal = signP * gradLocal;

                float bezelWidth = clamp(min(halfSize.x, halfSize.y) * 0.44, 4.0, 34.0);
                float x = clamp(1.0 - (-dist / bezelWidth), 0.0, 1.0);
                // Kyant0 circleMap 凸透镜轮廓：中心平坦通透，边缘平滑折射聚光
                float lensFactor = 1.0 - sqrt(max(0.0, 1.0 - x * x));

                sampleCoord = fragCoord - normal * (lensFactor * refractionStrength);
                dispVec = normal * (lensFactor * dispersionStrength);

                float lightTL = clamp(dot(normal, float2(-0.62, -0.78)), 0.0, 1.0);
                float lightBR = clamp(dot(normal, float2(0.62, 0.78)), 0.0, 1.0);
                float rimMask = pow(lensFactor, 1.55);
                float specScale = isDark > 0.5 ? 0.50 : 0.90;
                spec = rimMask * (0.06 + 0.24 * lightTL + 0.11 * lightBR) * specScale;
            }

            float2 minC = float2(1.0, 1.0);
            float2 maxC = max(bufferSize - float2(1.0, 1.0), minC);
            float3 glassRgb = float3(
                float(content.eval(clamp(sampleCoord - dispVec, minC, maxC)).r),
                float(content.eval(clamp(sampleCoord, minC, maxC)).g),
                float(content.eval(clamp(sampleCoord + dispVec, minC, maxC)).b)
            );

            float luma = dot(glassRgb, float3(0.2126, 0.7152, 0.0722));
            glassRgb = clamp(mix(float3(luma, luma, luma), glassRgb, 1.18), 0.0, 1.0);
            glassRgb = mix(glassRgb, tintColor.rgb, clamp(tintColor.a, 0.0, 1.0));
            glassRgb = clamp(glassRgb + float3(spec, spec, spec), 0.0, 1.0);

            return half4(half3(glassRgb), 1.0);
        }
    """

    fun newOpticalShader(): RuntimeShader? = runCatching {
        RuntimeShader(OPTICAL_LENS_AGSL)
    }.getOrNull()

    private fun applyUniforms(
        shader: RuntimeShader,
        bufferWidth: Float,
        bufferHeight: Float,
        boxOffsetX: Float,
        boxOffsetY: Float,
        boxWidth: Float,
        boxHeight: Float,
        cornerRadiusPx: Float,
        refractionPx: Float,
        dispersionPx: Float,
        tint: Color,
        isDark: Boolean,
        flatSheet: Boolean
    ) {
        shader.setFloatUniform("bufferSize", bufferWidth, bufferHeight)
        shader.setFloatUniform("boxOffset", boxOffsetX, boxOffsetY)
        shader.setFloatUniform("boxSize", boxWidth, boxHeight)
        shader.setFloatUniform("cornerRadius", cornerRadiusPx)
        shader.setFloatUniform("refractionStrength", refractionPx)
        shader.setFloatUniform("dispersionStrength", dispersionPx)
        shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
        shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
        shader.setFloatUniform("isFlatSheet", if (flatSheet) 1f else 0f)
    }

    fun bindOpticalLensOnlyEffect(
        shader: RuntimeShader,
        bufferWidth: Float,
        bufferHeight: Float,
        boxOffsetX: Float,
        boxOffsetY: Float,
        boxWidth: Float,
        boxHeight: Float,
        cornerRadiusPx: Float,
        refractionPx: Float,
        dispersionPx: Float,
        tint: Color,
        isDark: Boolean,
        flatSheet: Boolean
    ): androidx.compose.ui.graphics.RenderEffect? = runCatching {
        applyUniforms(
            shader = shader,
            bufferWidth = bufferWidth,
            bufferHeight = bufferHeight,
            boxOffsetX = boxOffsetX,
            boxOffsetY = boxOffsetY,
            boxWidth = boxWidth,
            boxHeight = boxHeight,
            cornerRadiusPx = cornerRadiusPx,
            refractionPx = refractionPx,
            dispersionPx = dispersionPx,
            tint = tint,
            isDark = isDark,
            flatSheet = flatSheet
        )
        FrameworkRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }.getOrNull()

    fun bindOpticalEffect(
        shader: RuntimeShader,
        bufferWidth: Float,
        bufferHeight: Float,
        boxOffsetX: Float,
        boxOffsetY: Float,
        boxWidth: Float,
        boxHeight: Float,
        cornerRadiusPx: Float,
        blurRadiusPx: Float,
        refractionPx: Float,
        dispersionPx: Float,
        tint: Color,
        isDark: Boolean,
        flatSheet: Boolean
    ): androidx.compose.ui.graphics.RenderEffect? = runCatching {
        applyUniforms(
            shader = shader,
            bufferWidth = bufferWidth,
            bufferHeight = bufferHeight,
            boxOffsetX = boxOffsetX,
            boxOffsetY = boxOffsetY,
            boxWidth = boxWidth,
            boxHeight = boxHeight,
            cornerRadiusPx = cornerRadiusPx,
            refractionPx = refractionPx,
            dispersionPx = dispersionPx,
            tint = tint,
            isDark = isDark,
            flatSheet = flatSheet
        )

        val blur = FrameworkRenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.CLAMP
        )
        val lens = FrameworkRenderEffect.createRuntimeShaderEffect(shader, "content")
        FrameworkRenderEffect.createChainEffect(lens, blur).asComposeRenderEffect()
    }.getOrNull()
}

/**
 * Android 7–11 低版本轻量降采样盒式模糊（仅在系统 < Android 12 且用户上传了自定义背景时启用，结果由 Coil 内存缓存复用）。
 */
private class LegacyFastBlurTransformation(
    private val blurDp: Int
) : Transformation {
    override val cacheKey: String = "legacy_bg_blur_$blurDp"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        if (blurDp <= 0) return input
        val scale = (1f / (1f + blurDp * 0.24f)).coerceIn(0.14f, 0.75f)
        val sw = (input.width * scale).roundToInt().coerceAtLeast(16)
        val sh = (input.height * scale).roundToInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(input, sw, sh, true)
        val radius = (blurDp / 3).coerceIn(1, 7)
        val blurredSmall = boxBlur(small, radius)
        if (blurredSmall !== small) small.recycle()
        return blurredSmall
    }

    private fun boxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        val div = radius * 2 + 1
        repeat(2) {
            for (y in 0 until h) {
                val rowOffset = y * w
                for (x in 0 until w) {
                    var r = 0
                    var g = 0
                    var b = 0
                    for (k in -radius..radius) {
                        val px = pix[rowOffset + (x + k).coerceIn(0, w - 1)]
                        r += (px shr 16) and 0xFF
                        g += (px shr 8) and 0xFF
                        b += px and 0xFF
                    }
                    tmp[rowOffset + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
                }
            }
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var r = 0
                    var g = 0
                    var b = 0
                    for (k in -radius..radius) {
                        val px = tmp[(y + k).coerceIn(0, h - 1) * w + x]
                        r += (px shr 16) and 0xFF
                        g += (px shr 8) and 0xFF
                        b += px and 0xFF
                    }
                    pix[y * w + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
                }
            }
        }
        return Bitmap.createBitmap(pix, w, h, Bitmap.Config.ARGB_8888)
    }
}

/**
 * 页面级液态玻璃环境光与自定义背景画布，并自动向整棵子树提供 [LocalLiquidGlassBackdrop]：
 * - [showCustomWallpaper] = true 时（见光主页、设置页、主题页），若用户上传了背景图，
 *   实时渲染「背景原图 + 自定义模糊效果 + 淡白色或主题色轻微清晰度蒙版」，并录制入光学背景层，
 *   使上层所有卡片、按钮、顶栏与液态开关真实折射用户的自定义壁纸。
 */
@Composable
fun LiquidGlassAmbientBackdropBox(
    modifier: Modifier = Modifier,
    showCustomWallpaper: Boolean = false,
    content: @Composable BoxScope.(LiquidGlassBackdrop) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val backdrop = rememberLiquidGlassBackdrop()
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    val customPath = ThemeState.customBgPath
    val hasCustomWallpaper = showCustomWallpaper && customPath.isNotBlank() && remember(customPath) {
        File(customPath).exists()
    }
    val blurDp = ThemeState.customBgBlurDp
    val maskAlpha = ThemeState.customBgMaskAlpha
    val maskStyle = ThemeState.customBgMaskStyle

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassSource(
                    backdrop = backdrop,
                    enabled = true,
                    backgroundColor = bg
                )
        ) {
            if (hasCustomWallpaper) {
                val blurPx = with(density) { blurDp.dp.toPx() }
                val legacyBlurStep = (blurDp / 2f).roundToInt()
                val bgRequest = remember(customPath, legacyBlurStep, context) {
                    ImageRequest.Builder(context)
                        .data(File(customPath))
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .apply {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && legacyBlurStep > 0) {
                                transformations(LegacyFastBlurTransformation(legacyBlurStep * 2))
                            }
                        }
                        .build()
                }
                AsyncImage(
                    model = bgRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0.5f) {
                                // 轻微外扩放大避免屏幕边缘模糊采样出界
                                val overscan = 1f + (blurDp / 145f).coerceAtMost(0.22f)
                                scaleX = overscan
                                scaleY = overscan
                                renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                            }
                        }
                )
                val maskColor = when (maskStyle) {
                    CustomBgMaskStyle.PALE_WHITE -> {
                        if (isDark) {
                            Color(0xFF101216).copy(alpha = (maskAlpha + 0.16f).coerceIn(0.18f, 0.88f))
                        } else {
                            Color(0xFFFAFBFE).copy(alpha = maskAlpha.coerceIn(0.10f, 0.88f))
                        }
                    }
                    CustomBgMaskStyle.THEME_TINT -> {
                        if (isDark) {
                            lerp(Color(0xFF101216), primaryContainer, 0.34f)
                                .copy(alpha = (maskAlpha + 0.16f).coerceIn(0.18f, 0.88f))
                        } else {
                            lerp(Color(0xFFF9FAFD), primaryContainer, 0.46f)
                                .copy(alpha = maskAlpha.coerceIn(0.10f, 0.88f))
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(maskColor)
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = bg)
                    val ambientScale = if (glassEnabled) 1f else 0.72f
                    val r1 = size.minDimension * 0.70f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = (if (isDark) 0.15f else 0.10f) * ambientScale),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.15f, size.height * 0.18f),
                            radius = r1
                        ),
                        radius = r1,
                        center = Offset(size.width * 0.15f, size.height * 0.18f)
                    )
                    val r2 = size.minDimension * 0.62f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tertiary.copy(alpha = (if (isDark) 0.12f else 0.085f) * ambientScale),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.86f, size.height * 0.44f),
                            radius = r2
                        ),
                        radius = r2,
                        center = Offset(size.width * 0.86f, size.height * 0.44f)
                    )
                    val r3 = size.minDimension * 0.60f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondary.copy(alpha = (if (isDark) 0.11f else 0.075f) * ambientScale),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.24f, size.height * 0.82f),
                            radius = r3
                        ),
                        radius = r3,
                        center = Offset(size.width * 0.24f, size.height * 0.82f)
                    )
                }
            }
        }

        CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdrop) {
            content(backdrop)
        }
    }
}

/**
 * 全应用统一的实时毛玻璃顶栏（自动感知 [LocalLiquidGlassBackdrop]）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LiquidGlassBackdrop? = LocalLiquidGlassBackdrop.current,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val hasBackdrop = backdrop != null
    val topTint = LiquidGlass.floatingChromeColor(
        chromeBase = MaterialTheme.colorScheme.surface,
        isDark = isDark,
        enabled = glassEnabled
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        tint = topTint,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = 0.dp,
                        blurRadius = 20.dp,
                        flatSheet = true,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier.background(topTint)
                }
            )
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            ),
            title = title,
            navigationIcon = navigationIcon,
            actions = actions
        )
        HorizontalDivider(
            thickness = 0.5.dp,
            color = if (glassEnabled) {
                if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
            }
        )
    }
}

enum class LiquidGlassButtonVariant {
    PRIMARY,
    SECONDARY,
    NEUTRAL,
    DANGER
}

/**
 * 移植自 Kyant0 `LiquidButton` 的光学折射液态玻璃胶囊按钮：
 * 开启液态玻璃时采样底层背景并叠加边缘凸透镜折射、半透主题染色与双高光菲涅尔细边；关闭时优雅回退为实色按钮。
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: LiquidGlassButtonVariant = LiquidGlassButtonVariant.PRIMARY,
    enabled: Boolean = true,
    cornerRadius: Dp = 14.dp,
    backdrop: LiquidGlassBackdrop? = LocalLiquidGlassBackdrop.current,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
    content: @Composable RowScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val hasBackdrop = backdrop != null
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme

    val (glassTint, solidBg, fgColor, accentRim) = when (variant) {
        LiquidGlassButtonVariant.PRIMARY -> QuadColor(
            colors.primary.copy(alpha = if (glassEnabled) (if (isDark) 0.66f else 0.78f) else (if (isDark) 0.80f else 0.88f)),
            colors.primary,
            colors.onPrimary,
            colors.primary
        )
        LiquidGlassButtonVariant.SECONDARY -> QuadColor(
            lerp(
                if (isDark) Color(0xFF22252C) else Color(0xFFFFFFFF),
                colors.secondaryContainer,
                if (isDark) 0.62f else 0.70f
            ).copy(alpha = if (glassEnabled) (if (isDark) 0.64f else 0.74f) else (if (isDark) 0.76f else 0.84f)),
            colors.secondaryContainer,
            colors.onSecondaryContainer,
            colors.secondary
        )
        LiquidGlassButtonVariant.NEUTRAL -> QuadColor(
            LiquidGlass.floatingOrbTint(colors.surface, colors.primary, isDark, enabled = glassEnabled),
            colors.surfaceContainerHigh,
            colors.onSurface,
            colors.primary
        )
        LiquidGlassButtonVariant.DANGER -> QuadColor(
            lerp(
                if (isDark) Color(0xFF2A181B) else Color(0xFFFFF8F8),
                colors.errorContainer,
                0.76f
            ).copy(alpha = if (glassEnabled) (if (isDark) 0.68f else 0.78f) else (if (isDark) 0.80f else 0.86f)),
            colors.errorContainer,
            colors.onErrorContainer,
            colors.error
        )
    }

    val border = LiquidGlass.rimBorder(
        primary = accentRim,
        outlineVariant = colors.outlineVariant,
        isDark = isDark,
        enabled = glassEnabled,
        width = if (glassEnabled) 0.9.dp else 0.6.dp
    )

    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .then(if (enabled) Modifier.pressScale(interactionSource, pressedScale = 0.96f) else Modifier)
            .clip(shape)
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = shape,
                        tint = glassTint,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = cornerRadius,
                        blurRadius = 16.dp,
                        refraction = 10.dp,
                        dispersion = 1.3.dp,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier.background(
                        if (glassEnabled) glassTint.copy(alpha = 0.88f) else solidBg.copy(alpha = 0.90f),
                        shape
                    )
                }
            )
            .border(border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides fgColor) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                content()
            }
        }
    }
}

private data class QuadColor(
    val glassTint: Color,
    val solidBg: Color,
    val fg: Color,
    val rim: Color
)

/**
 * 精准尺寸圆形液态玻璃浮钮（彻底规避 Material3 `Surface(onClick)` 强制扩充至 48dp 的问题）。
 */
@Composable
fun LiquidGlassIconOrb(
    size: Dp,
    backdrop: LiquidGlassBackdrop?,
    glassEnabled: Boolean,
    isDark: Boolean,
    tint: Color,
    solidFallbackColor: Color,
    border: BorderStroke,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hasBackdrop = backdrop != null
    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.45f)
            .then(
                if (onClick != null && enabled) {
                    Modifier.pressScale(interactionSource, pressedScale = 0.92f)
                } else {
                    Modifier
                }
            )
            .clip(CircleShape)
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = CircleShape,
                        tint = if (glassEnabled) tint else solidFallbackColor,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = size / 2,
                        blurRadius = 15.dp,
                        refraction = 9.dp,
                        dispersion = 1.25.dp,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier.background(solidFallbackColor, CircleShape)
                }
            )
            .border(border, CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * 精准贴合内容的液态玻璃胶囊（绝不触发 48dp 高度膨胀与灰色外框）；关闭液态玻璃时自动降级为高斯模糊。
 */
@Composable
fun LiquidGlassCapsule(
    backdrop: LiquidGlassBackdrop? = LocalLiquidGlassBackdrop.current,
    glassEnabled: Boolean = ThemeState.liquidGlassEnabled,
    isDark: Boolean = isSystemInDarkTheme(),
    tint: Color,
    solidFallbackColor: Color,
    border: BorderStroke,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val hasBackdrop = backdrop != null
    Row(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.pressScale(interactionSource, pressedScale = 0.96f)
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .then(
                if (hasBackdrop) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = shape,
                        tint = if (glassEnabled) tint else solidFallbackColor,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = cornerRadius,
                        blurRadius = 15.dp,
                        refraction = 8.5.dp,
                        dispersion = 1.15.dp,
                        gaussianBlurOnly = !glassEnabled
                    )
                } else {
                    Modifier.background(solidFallbackColor, shape)
                }
            )
            .border(border, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * 移植自 Kyant0/AndroidLiquidGlass `LiquidToggle` 的液态水滴玻璃开关：
 * 轨道实时折射底层背景，水滴晶球滑块具备果冻弹簧拉伸形变、色彩透射、新月镜面高光与菲涅尔双细边。
 */
@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: LiquidGlassBackdrop? = LocalLiquidGlassBackdrop.current
) {
    val glassEnabled = ThemeState.liquidGlassEnabled
    if (!glassEnabled) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
        return
    }

    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val primary = MaterialTheme.colorScheme.primary

    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.66f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidSwitchProgress"
    )
    val pressBoost by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.70f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidSwitchPress"
    )
    val inFlight = (1f - abs(progress * 2f - 1f)).coerceIn(0f, 1f)
    val stretchFactor = maxOf(inFlight * 0.88f, pressBoost)

    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            primary.copy(alpha = if (isDark) 0.74f else 0.82f)
        } else {
            if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF9098A6).copy(alpha = 0.22f)
        },
        animationSpec = tween(190),
        label = "liquidSwitchTrack"
    )

    val trackWidth = 52.dp
    val trackHeight = 30.dp
    val baseThumbSize = 24.dp
    val currentThumbW = baseThumbSize + (5.5.dp * stretchFactor)
    val currentThumbH = baseThumbSize - (1.2.dp * stretchFactor)
    val horizontalPad = 3.dp

    val maxTravelPx = with(density) { (trackWidth - horizontalPad * 2 - currentThumbW).toPx() }.coerceAtLeast(0f)
    val thumbOffsetX = (maxTravelPx * progress).roundToInt()

    Box(
        modifier = modifier
            .width(trackWidth)
            .height(trackHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .then(
                if (backdrop != null) {
                    Modifier.liquidGlassSurface(
                        backdrop = backdrop,
                        shape = CircleShape,
                        tint = trackColor,
                        isDark = isDark,
                        enabled = true,
                        cornerRadius = 15.dp,
                        blurRadius = 12.dp,
                        refraction = 6.dp,
                        dispersion = 0.9.dp
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch
            ) {
                onCheckedChange(!checked)
            }
            .padding(horizontal = horizontalPad),
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.height / 2f
            if (backdrop == null) {
                drawRoundRect(color = trackColor, cornerRadius = CornerRadius(r, r))
            }
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (isDark) 0.16f else 0.07f),
                        Color.Transparent,
                        Color.White.copy(alpha = if (isDark) 0.14f else 0.36f)
                    )
                ),
                cornerRadius = CornerRadius(r, r)
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.26f else 0.62f),
                        primary.copy(alpha = if (checked) 0.42f else 0.12f),
                        Color.White.copy(alpha = if (isDark) 0.34f else 0.78f)
                    )
                ),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 0.9.dp.toPx())
            )
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffsetX, 0) }
                .width(currentThumbW)
                .height(currentThumbH)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.height / 2f
                drawRoundRect(
                    color = Color.Black.copy(alpha = if (isDark) 0.30f else 0.14f),
                    topLeft = Offset(0f, 1.2.dp.toPx()),
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(r, r)
                )
                val coreTop = Color.White.copy(alpha = if (isDark) 0.94f else 0.99f)
                val coreBottom = lerp(
                    Color.White,
                    primary,
                    if (checked) (0.16f + 0.14f * stretchFactor) else 0.04f
                ).copy(alpha = if (isDark) 0.86f else 0.93f)
                drawRoundRect(
                    brush = Brush.verticalGradient(colors = listOf(coreTop, coreBottom)),
                    cornerRadius = CornerRadius(r, r)
                )
                val inset = 1.8.dp.toPx()
                if (size.width > inset * 2 && size.height > inset * 2) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.96f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.55f
                        ),
                        topLeft = Offset(inset, inset * 0.65f),
                        size = Size(size.width - inset * 2, size.height * 0.48f),
                        cornerRadius = CornerRadius(r, r)
                    )
                }
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White,
                            primary.copy(alpha = if (checked) 0.38f else 0.14f),
                            Color.White.copy(alpha = 0.90f)
                        )
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
    }
}

/**
 * 移植自 Kyant0/AndroidLiquidGlass `LiquidSlider` 的液态晶球滑杆：
 * 按住拖动时水滴晶球滑块产生弹性放大与横向拉伸，并实时折射轨道与底层背景。
 */
@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    backdrop: LiquidGlassBackdrop? = LocalLiquidGlassBackdrop.current
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)

    val dragStretch by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidSliderDrag"
    )

    val thumbW = 24.dp + (6.dp * dragStretch)
    val thumbH = 22.dp + (2.dp * dragStretch)
    val trackH = 8.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(valueRange) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isDragging = true
                    fun updateAt(x: Float) {
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (x / w).coerceIn(0f, 1f)
                        latestOnChange(valueRange.start + f * span)
                    }
                    updateAt(down.position.x)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            if (change.positionChanged()) {
                                change.consume()
                                updateAt(change.position.x)
                            }
                        }
                    } finally {
                        isDragging = false
                        latestOnFinish?.invoke()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat()
        val thumbWPx = with(density) { thumbW.toPx() }
        val usablePx = (totalWidthPx - thumbWPx).coerceAtLeast(0f)
        val thumbLeftPx = usablePx * fraction

        // 液态玻璃滑轨
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackH)
        ) {
            val r = size.height / 2f
            val trackBg = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF8E96A4).copy(alpha = 0.22f)
            drawRoundRect(color = trackBg, cornerRadius = CornerRadius(r, r))
            val activeW = (thumbLeftPx + thumbWPx * 0.5f).coerceIn(size.height, size.width)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        primary.copy(alpha = if (glassEnabled) 0.72f else 0.95f),
                        primary.copy(alpha = if (glassEnabled) 0.90f else 1f)
                    )
                ),
                size = Size(activeW, size.height),
                cornerRadius = CornerRadius(r, r)
            )
            if (glassEnabled) {
                drawRoundRect(
                    color = Color.White.copy(alpha = if (isDark) 0.22f else 0.55f),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 0.7.dp.toPx())
                )
            }
        }

        // 液态水滴晶球滑块
        val thumbShape = RoundedCornerShape(thumbH / 2)
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbLeftPx.roundToInt(), 0) }
                .width(thumbW)
                .height(thumbH)
                .clip(thumbShape)
                .then(
                    if (glassEnabled && backdrop != null) {
                        Modifier.liquidGlassSurface(
                            backdrop = backdrop,
                            shape = thumbShape,
                            tint = Color.White.copy(alpha = if (isDark) 0.42f else 0.58f),
                            isDark = isDark,
                            enabled = true,
                            cornerRadius = thumbH / 2,
                            blurRadius = 8.dp,
                            refraction = 7.dp,
                            dispersion = 1.1.dp
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.height / 2f
                if (!glassEnabled || backdrop == null) {
                    drawRoundRect(color = if (glassEnabled) Color.White else primary, cornerRadius = CornerRadius(r, r))
                }
                val topAlpha = if (glassEnabled) (if (isDark) 0.72f else 0.88f) else 0f
                if (topAlpha > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = topAlpha),
                                lerp(Color.White, primary, 0.16f).copy(alpha = topAlpha * 0.6f)
                            )
                        ),
                        cornerRadius = CornerRadius(r, r)
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.White, primary.copy(alpha = 0.40f), Color.White)
                        ),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
        }
    }
}

/**
 * 液态玻璃单选晶球指示器（替代扁平 Material `RadioButton`）。
 */
@Composable
fun LiquidGlassRadioIndicator(
    selected: Boolean,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val glassEnabled = ThemeState.liquidGlassEnabled
    if (!glassEnabled) {
        RadioButton(selected = selected, onClick = onClick, modifier = modifier)
        return
    }
    val isDark = isSystemInDarkTheme()
    val primary = MaterialTheme.colorScheme.primary
    val dotScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMedium),
        label = "glassRadioScale"
    )
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = onClick
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                color = if (selected) primary.copy(alpha = if (isDark) 0.24f else 0.18f)
                else if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                radius = r
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = if (selected) {
                        listOf(Color.White.copy(alpha = 0.9f), primary, Color.White.copy(alpha = 0.7f))
                    } else {
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.35f else 0.75f),
                            Color.Gray.copy(alpha = 0.35f)
                        )
                    }
                ),
                radius = r - 0.8.dp.toPx(),
                style = Stroke(width = 1.4.dp.toPx())
            )
            if (dotScale > 0.01f) {
                val dr = (r * 0.52f) * dotScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(lerp(Color.White, primary, 0.35f), primary),
                        center = Offset(center.x - dr * 0.3f, center.y - dr * 0.3f),
                        radius = max(dr * 1.4f, 1f)
                    ),
                    radius = dr
                )
            }
        }
    }
}

/**
 * 液态玻璃多选晶块指示器（替代扁平 Material `Checkbox`）。
 */
@Composable
fun LiquidGlassCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val glassEnabled = ThemeState.liquidGlassEnabled
    if (!glassEnabled) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled)
        return
    }
    val isDark = isSystemInDarkTheme()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val shape = RoundedCornerShape(7.dp)
    val bg by animateColorAsState(
        targetValue = if (checked) primary.copy(alpha = 0.85f)
        else if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f),
        animationSpec = tween(170),
        label = "glassCheckBg"
    )
    Box(
        modifier = modifier
            .size(22.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(bg, shape)
            .border(
                width = 1.1.dp,
                brush = Brush.linearGradient(
                    colors = if (checked) {
                        listOf(Color.White.copy(alpha = 0.90f), primary, Color.White.copy(alpha = 0.72f))
                    } else {
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.34f else 0.78f),
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                    }
                ),
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Checkbox
            ) {
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = onPrimary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

object LiquidGlass {

    fun resolveSurfaceMode(liquidGlassEnabled: Boolean): GlassSurfaceMode =
        if (liquidGlassEnabled) GlassSurfaceMode.LIQUID_GLASS else GlassSurfaceMode.GAUSSIAN_BLUR

    fun sheetContainerColor(
        background: Color,
        primary: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        if (!enabled) {
            return background.copy(alpha = if (isDark) 0.78f else 0.84f)
        }
        val crystalBase = if (isDark) {
            lerp(Color(0xFF191A1E), primary, 0.06f)
        } else {
            lerp(Color(0xFFFCFCFE), primary, 0.03f)
        }
        return crystalBase.copy(alpha = if (isDark) 0.80f else 0.85f)
    }

    fun cardContainerColor(
        surface: Color,
        primary: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        if (!enabled) {
            return surface.copy(alpha = if (isDark) 0.74f else 0.80f)
        }
        val crystalCard = if (isDark) {
            lerp(Color(0xFF1D1F25), primary, 0.05f)
        } else {
            lerp(Color(0xFFFFFFFF), primary, 0.024f)
        }
        return crystalCard.copy(alpha = if (isDark) 0.62f else 0.68f)
    }

    fun floatingChromeColor(
        chromeBase: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        return if (enabled) {
            if (isDark) {
                Color(0xFF18191D).copy(alpha = 0.62f)
            } else {
                Color(0xFFFCFCFE).copy(alpha = 0.70f)
            }
        } else {
            chromeBase.copy(alpha = if (isDark) 0.76f else 0.82f)
        }
    }

    fun floatingOrbTint(
        surfaceBase: Color,
        primary: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        if (!enabled) {
            return surfaceBase.copy(alpha = if (isDark) 0.74f else 0.82f)
        }
        val base = if (isDark) {
            lerp(Color(0xFF202228), primary, 0.06f)
        } else {
            lerp(Color(0xFFFFFFFF), primary, 0.03f)
        }
        return base.copy(alpha = if (isDark) 0.54f else 0.64f)
    }

    fun rimBorder(
        primary: Color,
        outlineVariant: Color,
        isDark: Boolean,
        enabled: Boolean,
        width: Dp = 0.9.dp
    ): BorderStroke {
        if (!enabled) {
            return BorderStroke(0.6.dp, outlineVariant.copy(alpha = if (isDark) 0.42f else 0.52f))
        }
        val specularTopLeft = Color.White.copy(alpha = if (isDark) 0.42f else 0.94f)
        val tintMid = primary.copy(alpha = if (isDark) 0.26f else 0.18f)
        val subtleSide = outlineVariant.copy(alpha = if (isDark) 0.22f else 0.28f)
        val fresnelBottomRight = Color.White.copy(alpha = if (isDark) 0.24f else 0.74f)
        return BorderStroke(
            width = width,
            brush = Brush.linearGradient(
                colors = listOf(specularTopLeft, tintMid, subtleSide, fresnelBottomRight)
            )
        )
    }

    @Composable
    fun glassSheenBrush(
        isDark: Boolean,
        primary: Color
    ): Brush {
        return Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.10f else 0.46f),
                primary.copy(alpha = if (isDark) 0.03f else 0.02f),
                Color.Transparent
            )
        )
    }
}
