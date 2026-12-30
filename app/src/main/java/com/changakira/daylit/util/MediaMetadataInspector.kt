package com.changakira.daylit.util

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.changakira.daylit.data.model.PhotoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 100% 本地离线媒体深度元数据摘要（参考 Aves Gallery 信息页结构，零网络请求）。
 */
data class DetailedMediaMetadata(
    val displayName: String = "",
    val fullPath: String? = null,
    val albumName: String = "",
    val mimeType: String? = null,
    val fileSizeBytes: Long = 0L,
    val fileSizeLabel: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val resolutionSummary: String? = null,
    val dateTakenLabel: String? = null,
    val dateModifiedLabel: String? = null,
    // 相机与拍摄参数（图片 EXIF）
    val cameraModel: String? = null,
    val lensModel: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: String? = null,
    val focalLengthDetail: String? = null,
    val focalLengthShort: String? = null,
    val exposureBias: String? = null,
    val meteringModeCode: Int? = null,
    val flashBitmask: Int? = null,
    val exposureProgramCode: Int? = null,
    val whiteBalanceCode: Int? = null,
    val colorSpaceLabel: String? = null,
    val orientationCode: Int? = null,
    val software: String? = null,
    // 视频与音轨流参数（视频）
    val durationLabel: String? = null,
    val overallBitrateLabel: String? = null,
    val frameRateLabel: String? = null,
    val videoCodecLabel: String? = null,
    val hdrStandardLabel: String? = null,
    val videoRotationDeg: Int? = null,
    val audioCodecLabel: String? = null,
    val audioSampleRateLabel: String? = null,
    val audioChannelCount: Int? = null,
    // 地理位置（本地 EXIF / ISO-6709 坐标，零联网）
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null
) {
    val hasQuickCameraStrip: Boolean
        get() = !aperture.isNullOrBlank() ||
            !shutterSpeed.isNullOrBlank() ||
            !iso.isNullOrBlank() ||
            !focalLengthShort.isNullOrBlank()

    val hasCameraSection: Boolean
        get() = !cameraModel.isNullOrBlank() ||
            !lensModel.isNullOrBlank() ||
            !focalLengthDetail.isNullOrBlank() ||
            !exposureBias.isNullOrBlank() ||
            meteringModeCode != null ||
            flashBitmask != null ||
            exposureProgramCode != null ||
            whiteBalanceCode != null ||
            !colorSpaceLabel.isNullOrBlank() ||
            orientationCode != null ||
            !software.isNullOrBlank()

    val hasVideoSection: Boolean
        get() = !durationLabel.isNullOrBlank() ||
            !overallBitrateLabel.isNullOrBlank() ||
            !frameRateLabel.isNullOrBlank() ||
            !videoCodecLabel.isNullOrBlank() ||
            !hdrStandardLabel.isNullOrBlank() ||
            videoRotationDeg != null ||
            !audioCodecLabel.isNullOrBlank() ||
            !audioSampleRateLabel.isNullOrBlank() ||
            audioChannelCount != null

    val hasLocation: Boolean
        get() = latitude != null && longitude != null
}

object MediaMetadataInspector {

