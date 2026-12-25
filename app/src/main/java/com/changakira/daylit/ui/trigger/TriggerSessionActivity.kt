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
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.ui.floating.FloatingWindowController
import com.changakira.daylit.util.DndController
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoLocator
import com.changakira.daylit.util.PhotoReminderScheduler
import com.changakira.daylit.util.TempDndManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 透明无动画中转页：统一承接所有「主动唤起整理」入口——
 * ① 下拉控制中心快捷磁贴 ② 长按应用图标快捷方式 / 桌面固定图标 ③ 常驻通知栏「立刻整理」按钮
 * ④ 对外暴露的标准公开 Action (`com.changakira.daylit.action.START_SESSION`)，供系统侧边栏、轻敲背面或自动化规则调用。
 * ⑤ 图片待办提醒通知点击入口 (`ACTION_SHOW_REMINDER`)。
 */
class TriggerSessionActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    companion object {
        private const val TAG = "TriggerSessionActivity"
        const val ACTION_START_SESSION = "com.changakira.daylit.action.START_SESSION"
        const val ACTION_TOGGLE_TEMP_DND = "com.changakira.daylit.action.TOGGLE_TEMP_DND"
        const val ACTION_SHOW_REMINDER = "com.changakira.daylit.action.SHOW_REMINDER"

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

        fun createShowReminderIntent(context: Context, reminderId: Long): Intent =
            Intent(context, TriggerSessionActivity::class.java).apply {
                action = ACTION_SHOW_REMINDER
                putExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, reminderId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Log.i(TAG, "onCreate t=${SystemClock.elapsedRealtime()}ms")
        super.onCreate(savedInstanceState)
        applyNoTransition()
        handleTriggerAndFinish()
    }

    override fun onNewIntent(intent: Intent) {
        Log.i(TAG, "onNewIntent t=${SystemClock.elapsedRealtime()}ms")
        super.onNewIntent(intent)
        setIntent(intent)
        handleTriggerAndFinish()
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

    private fun handleTriggerAndFinish() {
        if (intent?.action == ACTION_TOGGLE_TEMP_DND) {
            val next = TempDndManager.toggleAsync(applicationContext, showToast = true)
            Log.i(TAG, "TempDnd toggled -> $next t=${SystemClock.elapsedRealtime()}ms")
            finishGracefully()
            return
        }
        if (intent?.action == ACTION_SHOW_REMINDER) {
            val reminderId = intent.getLongExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, -1L)
            if (reminderId > 0L) {
                if (PermissionHelper.hasOverlayPermission(this)) {
                    runCatching {
                        FloatingWindowController.showReminder(applicationContext, reminderId)
                    }
                    finishGracefully()
                } else {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        val reminder = PhotoReminderRepository(applicationContext).getById(reminderId)
                        val live = reminder?.let {
                            PhotoRepository(applicationContext).queryLivePhoto(it.photoUri)
                        }
                        withContext(Dispatchers.Main) {
                            if (live is PhotoRepository.LivePhotoLookup.Found) {
                                PhotoLocator.openPhotoInGallery(applicationContext, live.photoInfo)
                            } else {
                                Toast.makeText(
                                    applicationContext,
                                    R.string.reminder_photo_missing,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            finishGracefully()
                        }
                    }
                }
            } else {
                finishGracefully()
            }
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
            finishGracefully()
            return
        }
        if (DndController.isHydrated()) {
            dispatchWithDndResult(DndController.isDndActiveNowCached(applicationContext))
            finishGracefully()
        } else {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val dndActive = DndController.isDndActiveNow(applicationContext)
                withContext(Dispatchers.Main) {
                    dispatchWithDndResult(dndActive)
                    finishGracefully()
                }
            }
        }
    }

    private fun dispatchWithDndResult(dndActive: Boolean) {
        if (dndActive) {
            Log.i(TAG, "Shortcut blocked by DND t=${SystemClock.elapsedRealtime()}ms")
            Toast.makeText(
                applicationContext,
                getString(R.string.trigger_blocked_by_dnd),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        runCatching {
            FloatingWindowController.show(applicationContext)
            Log.i(TAG, "FloatingWindow shown directly t=${SystemClock.elapsedRealtime()}ms")
        }.onFailure { e ->
            Log.e(TAG, "主动唤起整理弹窗失败", e)
            Toast.makeText(this, getString(R.string.trigger_need_perms), Toast.LENGTH_SHORT).show()
        }
    }
}
