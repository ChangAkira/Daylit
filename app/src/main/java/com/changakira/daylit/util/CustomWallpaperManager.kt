package com.changakira.daylit.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * 见光主页与设置页自定义背景图片持久化管理器：
 * - 将用户选中的任意相册图片降采样至长边 <= 1920px 并转存到应用内部私有目录，
 *   彻底规避临时选择器 URI 重启后权限失效及超大原图反复解码引发的界面卡顿。
 */
object CustomWallpaperManager {
    private const val FILE_PREFIX = "custom_bg_"
    private const val MAX_DIMENSION_PX = 1920

    suspend fun importWallpaper(context: Context, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val decoded: Bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(appContext.contentResolver, sourceUri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val maxSide = max(w, h)
                    if (maxSide > MAX_DIMENSION_PX) {
                        val scale = MAX_DIMENSION_PX.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                decodeLegacyDownsampled(appContext, sourceUri)
            }
        }.getOrNull() ?: return@withContext null

        val outFile = File(appContext.filesDir, "${FILE_PREFIX}${System.currentTimeMillis()}.jpg")
        val saved = runCatching {
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                fos.flush()
            }
            true
        }.getOrDefault(false)
        decoded.recycle()

        if (!saved) {
            runCatching { outFile.delete() }
            return@withContext null
        }

        // 清理旧背景文件，保持私有目录干净
        cleanupOldFiles(appContext, keepFile = outFile)
        outFile.absolutePath
    }

    suspend fun clearWallpaper(context: Context) = withContext(Dispatchers.IO) {
        cleanupOldFiles(context.applicationContext, keepFile = null)
    }

    private fun cleanupOldFiles(context: Context, keepFile: File?) {
        runCatching {
            context.filesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(FILE_PREFIX) && (keepFile == null || f.absolutePath != keepFile.absolutePath)) {
                    f.delete()
                }
            }
        }
    }

    private fun decodeLegacyDownsampled(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        val w = boundsOpts.outWidth
        val h = boundsOpts.outHeight
        if (w <= 0 || h <= 0) return null
        var sample = 1
        while (max(w / sample, h / sample) > MAX_DIMENSION_PX) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }
}
