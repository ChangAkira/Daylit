package com.changakira.daylit

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.TempDndManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PhotosManagerApp : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(VideoFrameDecoder.Factory())
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        com.changakira.daylit.util.LocaleHelper.initOnAppStart(this)
        com.changakira.daylit.util.PpOcrV5Native.bindAppContext(this)
        val repository = PreferencesRepository(applicationContext)
        // 在主线程立即同步收集已去重的主题、液态玻璃与自定义背景状态，避免后台线程并发写入 Compose Snapshot 状态引发锁竞争与重绘抖动
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        appScope.launch {
            repository.themePaletteId
                .catch { emit(PreferencesRepository.DEFAULT_THEME_PALETTE) }
                .collect { ThemeState.select(it) }
        }
        appScope.launch {
            repository.liquidGlassEnabled
                .catch { emit(PreferencesRepository.DEFAULT_LIQUID_GLASS_ENABLED) }
                .collect { ThemeState.setLiquidGlass(it) }
        }
        appScope.launch {
            combine(
                repository.customBgPath,
                repository.customBgBlurDp,
                repository.customBgMaskAlpha,
                repository.customBgMaskStyle
            ) { path, blur, alpha, style ->
                Quad(path, blur, alpha, style)
            }.catch { }.collect { (path, blur, alpha, style) ->
                ThemeState.updateCustomBackground(
                    path = path,
                    blurDp = blur,
                    maskAlpha = alpha,
                    maskStyle = style
                )
            }
        }
        TempDndManager.startObserving(applicationContext)
        com.changakira.daylit.util.DndController.startObserving(applicationContext)
        appScope.launch(Dispatchers.IO) {
            runCatching {
                val chargingOcr = repository.ocrChargingAutoEnabled
                    .catch { emit(false) }
                chargingOcr.collect { enabled ->
                    com.changakira.daylit.worker.OcrChargingWorker.syncSchedule(applicationContext, enabled)
                }
            }
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
