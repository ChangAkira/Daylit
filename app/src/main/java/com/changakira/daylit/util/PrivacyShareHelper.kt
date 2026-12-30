package com.changakira.daylit.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.changakira.daylit.data.model.PhotoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PrivacyExifSummary(
    val hasGps: Boolean = false,
    val deviceLabel: String? = null,
    val hasTimestamp: Boolean = false
) {
    val hasSensitiveMetadata: Boolean
        get() = hasGps || !deviceLabel.isNullOrBlank()
}

/**
 * 归一化（0f..1f）图像区域遮挡矩形，兼容任意缩放比例的预览画布与导出原图。
 */
data class NormalizedMaskRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun normalized(): NormalizedMaskRect {
        val l = min(left, right).coerceIn(0f, 1f)
        val r = max(left, right).coerceIn(0f, 1f)
        val t = min(top, bottom).coerceIn(0f, 1f)
        val b = max(top, bottom).coerceIn(0f, 1f)
        return NormalizedMaskRect(l, t, r, b)
    }

    val isNonTrivial: Boolean
        get() {
            val n = normalized()
            return (n.right - n.left) >= 0.008f && (n.bottom - n.top) >= 0.006f
        }
}

object PrivacyShareHelper {
    private const val SHARE_CACHE_DIR = "privacy_share"
    private const val STALE_CACHE_AGE_MS = 6 * 3600_000L
    private const val EXPORT_MAX_LONG_EDGE_PX = 2400

