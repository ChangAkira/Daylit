package com.changakira.daylit.util

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.service.isSystemDndFilterActive
import com.changakira.daylit.service.shouldSuppressForDnd
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 进程级统一免打扰状态查询器：
 * 供后台亮屏触发与所有快捷方式（控制中心磁贴、桌面快捷图标、通知栏按钮、外部公开 Action）共享同一套免打扰判定，
 * 包括「临时免打扰」「应用定时免打扰」以及「系统勿扰模式」。
 */
object DndController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var observing: Boolean = false

    @Volatile
    private var hydrated: Boolean = false

    @Volatile
    private var cachedDndEnabled: Boolean = false

    @Volatile
    private var cachedDndStartMinute: Int = PreferencesRepository.DEFAULT_DND_START

    @Volatile
    private var cachedDndEndMinute: Int = PreferencesRepository.DEFAULT_DND_END

    @Volatile
    private var cachedTempDndEnabled: Boolean = false

    fun startObserving(context: Context) {
        if (observing) return
        observing = true
        val appCtx = context.applicationContext
        val repo = PreferencesRepository(appCtx)
        scope.launch {
            combine(
                repo.dndEnabled,
                repo.dndStartMinute,
                repo.dndEndMinute,
                repo.tempDndEnabled
            ) { dndEnabled, start, end, tempDnd ->
                DndSnapshot(dndEnabled, start, end, tempDnd)
            }.catch {
                emit(
                    DndSnapshot(
                        dndEnabled = false,
                        startMinute = PreferencesRepository.DEFAULT_DND_START,
                        endMinute = PreferencesRepository.DEFAULT_DND_END,
                        tempDndEnabled = TempDndManager.isEnabled
                    )
                )
            }.collect { snap ->
                cachedDndEnabled = snap.dndEnabled
                cachedDndStartMinute = snap.startMinute
                cachedDndEndMinute = snap.endMinute
                cachedTempDndEnabled = snap.tempDndEnabled
                hydrated = true
            }
        }
    }

    internal fun updateTempDndInMemory(enabled: Boolean) {
        cachedTempDndEnabled = enabled
    }

    fun isHydrated(): Boolean = hydrated

    fun isSystemDoNotDisturbActive(context: Context): Boolean {
        val appCtx = context.applicationContext
        val nm = appCtx.getSystemService(NotificationManager::class.java)
        val filter = runCatching { nm?.currentInterruptionFilter }.getOrNull()
        if (filter != null && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
            return isSystemDndFilterActive(filter)
        }
        val zenMode = runCatching {
            Settings.Global.getInt(appCtx.contentResolver, "zen_mode", 0)
        }.getOrDefault(0)
        return zenMode > 0
    }

    /**
     * 使用内存热缓存立即判定当前是否处于免打扰状态（零磁盘 IO）。
     */
    fun isDndActiveNowCached(context: Context): Boolean {
        val now = Calendar.getInstance()
        val nowMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return evaluateDndActive(
            appDndEnabled = cachedDndEnabled,
            dndStartMinute = cachedDndStartMinute,
            dndEndMinute = cachedDndEndMinute,
            nowMinute = nowMinute,
            systemDndActive = isSystemDoNotDisturbActive(context),
            tempDndEnabled = cachedTempDndEnabled || TempDndManager.isEnabled
        )
    }

    /**
     * 完整准确判定当前是否处于免打扰状态：若冷启动尚未完成首帧读取，则挂起读取一次 DataStore 后判定。
     */
    suspend fun isDndActiveNow(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (!hydrated) {
            val repo = PreferencesRepository(appCtx)
            cachedDndEnabled = runCatching { repo.dndEnabled.first() }.getOrDefault(false)
            cachedDndStartMinute = runCatching { repo.dndStartMinute.first() }
                .getOrDefault(PreferencesRepository.DEFAULT_DND_START)
            cachedDndEndMinute = runCatching { repo.dndEndMinute.first() }
                .getOrDefault(PreferencesRepository.DEFAULT_DND_END)
            cachedTempDndEnabled = runCatching { repo.tempDndEnabled.first() }
                .getOrDefault(TempDndManager.isEnabled)
            hydrated = true
        }
        return isDndActiveNowCached(appCtx)
    }

    /**
     * 纯函数：判断快捷方式唤起是否应被免打扰拦截（定时免打扰 / 系统勿扰 / 临时免打扰任一生效即拦截）。
     */
    internal fun evaluateDndActive(
        appDndEnabled: Boolean,
        dndStartMinute: Int,
        dndEndMinute: Int,
        nowMinute: Int,
        systemDndActive: Boolean,
        tempDndEnabled: Boolean
    ): Boolean {
        val inAppWindow = if (appDndEnabled) {
            isMinuteInDndWindow(dndStartMinute, dndEndMinute, nowMinute)
        } else {
            false
        }
        return shouldSuppressForDnd(
            appDndEnabled = appDndEnabled,
            inAppDndWindow = inAppWindow,
            systemDndActive = systemDndActive,
            tempDndEnabled = tempDndEnabled
        )
    }

    internal fun isMinuteInDndWindow(startMinute: Int, endMinute: Int, nowMinute: Int): Boolean {
        if (startMinute == endMinute) return false
        return if (startMinute < endMinute) {
            nowMinute in startMinute until endMinute
        } else {
            nowMinute >= startMinute || nowMinute < endMinute
        }
    }

    private data class DndSnapshot(
        val dndEnabled: Boolean,
        val startMinute: Int,
        val endMinute: Int,
        val tempDndEnabled: Boolean
    )
}
