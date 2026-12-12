package com.changakira.daylit.ui.trigger

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.changakira.daylit.MainActivity
import com.changakira.daylit.R
import com.changakira.daylit.service.FloatingWindowService
import com.changakira.daylit.util.PermissionHelper

/**
 * 透明无动画中转页：统一承接所有「主动唤起整理」入口——
 * ① 下拉控制中心快捷磁贴 ② 长按应用图标快捷方式 / 桌面固定图标 ③ 常驻通知栏「立刻整理」按钮
 * ④ 对外暴露的标准公开 Action (`com.changakira.daylit.action.START_SESSION`)，供系统侧边栏、轻敲背面或自动化规则调用。
 *
 * 主动设置不可聚焦/不可触摸 + 立即挂载透明空视图以在 16ms 内提交首帧，
 * 避免荣耀 MagicOS 等 ROM 的控制中心收起动效苦等首帧超时造成数秒卡顿。
 */
class TriggerSessionActivity : Activity() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var finishRunnable: Runnable? = null

    companion object {
        const val ACTION_START_SESSION = "com.changakira.daylit.action.START_SESSION"
        private const val EXTRA_COLLAPSE_ONLY = "extra_collapse_only"
        private const val FINISH_DELAY_MS = 60L

        fun createIntent(context: Context): Intent =
            Intent(context, TriggerSessionActivity::class.java).apply {
                action = ACTION_START_SESSION
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }

        /** 磁贴已直接派发悬浮窗服务，此 Intent 仅用于立即收起系统控制中心并当帧结束 */
        fun createTileCollapseIntent(context: Context): Intent =
            createIntent(context).apply {
                putExtra(EXTRA_COLLAPSE_ONLY, true)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyNoTransition()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        )
        // 提交一帧极轻透明视图，让 SystemUI 转场动画当帧完成，不再阻塞等待超时
        setContentView(View(this).apply { alpha = 0f })
        dispatchFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchFromIntent(intent)
    }

    override fun onDestroy() {
        finishRunnable?.let { mainHandler.removeCallbacks(it) }
        finishRunnable = null
        super.onDestroy()
    }

    private fun dispatchFromIntent(targetIntent: Intent?) {
        val collapseOnly = targetIntent?.getBooleanExtra(EXTRA_COLLAPSE_ONLY, false) == true
        if (!collapseOnly) {
            handleTrigger()
        }
        scheduleFinish(immediate = collapseOnly)
    }

    private fun scheduleFinish(immediate: Boolean) {
        finishRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!isFinishing && !isDestroyed) {
                finish()
                applyNoTransition()
            }
        }
        finishRunnable = r
        if (immediate) {
            window.decorView.post(r)
        } else {
            mainHandler.postDelayed(r, FINISH_DELAY_MS)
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
        }.onFailure { e ->
            android.util.Log.e("TriggerSessionActivity", "主动唤起整理弹窗失败", e)
            Toast.makeText(this, getString(R.string.trigger_need_perms), Toast.LENGTH_SHORT).show()
        }
    }
}
