package com.changakira.daylit.service

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.changakira.daylit.MainActivity
import com.changakira.daylit.R
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import com.changakira.daylit.util.PermissionHelper

/**
 * 下拉控制中心快捷磁贴：点一下随时唤起「见光」整理弹窗。
 *
 * 性能优化（重点解决荣耀 MagicOS 等 ROM 磁贴卡顿数秒的问题）：
 * 1. 下拉控制中心展示磁贴时 (`onStartListening`) 静默预热下一轮照片队列；
 * 2. 点击时在 `onClick()` 中同步直接拉起 [FloatingWindowService]（不等待中转 Activity 回调，
 *    既享受系统磁贴点击的前台服务豁免，也避免 `TileService.onDestroy()` 取消延迟任务）；
 * 3. `startActivityAndCollapse` 仅用于零动画收起控制中心面板，由 [TriggerSessionActivity] 当帧退出。
 */
@RequiresApi(Build.VERSION_CODES.N)
class QuickSortTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
        if (PermissionHelper.hasQuickTriggerPermissions(this)) {
            SessionPreloader.prepareAsync(applicationContext, forceSync = false)
        }
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (!PermissionHelper.hasQuickTriggerPermissions(this)) {
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            launchAndCollapse(mainIntent, REQUEST_CODE_TILE_MAIN)
            return
        }

        // 1. 立即同步触发悬浮窗服务，在控制中心收起的同时完成加载，彻底消除等待中转页导致的数秒卡顿
        runCatching {
            applicationContext.startService(
                Intent(applicationContext, FloatingWindowService::class.java)
            )
        }.onFailure { e ->
            android.util.Log.e("QuickSortTileService", "通过控制中心磁贴启动悬浮窗失败", e)
        }

        // 2. 使用轻量「仅收起面板」无预览透明页立即收起控制中心
        val collapseIntent = TriggerSessionActivity.createTileCollapseIntent(this)
        launchAndCollapse(collapseIntent, REQUEST_CODE_TILE_TRIGGER)
    }

    private fun launchAndCollapse(intent: Intent, requestCode: Int) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
                val pi = PendingIntent.getActivity(
                    this,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    options
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (e: Exception) {
            android.util.Log.e("QuickSortTileService", "通过控制中心磁贴收起面板失败", e)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val ready = PermissionHelper.hasQuickTriggerPermissions(this)
        tile.label = getString(R.string.quick_sort_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(R.string.app_name)
        }
        tile.state = if (ready) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_TILE_TRIGGER = 2001
        private const val REQUEST_CODE_TILE_MAIN = 2002
    }
}
