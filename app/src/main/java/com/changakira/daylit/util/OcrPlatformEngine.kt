package com.changakira.daylit.util

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 统一全开源端侧离线 OCR 引擎（基于 PaddleOCR PP-OCRv5 Mobile + 腾讯 NCNN）：
 * - 单版本覆盖全部渠道（含 F-Droid），零闭源依赖、零联网权限；
 * - 针对手机长截图自动启用「纵向重叠滑窗切片 + 缝合去重」，彻底消除长图缩放导致的小字模糊漏识。
 */
object OcrPlatformEngine {
    const val isSupported: Boolean = true

    private const val DET_TARGET_SIZE = 1184
    private const val TILE_OVERLAP_PX = 144

    internal data class RawBoxLine(
        val text: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val orientation: Int,
        val confidence: Float,
        val charCenterFracs: FloatArray,
        val nearTileCutEdge: Boolean = false
    )

    suspend fun recognizeLines(bitmap: Bitmap): List<String> =
        recognizeLinesWithBoxes(bitmap).map { it.text }

    suspend fun recognizeLinesWithBoxes(bitmap: Bitmap): List<OcrDetectedLine> =
        withContext(Dispatchers.Default) {
            val bmpW = bitmap.width
            val bmpH = bitmap.height
            if (bmpW <= 4 || bmpH <= 4) return@withContext emptyList()

            val maxSinglePassHeight = max(1680, (bmpW * 1.65f).roundToInt())
            val collected = ArrayList<RawBoxLine>()

            if (bmpH <= maxSinglePassHeight) {
                val results = PpOcrV5Native.recognizeTile(bitmap, targetSize = DET_TARGET_SIZE)
                for (r in results) {
                    collected.add(
                        RawBoxLine(
                            text = r.text,
                            left = r.left,
                            top = r.top,
                            right = r.right,
                            bottom = r.bottom,
                            orientation = r.orientation,
                            confidence = r.confidence,
                            charCenterFracs = r.charCenterFracs
                        )
                    )
                }
            } else {
                // 长截图/高纵横比图片：保持原始全宽清晰度，按带重叠区的纵向滑窗逐块识别
                val tileHeight = (bmpW * 1.35f).roundToInt().coerceIn(1152, 1600)
                val stepY = (tileHeight - TILE_OVERLAP_PX).coerceAtLeast(512)
                var topY = 0
                while (topY < bmpH) {
                    val remaining = bmpH - topY
                    val curH = if (remaining <= tileHeight + 180) remaining else tileHeight
                    val hasTopCut = topY > 0
                    val hasBottomCut = (topY + curH) < bmpH
                    val tileBmp = Bitmap.createBitmap(bitmap, 0, topY, bmpW, curH)
                    try {
                        val tileResults = PpOcrV5Native.recognizeTile(tileBmp, targetSize = DET_TARGET_SIZE)
                        for (r in tileResults) {
                            val touchesCut = (hasTopCut && r.top <= 14f) ||
                                (hasBottomCut && r.bottom >= curH - 14f)
                            collected.add(
                                RawBoxLine(
                                    text = r.text,
                                    left = r.left,
                                    top = r.top + topY,
                                    right = r.right,
                                    bottom = r.bottom + topY,
                                    orientation = r.orientation,
                                    confidence = r.confidence,
                                    charCenterFracs = r.charCenterFracs,
                                    nearTileCutEdge = touchesCut
                                )
                            )
                        }
                    } finally {
                        if (tileBmp !== bitmap && !tileBmp.isRecycled) {
                            tileBmp.recycle()
                        }
                    }
                    if (topY + curH >= bmpH) break
                    topY += stepY
                }
            }

            if (collected.isEmpty()) return@withContext emptyList()

            val deduped = deduplicateOverlappingLines(collected)
            val ordered = sortLinesInReadingOrder(deduped)
            val wf = bmpW.toFloat()
            val hf = bmpH.toFloat()

            ordered.map { line ->
                OcrDetectedLine(
                    text = line.text,
                    leftFrac = (line.left / wf).coerceIn(0f, 1f),
                    topFrac = (line.top / hf).coerceIn(0f, 1f),
                    rightFrac = (line.right / wf).coerceIn(0f, 1f),
                    bottomFrac = (line.bottom / hf).coerceIn(0f, 1f),
                    orientation = line.orientation,
                    confidence = line.confidence,
                    charCenterFracs = line.charCenterFracs
                )
            }
        }

    internal fun deduplicateOverlappingLines(lines: List<RawBoxLine>): List<RawBoxLine> {
        if (lines.size <= 1) return lines
        // 优先保留未触碰切片割裂边缘、文本更完整且置信度更高的框
        val prioritized = lines.sortedWith(
            compareBy<RawBoxLine> { it.nearTileCutEdge }
                .thenByDescending { it.text.length }
                .thenByDescending { it.confidence }
        )
        val kept = ArrayList<RawBoxLine>(prioritized.size)
        for (cand in prioritized) {
            val cw = (cand.right - cand.left).coerceAtLeast(1f)
            val ch = (cand.bottom - cand.top).coerceAtLeast(1f)
            val isDuplicate = kept.any { k ->
                val kw = (k.right - k.left).coerceAtLeast(1f)
                val kh = (k.bottom - k.top).coerceAtLeast(1f)
                val interX = (min(cand.right, k.right) - max(cand.left, k.left)).coerceAtLeast(0f)
                val interY = (min(cand.bottom, k.bottom) - max(cand.top, k.top)).coerceAtLeast(0f)
                val yOverlapRatio = interY / min(ch, kh)
                val xOverlapRatio = interX / min(cw, kw)
                yOverlapRatio >= 0.55f && xOverlapRatio >= 0.52f
            }
            if (!isDuplicate) {
                kept.add(cand)
            }
        }
        return kept
    }

    internal fun sortLinesInReadingOrder(lines: List<RawBoxLine>): List<RawBoxLine> {
        return lines.sortedWith { a, b ->
            val ha = (a.bottom - a.top).coerceAtLeast(10f)
            val hb = (b.bottom - b.top).coerceAtLeast(10f)
            val avgH = (ha + hb) * 0.5f
            val centerYa = (a.top + a.bottom) * 0.5f
            val centerYb = (b.top + b.bottom) * 0.5f
            if (abs(centerYa - centerYb) <= avgH * 0.48f) {
                a.left.compareTo(b.left)
            } else {
                a.top.compareTo(b.top)
            }
        }
    }
}
