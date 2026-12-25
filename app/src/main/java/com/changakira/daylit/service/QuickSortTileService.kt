package com.changakira.daylit.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.annotation.RequiresApi
import com.changakira.daylit.R
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import com.changakira.daylit.util.PermissionHelper

/**
 * 下拉控制中心快捷磁贴：点按立刻收起控制中心并唤起一轮整理弹窗（同样受免打扰限制）。
 *
 * 采用 Android 标准 ACTIVE_TILE 主动模式：
 * 1. 不在每次下拉/收起控制中心时反复 bind/unbind，规避荣耀 MagicOS 被动监听重连竞争导致的 5 秒超时；
 * 2. 点击时零重 IO，直接通过 PendingIntent 走标准 startActivityAndCollapse 唤起透明中转页；
 * 3. 在关键生命周期首行记录单调时钟时间戳，便于实机抓日志快速定位系统投递与应用执行耗时。
 */
@RequiresApi(Build.VERSION_CODES.N)
class QuickSortTileService : TileService() {

    override fun onBind(intent: Intent?): IBinder? {
        Log.i(TAG, "onBind t=${SystemClock.elapsedRealtime()}ms")
        return super.onBind(intent)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "onUnbind t=${SystemClock.elapsedRealtime()}ms")
        return super.onUnbind(intent)
    }

    override fun onStartListening() {
        Log.i(TAG, "onStartListening t=${SystemClock.elapsedRealtime()}ms")
        super.onStartListening()
        refreshTile()
    }

    override fun onStopListening() {
        Log.i(TAG, "onStopListening t=${SystemClock.elapsedRealtime()}ms")
        super.onStopListening()
    }

    override fun onTileAdded() {
        Log.i(TAG, "onTileAdded t=${SystemClock.elapsedRealtime()}ms")
        super.onTileAdded()
        refreshTile()
    }

    override fun onClick() {
        Log.i(TAG, "onClick t=${SystemClock.elapsedRealtime()}ms")
        super.onClick()
        val intent = TriggerSessionActivity.createIntent(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    REQUEST_CODE_TILE_TRIGGER,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            Log.i(TAG, "startActivityAndCollapse dispatched t=${SystemClock.elapsedRealtime()}ms")
        } catch (e: Exception) {
            Log.e(TAG, "通过控制中心磁贴唤起整理失败", e)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val locCtx = com.changakira.daylit.util.LocaleHelper.wrapContext(this)
        val ready = PermissionHelper.hasQuickTriggerPermissions(this)
        val targetLabel = locCtx.getString(R.string.quick_sort_label)
        val targetSubtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            locCtx.getString(R.string.app_name)
        } else {
            null
        }
        val targetState = if (ready) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE

        val subtitleChanged = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            tile.subtitle?.toString() != targetSubtitle
        if (tile.label?.toString() == targetLabel &&
            tile.state == targetState &&
            !subtitleChanged
        ) {
            return
        }

        tile.label = targetLabel
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = targetSubtitle
        }
        tile.state = targetState
        tile.updateTile()
    }

    companion object {
        private const val TAG = "QuickSortTileService"
        private const val REQUEST_CODE_TILE_TRIGGER = 2001

        /**
         * 主动模式磁贴状态同步：在应用回到前台或后台服务启动时轻量通知系统刷新一次可用状态。
         */
        fun requestSync(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            val appCtx = context.applicationContext
            runCatching {
                requestListeningState(
                    appCtx,
                    ComponentName(appCtx, QuickSortTileService::class.java)
                )
            }
        }
    }
}
