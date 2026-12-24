package com.changakira.daylit.util

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.service.TempDndTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * 进程级「临时免打扰」状态协调器：
 * 统一同步设置页开关、常驻通知栏按钮、下拉控制中心磁贴与桌面快捷图标，
 * 开启瞬间同步收起当前可能已弹出的整理浮窗，适用于将手机临时借给他人的场景。
 */
object TempDndManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var isEnabled: Boolean = false
        private set

    var isEnabledCompose by mutableStateOf(false)
        private set

    @Volatile
    private var observing = false

    fun startObserving(context: Context) {
        if (observing) return
        observing = true
        val appCtx = context.applicationContext
        val repo = PreferencesRepository(appCtx)
        scope.launch {
            repo.tempDndEnabled
                .catch { emit(false) }
                .collect { enabled ->
                    applyMemoryState(enabled)
                    BackgroundService.notifyTempDndChanged(enabled)
                    TempDndTileService.requestSync(appCtx)
                }
        }
    }

    internal fun applyMemoryState(enabled: Boolean) {
        isEnabled = enabled
        DndController.updateTempDndInMemory(enabled)
        mainHandler.post {
            isEnabledCompose = enabled
        }
    }

    fun setEnabledAsync(
        context: Context,
        enabled: Boolean,
        showToast: Boolean = false
    ) {
        val appCtx = context.applicationContext
        applyMemoryState(enabled)
        if (enabled) {
            dismissFloatingWindowIfPresent(appCtx)
        }
        BackgroundService.notifyTempDndChanged(enabled)
        TempDndTileService.requestSync(appCtx)
        if (showToast) {
            postToast(appCtx, enabled)
        }
        scope.launch {
            PreferencesRepository(appCtx).setTempDndEnabled(enabled)
        }
    }

    fun toggleAsync(
        context: Context,
        showToast: Boolean = true
    ): Boolean {
        val appCtx = context.applicationContext
        val next = !isEnabled
        applyMemoryState(next)
        if (next) {
            dismissFloatingWindowIfPresent(appCtx)
        }
        BackgroundService.notifyTempDndChanged(next)
        TempDndTileService.requestSync(appCtx)
        if (showToast) {
            postToast(appCtx, next)
        }
        scope.launch {
            PreferencesRepository(appCtx).setTempDndEnabled(next)
        }
        return next
    }

    private fun dismissFloatingWindowIfPresent(appCtx: Context) {
        runCatching {
            appCtx.stopService(Intent(appCtx, FloatingWindowService::class.java))
        }
    }

    private fun postToast(appCtx: Context, enabled: Boolean) {
        mainHandler.post {
            val msgRes = if (enabled) R.string.temp_dnd_toast_on else R.string.temp_dnd_toast_off
            Toast.makeText(appCtx, appCtx.getString(msgRes), Toast.LENGTH_SHORT).show()
        }
    }
}
