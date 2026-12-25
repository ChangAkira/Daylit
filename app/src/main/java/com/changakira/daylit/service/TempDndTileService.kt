package com.changakira.daylit.service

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
import com.changakira.daylit.util.TempDndManager

/**
 * 下拉控制中心「临时免打扰」开关磁贴：
 * 采用标准 ACTIVE_TILE 主动模式，点击零阻塞直接翻转内存与 DataStore 状态并高亮/熄灭磁贴，
 * 适用于将手机临时借给他人前一键暂停亮屏整理弹窗。
 */
@RequiresApi(Build.VERSION_CODES.N)
class TempDndTileService : TileService() {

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
        TempDndManager.toggleAsync(applicationContext, showToast = true)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val locCtx = com.changakira.daylit.util.LocaleHelper.wrapContext(this)
        val active = TempDndManager.isEnabled
        val targetLabel = locCtx.getString(R.string.temp_dnd_label)
        val targetSubtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (active) locCtx.getString(R.string.temp_dnd_tile_sub_on) else locCtx.getString(R.string.app_name)
        } else {
            null
        }
        val targetState = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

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
        private const val TAG = "TempDndTileService"

        fun requestSync(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            val appCtx = context.applicationContext
            runCatching {
                requestListeningState(
                    appCtx,
                    ComponentName(appCtx, TempDndTileService::class.java)
                )
            }
        }
    }
}
