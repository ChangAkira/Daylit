package com.changakira.daylit.ui.trigger

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.changakira.daylit.MainActivity
import com.changakira.daylit.R
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.TempDndManager

/**
 * 透明无动画中转页：统一承接所有「主动唤起整理」入口——
 * ① 下拉控制中心快捷磁贴 ② 长按应用图标快捷方式 / 桌面固定图标 ③ 常驻通知栏「立刻整理」按钮
 * ④ 对外暴露的标准公开 Action (`com.changakira.daylit.action.START_SESSION`)，供系统侧边栏、轻敲背面或自动化规则调用。
 *
 * 在 onCreate() 中立刻拉起悬浮窗服务，并延迟到下一帧（decorView.post）执行 finish()，
 * 既避免在 onCreate 同步 finish() 触发荣耀 MagicOS 的 Abnormal Finish 警告，又保持毫秒级无感收尾。
 */
class TriggerSessionActivity : Activity() {

    companion object {
        private const val TAG = "TriggerSessionActivity"
        const val ACTION_START_SESSION = "com.changakira.daylit.action.START_SESSION"
        const val ACTION_TOGGLE_TEMP_DND = "com.changakira.daylit.action.TOGGLE_TEMP_DND"

        fun createIntent(context: Context): Intent =
            Intent(context, TriggerSessionActivity::class.java).apply {
                action = ACTION_START_SESSION
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }

        fun createToggleTempDndIntent(context: Context): Intent =
            Intent(context, TriggerSessionActivity::class.java).apply {
                action = ACTION_TOGGLE_TEMP_DND
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Log.i(TAG, "onCreate t=${SystemClock.elapsedRealtime()}ms")
        super.onCreate(savedInstanceState)
        applyNoTransition()
        handleTrigger()
        finishGracefully()
    }

    override fun onNewIntent(intent: Intent) {
        Log.i(TAG, "onNewIntent t=${SystemClock.elapsedRealtime()}ms")
        super.onNewIntent(intent)
        setIntent(intent)
        handleTrigger()
        finishGracefully()
    }

    private fun finishGracefully() {
        val finishBlock = Runnable {
            if (!isFinishing && !isDestroyed) {
                finish()
                applyNoTransition()
            }
        }
        val decor = window?.decorView
        if (decor != null) {
            decor.post(finishBlock)
        } else {
            finishBlock.run()
        }
    }

    private fun applyNoTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun handleTrigger() {
        if (intent?.action == ACTION_TOGGLE_TEMP_DND) {
            val next = TempDndManager.toggleAsync(applicationContext, showToast = true)
            Log.i(TAG, "TempDnd toggled -> $next t=${SystemClock.elapsedRealtime()}ms")
            return
        }
        if (!PermissionHelper.hasQuickTriggerPermissions(this)) {
            Toast.makeText(this, getString(R.string.trigger_need_perms), Toast.LENGTH_SHORT).show()
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                )
            }
            return
        }
        runCatching {
            applicationContext.startService(Intent(applicationContext, FloatingWindowService::class.java))
            Log.i(TAG, "FloatingWindowService requested t=${SystemClock.elapsedRealtime()}ms")
        }.onFailure { e ->
            Log.e(TAG, "主动唤起整理弹窗失败", e)
            Toast.makeText(this, getString(R.string.trigger_need_perms), Toast.LENGTH_SHORT).show()
        }
    }
}
