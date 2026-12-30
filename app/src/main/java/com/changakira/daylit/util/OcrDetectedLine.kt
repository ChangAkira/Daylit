package com.changakira.daylit.util

import kotlin.math.abs

/**
 * 端侧离线 PP-OCRv5 识别出的单行文字及其相对于正向图像宽高的归一化包围盒（0f..1f）与逐字符步进位置。
 */
data class OcrDetectedLine(
    val text: String,
    val leftFrac: Float,
    val topFrac: Float,
    val rightFrac: Float,
    val bottomFrac: Float,
    val orientation: Int = 0,
    val confidence: Float = 1f,
    val charCenterFracs: FloatArray = FloatArray(0)
) {
    val widthFrac: Float
        get() = (rightFrac - leftFrac).coerceAtLeast(0f)

    val heightFrac: Float
        get() = (bottomFrac - topFrac).coerceAtLeast(0f)

    /**
     * 计算当前行内子串区间 `[startIdx, endExclusive)` 对应的精确归一化包围盒，
     * 优先依据 PP-OCRv5 CTC 时间步中心比值定位，使跨空格/混排字母与汉字的行内选字严丝合缝。
     */
    fun subRangeRect(startIdx: Int, endExclusive: Int): NormalizedMaskRect {
        val len = text.length
        if (len <= 0) {
            return NormalizedMaskRect(leftFrac, topFrac, rightFrac, bottomFrac)
        }
        val s = startIdx.coerceIn(0, len - 1)
        val e = endExclusive.coerceIn(s + 1, len)
        if (s == 0 && e == len) {
            return NormalizedMaskRect(leftFrac, topFrac, rightFrac, bottomFrac)
        }

        val hasCtcCenters = charCenterFracs.size == len
        val startRatio: Float
        val endRatio: Float
        if (hasCtcCenters) {
            startRatio = if (s == 0) {
                0f
            } else {
                ((charCenterFracs[s - 1] + charCenterFracs[s]) * 0.5f).coerceIn(0f, 1f)
            }
            endRatio = if (e >= len) {
                1f
            } else {
                ((charCenterFracs[e - 1] + charCenterFracs[e]) * 0.5f).coerceIn(startRatio, 1f)
            }
        } else {
            startRatio = s.toFloat() / len.toFloat()
            endRatio = e.toFloat() / len.toFloat()
        }

        return if (orientation == 1) {
            NormalizedMaskRect(
                left = leftFrac,
                top = topFrac + heightFrac * startRatio,
                right = rightFrac,
                bottom = topFrac + heightFrac * endRatio
            )
        } else {
            NormalizedMaskRect(
                left = leftFrac + widthFrac * startRatio,
                top = topFrac,
                right = leftFrac + widthFrac * endRatio,
                bottom = bottomFrac
            )
        }
    }

    /**
     * 将图像归一化触点 `(normX, normY)` 映射为行内最近的字符索引 `0 .. text.length - 1`。
     */
    fun nearestCharIndex(normX: Float, normY: Float): Int {
        val len = text.length
        if (len <= 1) return 0
        val ratio = if (orientation == 1) {
            if (heightFrac <= 1e-5f) 0f else ((normY - topFrac) / heightFrac).coerceIn(0f, 1f)
        } else {
            if (widthFrac <= 1e-5f) 0f else ((normX - leftFrac) / widthFrac).coerceIn(0f, 1f)
        }
        if (charCenterFracs.size == len) {
            var bestIdx = 0
            var bestDist = Float.MAX_VALUE
            for (i in 0 until len) {
                val d = abs(charCenterFracs[i] - ratio)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                }
            }
            return bestIdx
        }
        return (ratio * len).toInt().coerceIn(0, len - 1)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OcrDetectedLine) return false
        return text == other.text &&
            leftFrac == other.leftFrac &&
            topFrac == other.topFrac &&
            rightFrac == other.rightFrac &&
            bottomFrac == other.bottomFrac &&
            orientation == other.orientation
    }

    override fun hashCode(): Int {
        var result = text.hashCode()
        result = 31 * result + leftFrac.hashCode()
        result = 31 * result + topFrac.hashCode()
        result = 31 * result + rightFrac.hashCode()
        result = 31 * result + bottomFrac.hashCode()
        result = 31 * result + orientation
        return result
    }
}
