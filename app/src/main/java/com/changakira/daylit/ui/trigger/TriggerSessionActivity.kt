package com.changakira.daylit.ui.trigger

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
 * 在 onCreate() 中同步拉起悬浮窗服务后立即 finish()，避免进入 onResume / 窗口转场状态机，
 * 从而彻底规避荣耀 MagicOS 控制中心收起转场苦等透明页造成的长卡顿（FloatingWindowService 已忽略 onTaskRemoved，不会闪退）。
 */
class TriggerSessionActivity : Activity() {

    companion object {
        const val ACTION_START_SESSION = "com.changakira.daylit.action.START_SESSION"

        fun createIntent(context: Context): Intent =
            Intent(context, TriggerSessionActivity::class.java).apply {
                action = ACTION_START_SESSION
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleTrigger()
        finish()
        applyNoTransition()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTrigger()
        finish()
        applyNoTransition()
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