    suspend fun inspect(context: Context, photo: PhotoInfo): DetailedMediaMetadata =
        withContext(Dispatchers.IO) {
            val uri = runCatching { Uri.parse(photo.uri) }.getOrNull()
            var displayName = photo.displayName
            var mimeType = photo.mimeType.takeIf { it.isNotBlank() }
            var sizeBytes = photo.size.coerceAtLeast(0L)
            var width = photo.width
            var height = photo.height
            var fullPath: String? = null
            var mediaStoreDateTakenMs = 0L
            var mediaStoreModifiedMs = normalizeEpochMillis(photo.dateModified.takeIf { it > 0L } ?: photo.dateAdded)
            var durationMs = photo.durationMs

            // 1. 查询 MediaStore 精确路径、MIME、字节数与拍摄时间
            if (uri != null) {
                runCatching {
                    val cols = buildList {
                        add(MediaStore.MediaColumns.DISPLAY_NAME)
                        add(MediaStore.MediaColumns.MIME_TYPE)
                        add(MediaStore.MediaColumns.SIZE)
                        add(MediaStore.MediaColumns.WIDTH)
                        add(MediaStore.MediaColumns.HEIGHT)
                        add(MediaStore.MediaColumns.DATE_MODIFIED)
                        add(MediaStore.MediaColumns.DATE_TAKEN)
                        @Suppress("DEPRECATION")
                        add(MediaStore.MediaColumns.DATA)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.MediaColumns.RELATIVE_PATH)
                        }
                    }.toTypedArray()

                    context.contentResolver.query(uri, cols, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            fun str(col: String): String? {
                                val idx = cursor.getColumnIndex(col)
                                return if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                            }
                            fun lng(col: String): Long {
                                val idx = cursor.getColumnIndex(col)
                                return if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else 0L
                            }
                            fun intVal(col: String): Int {
                                val idx = cursor.getColumnIndex(col)
                                return if (idx >= 0 && !cursor.isNull(idx)) cursor.getInt(idx) else 0
                            }
                            str(MediaStore.MediaColumns.DISPLAY_NAME)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            str(MediaStore.MediaColumns.MIME_TYPE)?.takeIf { it.isNotBlank() }?.let { mimeType = it }
                            lng(MediaStore.MediaColumns.SIZE).takeIf { it > 0L }?.let { sizeBytes = it }
                            val cw = intVal(MediaStore.MediaColumns.WIDTH)
                            val ch = intVal(MediaStore.MediaColumns.HEIGHT)
                            if (cw > 0 && ch > 0) {
                                width = cw
                                height = ch
                            }
                            val modSec = lng(MediaStore.MediaColumns.DATE_MODIFIED)
                            if (modSec > 0L) mediaStoreModifiedMs = normalizeEpochMillis(modSec)
                            val taken = lng(MediaStore.MediaColumns.DATE_TAKEN)
                            if (taken > 0L) mediaStoreDateTakenMs = normalizeEpochMillis(taken)

                            @Suppress("DEPRECATION")
                            val dataPath = str(MediaStore.MediaColumns.DATA)?.takeIf { it.isNotBlank() }
                            val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                str(MediaStore.MediaColumns.RELATIVE_PATH)?.takeIf { it.isNotBlank() }
                            } else null
                            fullPath = dataPath ?: if (!relPath.isNullOrBlank() && displayName.isNotBlank()) {
                                "/storage/emulated/0/${relPath.trimStart('/').trimEnd('/')}/$displayName"
                            } else null
                        }
                    }
                }
            }

            // 图片参数容器
            var exifDateTakenLabel: String? = null
            var cameraModel: String? = null
            var lensModel: String? = null
            var aperture: String? = null
            var shutterSpeed: String? = null
            var iso: String? = null
            var focalLengthDetail: String? = null
            var focalLengthShort: String? = null
            var exposureBias: String? = null
            var meteringModeCode: Int? = null
            var flashBitmask: Int? = null
            var exposureProgramCode: Int? = null
            var whiteBalanceCode: Int? = null
            var colorSpaceLabel: String? = null
            var orientationCode: Int? = null
            var software: String? = null

            // 视频参数容器
            var overallBitrateLabel: String? = null
            var frameRateLabel: String? = null
            var videoCodecLabel: String? = null
            var hdrStandardLabel: String? = null
            var videoRotationDeg: Int? = null
            var audioCodecLabel: String? = null
            var audioSampleRateLabel: String? = null
            var audioChannelCount: Int? = null

            // GPS 坐标容器
            var latitude: Double? = null
            var longitude: Double? = null
            var altitudeMeters: Double? = null

            if (uri != null && !photo.isVideo) {
                // 2A. BitmapFactory 兜底尺寸 + 精准色彩空间（API 26+）
                var bitmapColorSpaceName: String? = null
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        width = opts.outWidth
                        height = opts.outHeight
                    }
                    if (mimeType.isNullOrBlank() && !opts.outMimeType.isNullOrBlank()) {
                        mimeType = opts.outMimeType
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        bitmapColorSpaceName = opts.outColorSpace?.name?.takeIf { it.isNotBlank() }
                    }
                }

                // 2B. 读取图片 EXIF
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val exif = ExifInterface(stream)

                        val orient = exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_UNDEFINED
                        )
                        if (orient != ExifInterface.ORIENTATION_UNDEFINED) {
                            orientationCode = orient
                            if (orient == ExifInterface.ORIENTATION_ROTATE_90 ||
                                orient == ExifInterface.ORIENTATION_ROTATE_270 ||
                                orient == ExifInterface.ORIENTATION_TRANSPOSE ||
                                orient == ExifInterface.ORIENTATION_TRANSVERSE
                            ) {
                                // 若尺寸来自 BitmapFactory（未旋转原像素），交换宽高以呈现真实正向画幅
                                if (width > 0 && height > 0 && photo.width > 0 && photo.height > 0 &&
                                    width == photo.height && height == photo.width
                                ) {
                                    // 已经是正向，保持
                                } else if (width > 0 && height > 0) {
                                    val tmp = width
                                    width = height
                                    height = tmp
                                }
                            }
                        }

                        // 拍摄时间（EXIF DateTimeOriginal + SubSec + Offset）
                        val rawDt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                        if (!rawDt.isNullOrBlank()) {
                            val subSec = exif.getAttribute("SubSecTimeOriginal")
                                ?.trim()?.takeIf { it.isNotEmpty() }
                            val offset = exif.getAttribute("OffsetTimeOriginal")
                                ?.trim()?.takeIf { it.isNotEmpty() }
                            exifDateTakenLabel = formatExifDateTime(rawDt, subSec, offset)
                        }

                        val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                        val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                        cameraModel = mergeBrandAndModel(make, model)

                        val lensMake = exif.getAttribute("LensMake")
                        val lensName = exif.getAttribute("LensModel")
                        lensModel = mergeBrandAndModel(lensMake, lensName)

                        val fNum = parseRational(exif.getAttribute(ExifInterface.TAG_F_NUMBER))
                        if (fNum != null && fNum > 0.0) {
                            aperture = "f/${formatCompactDecimal(fNum, maxDecimals = 2)}"
                        }

                        val expTime = parseRational(exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME))
                        if (expTime != null && expTime > 0.0) {
                            shutterSpeed = formatShutterSpeed(expTime)
                        }

                        @Suppress("DEPRECATION")
                        val isoRaw = exif.getAttribute("PhotographicSensitivity")
                            ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
                        val isoInt = isoRaw?.trim()?.substringBefore(',')?.trim()?.toIntOrNull()
                        if (isoInt != null && isoInt > 0) {
                            iso = "ISO $isoInt"
                        }

                        val focalMm = parseRational(exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH))
                        val focal35 = exif.getAttributeInt("FocalLengthIn35mmFilm", -1).takeIf { it > 0 }
                        if (focalMm != null && focalMm > 0.0) {
                            val mmStr = "${formatCompactDecimal(focalMm, maxDecimals = 2)} mm"
                            focalLengthDetail = if (focal35 != null) "$mmStr (${focal35} mm eq.)" else mmStr
                            focalLengthShort = if (focal35 != null) "${focal35} mm" else mmStr
                        } else if (focal35 != null) {
                            focalLengthDetail = "${focal35} mm eq."
                            focalLengthShort = "${focal35} mm"
                        }

                        val expBias = parseRational(exif.getAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE))
                        if (expBias != null) {
                            val rounded = (expBias * 10.0).roundToInt() / 10.0
                            exposureBias = when {
                                abs(rounded) < 0.05 -> "0 EV"
                                rounded > 0.0 -> "+${formatCompactDecimal(rounded, 1)} EV"
                                else -> "${formatCompactDecimal(rounded, 1)} EV"
                            }
                        }

                        val metering = exif.getAttributeInt(ExifInterface.TAG_METERING_MODE, -1)
                        if (metering > 0) meteringModeCode = metering

                        val flashVal = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1)
                        if (flashVal >= 0) flashBitmask = flashVal

                        val expProg = exif.getAttributeInt("ExposureProgram", -1)
                        if (expProg > 0) exposureProgramCode = expProg

                        val wb = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
                        if (wb == 0 || wb == 1) whiteBalanceCode = wb

                        val exifCs = exif.getAttributeInt(ExifInterface.TAG_COLOR_SPACE, -1)
                        colorSpaceLabel = when {
                            !bitmapColorSpaceName.isNullOrBlank() -> bitmapColorSpaceName
                            exifCs == 1 -> "sRGB"
                            exifCs == 65535 -> "Uncalibrated (Display P3 / Adobe RGB)"
                            else -> null
                        }

                        software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim()?.takeIf { it.isNotEmpty() }

                        val latLng = FloatArray(2)
                        @Suppress("DEPRECATION")
                        if (exif.getLatLong(latLng)) {
                            val lat = latLng[0].toDouble()
                            val lng = latLng[1].toDouble()
                            if (isValidLatLng(lat, lng)) {
                                latitude = lat
                                longitude = lng
                                val alt = exif.getAltitude(Double.NaN)
                                if (!alt.isNaN() && alt.isFinite()) {
                                    altitudeMeters = alt
                                }
                            }
                        }
                    }
                }
                if (colorSpaceLabel.isNullOrBlank() && !bitmapColorSpaceName.isNullOrBlank()) {
                    colorSpaceLabel = bitmapColorSpaceName
                }
            } else if (uri != null && photo.isVideo) {
                // 2C. 读取视频 MediaMetadataRetriever + MediaExtractor 轨道流详情
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val vw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val vh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rot != 0) videoRotationDeg = rot
                    if (vw > 0 && vh > 0) {
                        if (rot == 90 || rot == 270) {
                            width = vh
                            height = vw
                        } else {
                            width = vw
                            height = vh
                        }
                    }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        ?.takeIf { it > 0L }?.let { durationMs = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                        ?.takeIf { it.isNotBlank() }?.let { if (mimeType.isNullOrBlank()) mimeType = it }

                    val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                    if (bitrate != null && bitrate > 0L) {
                        overallBitrateLabel = formatBitrate(bitrate)
                    }
                    val capFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                        ?.toDoubleOrNull()
                    if (capFps != null && capFps > 0.0) {
                        frameRateLabel = "${formatCompactDecimal(capFps, 2)} fps"
                    }
                    val locRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
                    parseIso6709Location(locRaw)?.let { (lat, lng) ->
                        latitude = lat
                        longitude = lng
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { retriever.release() }
                }

                // 遍历轨道获取精准音视频编码、帧率、HDR 标准、采样率、声道数
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, uri, null)
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (trackMime.startsWith("video/") && videoCodecLabel == null) {
                            videoCodecLabel = mapVideoCodecName(trackMime)
                            if (frameRateLabel == null && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                                val fps = runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE).toDouble() }
                                    .getOrElse {
                                        runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble() }
                                            .getOrDefault(0.0)
                                    }
                                if (fps > 0.0) {
                                    frameRateLabel = "${formatCompactDecimal(fps, 2)} fps"
                                }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                val colorStd = if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) {
                                    runCatching { format.getInteger(MediaFormat.KEY_COLOR_STANDARD) }.getOrDefault(-1)
                                } else -1
                                val colorTransfer = if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                                    runCatching { format.getInteger(MediaFormat.KEY_COLOR_TRANSFER) }.getOrDefault(-1)
                                } else -1
                                hdrStandardLabel = when {
                                    trackMime.equals("video/dolby-vision", ignoreCase = true) -> "Dolby Vision HDR"
                                    colorTransfer == MediaFormat.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ · BT.2020)"
                                    colorTransfer == MediaFormat.COLOR_TRANSFER_HLG -> "HDR (HLG · BT.2020)"
                                    colorStd == MediaFormat.COLOR_STANDARD_BT2020 -> "HDR (BT.2020)"
                                    else -> null
                                }
                            }
                        } else if (trackMime.startsWith("audio/") && audioCodecLabel == null) {
                            audioCodecLabel = mapAudioCodecName(trackMime)
                            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                val hz = runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(0)
                                if (hz > 0) {
                                    audioSampleRateLabel = String.format(Locale.US, "%.1f kHz", hz / 1000.0)
                                }
                            }
                            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                val ch = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(0)
                                if (ch > 0) audioChannelCount = ch
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { extractor.release() }
                }
            }

            // 3. 拼装综合画幅行与时间行
            val resolutionSummary = buildResolutionSummary(width, height)
            val dateTakenLabel = exifDateTakenLabel
                ?: mediaStoreDateTakenMs.takeIf { it > 0L }?.let { formatTimestamp(it) }
            val dateModifiedLabel = mediaStoreModifiedMs.takeIf { it > 0L }?.let { formatTimestamp(it) }
                ?.takeIf { it != dateTakenLabel }
            val durationLabel = if (photo.isVideo && durationMs > 0L) {
                formatPreciseDuration(durationMs)
            } else null

            DetailedMediaMetadata(
                displayName = displayName,
                fullPath = fullPath,
                albumName = photo.albumName,
                mimeType = mimeType,
                fileSizeBytes = sizeBytes,
                fileSizeLabel = formatExactFileSize(sizeBytes),
                width = width,
                height = height,
                resolutionSummary = resolutionSummary,
                dateTakenLabel = dateTakenLabel,
                dateModifiedLabel = dateModifiedLabel,
                cameraModel = cameraModel,
                lensModel = lensModel,
                aperture = aperture,
                shutterSpeed = shutterSpeed,
                iso = iso,
                focalLengthDetail = focalLengthDetail,
                focalLengthShort = focalLengthShort,
                exposureBias = exposureBias,
                meteringModeCode = meteringModeCode,
                flashBitmask = flashBitmask,
                exposureProgramCode = exposureProgramCode,
                whiteBalanceCode = whiteBalanceCode,
                colorSpaceLabel = colorSpaceLabel,
                orientationCode = orientationCode,
                software = software,
                durationLabel = durationLabel,
                overallBitrateLabel = overallBitrateLabel,
                frameRateLabel = frameRateLabel,
                videoCodecLabel = videoCodecLabel,
                hdrStandardLabel = hdrStandardLabel,
                videoRotationDeg = videoRotationDeg,
                audioCodecLabel = audioCodecLabel,
                audioSampleRateLabel = audioSampleRateLabel,
                audioChannelCount = audioChannelCount,
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = altitudeMeters
            )
        }

    // ---- 纯函数格式化与解析工具（供单元测试直接覆盖）----

    internal fun formatShutterSpeed(seconds: Double): String {
        if (seconds <= 0.0 || !seconds.isFinite()) return ""
        return if (seconds < 0.995) {
            val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
            "1/$denom s"
        } else {
            "${formatCompactDecimal(seconds, maxDecimals = 2)} s"
        }
    }

    internal fun formatAspectRatio(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return ""
        val g = gcd(width, height)
        val rw = width / g
        val rh = height / g
        if (rw <= 25 && rh <= 25) {
            return "$rw:$rh"
        }
        // 对于手机全面屏截图等约分后数字较大的长宽比，提供清晰的归一小数比（如 9:19.5 或 2.17:1）
        val longSide = maxOf(width, height).toDouble()
        val shortSide = minOf(width, height).toDouble()
        val ratio = longSide / shortSide
        val formattedRatio = formatCompactDecimal(ratio, maxDecimals = 2)
        return if (width >= height) "$formattedRatio:1" else "1:$formattedRatio"
    }

    internal fun buildResolutionSummary(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return null
        val mp = (width.toLong() * height.toLong()) / 1_000_000.0
        val mpPart = if (mp >= 0.1) String.format(Locale.US, "%.1f MP", mp) else null
        val ratioPart = formatAspectRatio(width, height).takeIf { it.isNotBlank() }
        return listOfNotNull("$width × $height", mpPart, ratioPart).joinToString(" · ")
    }

    internal fun formatExactFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val human = when {
            bytes >= 1024L * 1024L * 1024L ->
                String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
            bytes >= 1024L * 1024L ->
                String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L ->
                String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
        return if (bytes >= 1024L) {
            val grouped = DecimalFormat("#,###", DecimalFormatSymbols(Locale.US)).format(bytes)
            "$human ($grouped B)"
        } else {
            human
        }
    }

    internal fun parseIso6709Location(raw: String?): Pair<Double, Double>? {
        if (raw.isNullOrBlank()) return null
        val regex = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)(?:[+-]\d+(?:\.\d+)?)?/?$""")
        val match = regex.find(raw.trim()) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        if (!isValidLatLng(lat, lng)) return null
        return lat to lng
    }

    internal fun formatCoordinatesDms(lat: Double, lng: Double): String {
        fun part(value: Double, posHemisphere: Char, negHemisphere: Char): String {
            val hemi = if (value >= 0.0) posHemisphere else negHemisphere
            val absVal = abs(value)
            val deg = floor(absVal).toInt()
            val minFloat = (absVal - deg) * 60.0
            val min = floor(minFloat).toInt()
            val sec = (minFloat - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f\"%c", deg, min, sec, hemi)
        }
        return "${part(lat, 'N', 'S')}, ${part(lng, 'E', 'W')}"
    }

    internal fun formatCoordinatesDd(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.6f, %.6f", lat, lng)

    /**
     * 生成本地离线跳转地图 App 的候选 URI 列表（零网络权限）：
     * 1. 高德地图 `androidamap://viewMap?...&dev=1`（`dev=1` 声明输入为 EXIF 原始 WGS84 坐标，高德端内自动完成 GCJ-02 纠偏并直接落点标针）；
     * 2. 百度地图 `baidumap://map/marker?...&coord_type=wgs84`（端内自动完成 BD-09 纠偏落点）；
     * 3. 通用标准 `geo:lat,lng?q=lat,lng`（纯数字经纬度，不拼接括号文件名，避免第三方地图误当关键字文本搜索）。
     */
    internal fun buildMapViewUris(lat: Double, lng: Double, label: String): List<String> {
        val latStr = String.format(Locale.US, "%.6f", lat)
        val lngStr = String.format(Locale.US, "%.6f", lng)
        val cleanLabel = label.trim().ifBlank { "$latStr,$lngStr" }
        val encodedLabel = java.net.URLEncoder.encode(cleanLabel, "UTF-8")
        return listOf(
            "androidamap://viewMap?sourceApplication=Daylit&poiname=$encodedLabel&lat=$latStr&lon=$lngStr&dev=1",
            "baidumap://map/marker?location=$latStr,$lngStr&title=$encodedLabel&content=$latStr,$lngStr&coord_type=wgs84&src=com.changakira.daylit",
            "geo:$latStr,$lngStr?q=$latStr,$lngStr"
        )
    }

    internal fun mergeBrandAndModel(make: String?, model: String?): String? {
        val cleanMake = make?.trim().orEmpty()
        val cleanModel = model?.trim().orEmpty()
        return when {
            cleanMake.isEmpty() && cleanModel.isEmpty() -> null
            cleanMake.isEmpty() -> cleanModel
            cleanModel.isEmpty() -> cleanMake
            cleanModel.startsWith(cleanMake, ignoreCase = true) -> cleanModel
            else -> "$cleanMake $cleanModel"
        }
    }

    internal fun parseRational(raw: String?): Double? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        val slash = s.indexOf('/')
        return if (slash > 0) {
            val num = s.substring(0, slash).trim().toDoubleOrNull() ?: return null
            val den = s.substring(slash + 1).trim().toDoubleOrNull() ?: return null
            if (den == 0.0) null else num / den
        } else {
            s.toDoubleOrNull()
        }
    }

    private fun formatExifDateTime(rawDt: String, subSec: String?, offset: String?): String {
        val trimmed = rawDt.trim()
        // EXIF 标准格式为 "2026:12:30 10:25:18" -> 转为 "2026-12-30 10:25:18"
        val normalized = if (trimmed.length >= 10 && trimmed[4] == ':' && trimmed[7] == ':') {
            trimmed.substring(0, 4) + "-" + trimmed.substring(5, 7) + "-" + trimmed.substring(8)
        } else {
            trimmed
        }
        val sb = StringBuilder(normalized)
        if (!subSec.isNullOrBlank()) {
            sb.append('.').append(subSec.take(3))
        }
        if (!offset.isNullOrBlank()) {
            sb.append(" (UTC").append(offset).append(')')
        }
        return sb.toString()
    }

    private fun formatTimestamp(millis: Long): String {
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))
        }.getOrDefault("")
    }

    private fun normalizeEpochMillis(raw: Long): Long {
        if (raw <= 0L) return 0L
        return if (raw < 100_000_000_000L) raw * 1000L else raw
    }

    private fun formatBitrate(bps: Long): String = when {
        bps >= 1_000_000L -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
        bps >= 1_000L -> String.format(Locale.US, "%d kbps", (bps / 1_000L).coerceAtLeast(1L))
        else -> "$bps bps"
    }

    private fun formatPreciseDuration(durationMs: Long): String {
        val base = PhotoInfo.formatDuration(durationMs)
        val remMs = (durationMs % 1000L).coerceAtLeast(0L)
        return if (durationMs < 60_000L && remMs > 0L) {
            "$base.${remMs / 100}"
        } else {
            base
        }
    }

    private fun mapVideoCodecName(mime: String): String = when (mime.lowercase(Locale.US)) {
        "video/hevc" -> "HEVC (H.265)"
        "video/avc" -> "AVC (H.264)"
        "video/av01" -> "AV1"
        "video/dolby-vision" -> "Dolby Vision"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/mp4v-es" -> "MPEG-4"
        else -> mime.substringAfter("video/").uppercase(Locale.US)
    }

    private fun mapAudioCodecName(mime: String): String = when (mime.lowercase(Locale.US)) {
        "audio/mp4a-latm" -> "AAC"
        "audio/opus" -> "Opus"
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/vorbis" -> "Vorbis"
        "audio/3gpp" -> "AMR-NB"
        "audio/amr-wb" -> "AMR-WB"
        "audio/raw" -> "PCM"
        else -> mime.substringAfter("audio/").uppercase(Locale.US)
    }

    private fun isValidLatLng(lat: Double, lng: Double): Boolean {
        if (!lat.isFinite() || !lng.isFinite()) return false
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) return false
        if (abs(lat) < 1e-6 && abs(lng) < 1e-6) return false
        return true
    }

    private fun formatCompactDecimal(value: Double, maxDecimals: Int): String {
        val pattern = if (maxDecimals <= 0) "#" else "#." + "#".repeat(maxDecimals)
        return DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(value)
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x.coerceAtLeast(1)
    }
}