    private val SENSITIVE_EXIF_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
        "CameraOwnerName",
        "BodySerialNumber",
        "LensMake",
        "LensModel",
        "LensSerialNumber",
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED
    )

    suspend fun inspectPrivacyExif(context: Context, photo: PhotoInfo): PrivacyExifSummary =
        withContext(Dispatchers.IO) {
            if (photo.isVideo) return@withContext PrivacyExifSummary()
            runCatching {
                val uri = Uri.parse(photo.uri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val lat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)
                    val lon = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE)
                    val hasGps = !lat.isNullOrBlank() || !lon.isNullOrBlank()
                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                    val device = listOf(make, model)
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(" ")
                        .takeIf { it.isNotEmpty() }
                    val hasTime = !exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).isNullOrBlank() ||
                        !exif.getAttribute(ExifInterface.TAG_DATETIME).isNullOrBlank()
                    PrivacyExifSummary(
                        hasGps = hasGps,
                        deviceLabel = device,
                        hasTimestamp = hasTime
                    )
                } ?: PrivacyExifSummary()
            }.getOrDefault(PrivacyExifSummary())
        }

    /**
     * 生成隐私脱敏后的临时分享 URI（完全驻留于 `cacheDir/privacy_share`，不改动原图、不污染系统相册）。
     */
    suspend fun prepareShareUri(
        context: Context,
        photo: PhotoInfo,
        stripExif: Boolean,
        maskRects: List<NormalizedMaskRect>
    ): Uri? = withContext(Dispatchers.IO) {
        val validMasks = maskRects.map { it.normalized() }.filter { it.isNonTrivial }
        val srcUri = runCatching { Uri.parse(photo.uri) }.getOrNull() ?: return@withContext null
        if (photo.isVideo || (!stripExif && validMasks.isEmpty())) {
            return@withContext srcUri
        }

        val shareDir = File(context.cacheDir, SHARE_CACHE_DIR).apply { mkdirs() }
        cleanupStaleShareFiles(shareDir)
        val ts = System.currentTimeMillis()

        // 1. 无打码、仅剥离隐私 EXIF：优先原字节拷贝并就地清空 EXIF 标签（零画质损耗）；若非标准 JPEG 则回退重编码净图
        if (validMasks.isEmpty() && stripExif) {
            val isJpeg = photo.mimeType.contains("jpeg", ignoreCase = true) ||
                photo.mimeType.contains("jpg", ignoreCase = true) ||
                photo.displayName.endsWith(".jpg", ignoreCase = true) ||
                photo.displayName.endsWith(".jpeg", ignoreCase = true)
            if (isJpeg) {
                val cleanCopy = File(shareDir, "Daylit_Clean_$ts.jpg")
                val scrubbedInPlace = runCatching {
                    context.contentResolver.openInputStream(srcUri)?.use { input ->
                        FileOutputStream(cleanCopy).use { output ->
                            input.copyTo(output)
                        }
                    } ?: error("openInputStream returned null")
                    scrubExifTagsInFile(cleanCopy)
                    true
                }.getOrDefault(false)
                if (scrubbedInPlace && cleanCopy.exists() && cleanCopy.length() > 0L) {
                    return@withContext toFileProviderUri(context, cleanCopy)
                } else {
                    cleanCopy.delete()
                }
            }
        }

        // 2. 含有文字/涂抹打码或非 JPEG 格式净图导出：解码正向图像、绘制磨砂马赛克并输出零 EXIF 临时图
        val sourceBitmap = OcrImageDecoder.decodeUprightBitmap(
            context = context,
            uri = srcUri,
            maxLongEdgePx = EXPORT_MAX_LONG_EDGE_PX
        ) ?: return@withContext null

        val mutable = if (sourceBitmap.isMutable) {
            sourceBitmap
        } else {
            val copy = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
            if (copy !== sourceBitmap) sourceBitmap.recycle()
            copy ?: return@withContext null
        }

        try {
            if (validMasks.isNotEmpty()) {
                applyFrostedMosaicInPlace(mutable, validMasks)
            }
            val isPng = photo.mimeType.contains("png", ignoreCase = true) ||
                photo.displayName.endsWith(".png", ignoreCase = true)
            val ext = if (isPng && validMasks.isEmpty()) "png" else "jpg"
            val outFile = File(shareDir, "Daylit_Share_$ts.$ext")
            FileOutputStream(outFile).use { out ->
                val format = if (ext == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                mutable.compress(format, 94, out)
            }
            toFileProviderUri(context, outFile)
        } finally {
            if (!mutable.isRecycled) {
                mutable.recycle()
            }
        }
    }

    internal fun scrubExifTagsInFile(file: File) {
        val exif = ExifInterface(file.absolutePath)
        for (tag in SENSITIVE_EXIF_TAGS) {
            exif.setAttribute(tag, null)
        }
        exif.saveAttributes()
    }

    /**
     * 对指定归一化矩形区域施加不可逆的磨砂毛玻璃马赛克（降采样像素化 + 盒式柔化 + 轻微雾白蒙版），
     * 既确保微距文字与二维码彻底不可还原，又保持干净柔和的液态玻璃视觉质感。
     */
    internal fun applyFrostedMosaicInPlace(
        bitmap: Bitmap,
        masks: List<NormalizedMaskRect>
    ) {
        val bmpW = bitmap.width
        val bmpH = bitmap.height
        if (bmpW <= 2 || bmpH <= 2 || masks.isEmpty()) return

        val canvas = Canvas(bitmap)
        val padPx = (min(bmpW, bmpH) * 0.004f).roundToInt().coerceIn(2, 10)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(34, 248, 250, 255)
        }

        for (rawMask in masks) {
            val m = rawMask.normalized()
            val left = (m.left * bmpW - padPx).roundToInt().coerceIn(0, bmpW - 1)
            val top = (m.top * bmpH - padPx).roundToInt().coerceIn(0, bmpH - 1)
            val right = (m.right * bmpW + padPx).roundToInt().coerceIn(left + 1, bmpW)
            val bottom = (m.bottom * bmpH + padPx).roundToInt().coerceIn(top + 1, bmpH)
            val rw = right - left
            val rh = bottom - top
            if (rw < 2 || rh < 2) continue

            val blockSize = (min(bmpW, bmpH) / 42).coerceIn(10, 32)
            val smallW = (rw / blockSize).coerceAtLeast(2)
            val smallH = (rh / blockSize).coerceAtLeast(2)

            val crop = Bitmap.createBitmap(bitmap, left, top, rw, rh)
            val tiny = Bitmap.createScaledBitmap(crop, smallW, smallH, true)
            if (tiny !== crop) crop.recycle()

            // 对降采样网格做一轮邻域均值混合，彻底抹除高对比笔画单像素残影
            smoothTinyPixels(tiny)

            val dstRect = Rect(left, top, right, bottom)
            canvas.save()
            val radius = (min(rw, rh) * 0.18f).coerceAtMost(14f)
            val roundRect = RectF(dstRect)
            val clipPath = android.graphics.Path().apply {
                addRoundRect(roundRect, radius, radius, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(tiny, null, dstRect, paint)
            canvas.drawRect(roundRect, veilPaint)
            canvas.restore()
            tiny.recycle()
        }
    }

    private fun smoothTinyPixels(tiny: Bitmap) {
        val w = tiny.width
        val h = tiny.height
        if (w < 2 || h < 2) return
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        tiny.getPixels(src, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                var count = 0
                for (dy in -1..1) {
                    val ny = (y + dy).coerceIn(0, h - 1)
                    for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val px = src[ny * w + nx]
                        r += (px shr 16) and 0xFF
                        g += (px shr 8) and 0xFF
                        b += px and 0xFF
                        count++
                    }
                }
                dst[y * w + x] = (0xFF shl 24) or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
            }
        }
        tiny.setPixels(dst, 0, w, 0, 0, w, h)
    }

    fun launchShareChooser(
        context: Context,
        shareUri: Uri,
        isVideo: Boolean,
        chooserTitle: String,
        newTask: Boolean = false
    ) {
        runCatching {
            val mime = if (isVideo) "video/*" else "image/*"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, shareUri)
                clipData = ClipData.newRawUri("", shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (newTask) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        }
    }

    /**
     * 计算 `ContentScale.Fit` 模式下图片在给定画布尺寸内的真实渲染区域，用于手指点选/框选与归一化坐标互转。
     */
    fun computeFittedImageRect(
        canvasWidth: Float,
        canvasHeight: Float,
        imageWidth: Int,
        imageHeight: Int
    ): RectF {
        if (canvasWidth <= 0f || canvasHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) {
            return RectF(0f, 0f, canvasWidth.coerceAtLeast(1f), canvasHeight.coerceAtLeast(1f))
        }
        val scale = min(canvasWidth / imageWidth.toFloat(), canvasHeight / imageHeight.toFloat())
        val dw = imageWidth * scale
        val dh = imageHeight * scale
        val left = (canvasWidth - dw) * 0.5f
        val top = (canvasHeight - dh) * 0.5f
        return RectF(left, top, left + dw, top + dh)
    }

    private fun toFileProviderUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun cleanupStaleShareFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - STALE_CACHE_AGE_MS
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
    }
}
