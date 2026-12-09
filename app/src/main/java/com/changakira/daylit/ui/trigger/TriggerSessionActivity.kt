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
 * 主动触发直接跳过免打扰与单次亮屏节流，让用户随时都能开启一轮整理；
 * 若核心权限尚未授予，则温和提示并跳转首页引导开启，避免闪退。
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
            startService(Intent(this, FloatingWindowService::class.java))
        }.onFailure { e ->
            android.util.Log.e("TriggerSessionActivity", "主动唤起整理弹窗失败", e)
            Toast.makeText(this, getString(R.string.trigger_need_perms), Toast.LENGTH_SHORT).show()
        }
    }
}
