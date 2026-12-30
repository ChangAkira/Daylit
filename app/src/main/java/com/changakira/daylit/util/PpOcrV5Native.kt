package com.changakira.daylit.util

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.util.Log

/**
 * JNI 返回的单行像素坐标识别结果（构造函数签名必须与 `ppocrv5_jni.cpp` 保持严格一致）。
 */
class PpOcrV5LineResult(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val orientation: Int,
    val confidence: Float,
    val charCenterFracs: FloatArray
)

/**
 * 100% 开源（Apache-2.0 / BSD-3-Clause）端侧离线 PP-OCRv5 NCNN 原生推理桥接层。
 */
object PpOcrV5Native {
    private const val TAG = "PpOcrV5Native"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var libraryLoaded = false

    @Volatile
    private var modelInitialized = false

    private val initLock = Any()

    init {
        libraryLoaded = try {
            System.loadLibrary("daylit_ppocrv5")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "加载 libdaylit_ppocrv5.so 失败", t)
            false
        }
    }

    fun bindAppContext(context: Context) {
        appContext = context.applicationContext
    }

    fun ensureReady(context: Context? = appContext): Boolean {
        if (!libraryLoaded) return false
        if (modelInitialized) return true
        val ctx = context?.applicationContext ?: appContext ?: return false
        synchronized(initLock) {
            if (modelInitialized) return true
            val ok = runCatching {
                nativeInit(ctx.assets)
            }.onFailure { e ->
                Log.e(TAG, "初始化 PP-OCRv5 NCNN 模型失败", e)
            }.getOrDefault(false)
            modelInitialized = ok
            return ok
        }
    }

    fun recognizeTile(
        bitmap: Bitmap,
        targetSize: Int = 1184,
        context: Context? = appContext
    ): List<PpOcrV5LineResult> {
        if (!ensureReady(context)) return emptyList()
        val argbBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        }
        return try {
            nativeRecognizeBitmap(argbBitmap, targetSize)?.toList().orEmpty()
        } catch (t: Throwable) {
            Log.e(TAG, "PP-OCRv5 推理异常", t)
            emptyList()
        } finally {
            if (argbBitmap !== bitmap && !argbBitmap.isRecycled) {
                argbBitmap.recycle()
            }
        }
    }

    private external fun nativeInit(assetManager: AssetManager): Boolean

    private external fun nativeRecognizeBitmap(
        bitmap: Bitmap,
        targetSize: Int
    ): Array<PpOcrV5LineResult>?
}
