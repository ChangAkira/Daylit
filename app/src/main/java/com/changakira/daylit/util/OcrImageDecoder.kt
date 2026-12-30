package com.changakira.daylit.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.changakira.daylit.data.model.PhotoInfo
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 面向端侧 PP-OCRv5 的短边保真图像解码器：
 * - 普通图片/长截图保持短边宽度 >= 1080px（最高支持长边 9600px 长截图配合纵向重叠切片），彻底根治长图按长边压缩导致的小字模糊；
 * - 自动读取并纠正 EXIF 旋转方向，统一输出 `ARGB_8888` 位图供 JNI 零拷贝读取。
 */
object OcrImageDecoder {
    private const val TARGET_OCR_SHORT_EDGE_PX = 1152
    private const val MAX_OCR_TALL_LONG_EDGE_PX = 9600
    private const val DEFAULT_UPRIGHT_MAX_LONG_EDGE_PX = 1440

    fun decodeForOcr(context: Context, photo: PhotoInfo): Bitmap? {
        val uri = runCatching { Uri.parse(photo.uri) }.getOrNull() ?: return null
        return if (photo.isVideo) {
            decodeVideoFirstFrame(context, uri)
        } else {
            decodeShortEdgePreservingForOcr(context, uri)
        }
    }

    private fun decodeShortEdgePreservingForOcr(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
        }.onFailure { return null }

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val srcShort = min(srcW, srcH)
        val srcLong = max(srcW, srcH)

        var sampleSize = 1
        while (
            (srcShort / (sampleSize * 2)) >= TARGET_OCR_SHORT_EDGE_PX ||
            (srcLong / sampleSize) > MAX_OCR_TALL_LONG_EDGE_PX * 2
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        val rotation = readExifRotation(context, uri)
        val curShort = min(raw.width, raw.height).coerceAtLeast(1)
        val curLong = max(raw.width, raw.height).coerceAtLeast(1)

        val scaleByShort = if (curShort > TARGET_OCR_SHORT_EDGE_PX) {
            TARGET_OCR_SHORT_EDGE_PX.toFloat() / curShort.toFloat()
        } else {
            1f
        }
        val scaleByLongCap = if (curLong * scaleByShort > MAX_OCR_TALL_LONG_EDGE_PX) {
            MAX_OCR_TALL_LONG_EDGE_PX.toFloat() / curLong.toFloat()
        } else {
            scaleByShort
        }
        val scale = scaleByLongCap.coerceIn(0.05f, 1f)

        if (rotation == 0 && scale >= 0.999f && raw.config == Bitmap.Config.ARGB_8888) {
            return raw
        }
        val matrix = Matrix().apply {
            if (scale < 0.999f) {
                postScale(scale, scale)
            }
            if (rotation != 0) {
                postRotate(rotation.toFloat())
            }
        }
        return runCatching {
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed !== raw) {
                raw.recycle()
            }
            if (transformed.config == Bitmap.Config.ARGB_8888) {
                transformed
            } else {
                val argb = transformed.copy(Bitmap.Config.ARGB_8888, false)
                transformed.recycle()
                argb
            }
        }.getOrElse { raw }
    }

    fun decodeUprightBitmap(
        context: Context,
        uri: Uri,
        maxLongEdgePx: Int = DEFAULT_UPRIGHT_MAX_LONG_EDGE_PX
    ): Bitmap? {
        val targetMax = maxLongEdgePx.coerceAtLeast(256)
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
        }.onFailure { return null }

        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while (max(srcW / sampleSize, srcH / sampleSize) > targetMax * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        val rotation = readExifRotation(context, uri)
        val curLong = max(raw.width, raw.height)
        val scale = if (curLong > targetMax) {
            targetMax.toFloat() / curLong.toFloat()
        } else {
            1f
        }
        if (rotation == 0 && scale >= 0.999f) {
            return raw
        }
        val matrix = Matrix().apply {
            if (scale < 0.999f) {
                postScale(scale, scale)
            }
            if (rotation != 0) {
                postRotate(rotation.toFloat())
            }
        }
        return runCatching {
            val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (transformed !== raw) {
                raw.recycle()
            }
            transformed
        }.getOrElse { raw }
    }

    private fun readExifRotation(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    private fun decodeVideoFirstFrame(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    DEFAULT_UPRIGHT_MAX_LONG_EDGE_PX,
                    DEFAULT_UPRIGHT_MAX_LONG_EDGE_PX
                ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return null

            val curLong = max(raw.width, raw.height)
            val scaled = if (curLong <= DEFAULT_UPRIGHT_MAX_LONG_EDGE_PX) {
                raw
            } else {
                val ratio = DEFAULT_UPRIGHT_MAX_LONG_EDGE_PX.toFloat() / curLong.toFloat()
                val nw = (raw.width * ratio).roundToInt().coerceAtLeast(1)
                val nh = (raw.height * ratio).roundToInt().coerceAtLeast(1)
                val s = Bitmap.createScaledBitmap(raw, nw, nh, true)
                if (s !== raw) raw.recycle()
                s
            }
            if (scaled.config == Bitmap.Config.ARGB_8888) {
                scaled
            } else {
                val argb = scaled.copy(Bitmap.Config.ARGB_8888, false)
                scaled.recycle()
                argb
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
