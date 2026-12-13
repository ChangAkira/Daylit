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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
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
        val repository = PreferencesRepository(applicationContext)
        // 配色要在整个进程里跟着 DataStore 走：悬浮窗服务、设置页都不是同一个 Activity，
        // 只在某个页面里读一次的话，冷启动弹出的悬浮窗会退回默认米白。
        // 这个 scope 和应用进程同生命周期，不需要取消。
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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
    }
}
