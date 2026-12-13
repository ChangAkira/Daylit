package com.changakira.daylit.service

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.changakira.daylit.R
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import com.changakira.daylit.util.PermissionHelper

/**
 * 下拉控制中心快捷磁贴：点按立刻收起控制中心并唤起一轮整理弹窗（跳过免打扰限制）。
 *
 * 严格保持最初在荣耀 MagicOS 与联想系统上均零卡顿的极简链路：
 * 不在 onStartListening 里做重 IO，也不在收起控制中心前抢先挂载悬浮窗，
 * 仅交给 TriggerSessionActivity 在 onCreate 中同步拉起服务并当场 finish()。
 */
@RequiresApi(Build.VERSION_CODES.N)
class QuickSortTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTile()
    }

    override fun onClick() {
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
        } catch (e: Exception) {
            android.util.Log.e("QuickSortTileService", "通过控制中心磁贴唤起整理失败", e)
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
    }
}
