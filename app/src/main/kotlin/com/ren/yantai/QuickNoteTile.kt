package com.ren.yantai

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * 控制中心里的「速记」磁贴：点一下直接开全屏速记页（[QuickNoteActivity]）。
 *
 * 不走悬浮窗，所以不需要悬浮窗权限，也不用管控制中心收不收得起来——
 * 就算面板还盖着，全屏页起来也会把它压下去。
 */
class QuickNoteTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        // 能收到这个回调，说明磁贴确实躺在控制中心里；设置页拿它显示状态
        ShakeConfig.setTileAdded(this, true)
        refresh()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        ShakeConfig.setTileAdded(this, true)
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        ShakeConfig.setTileAdded(this, false)
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { openNotePage() } else openNotePage()
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openNotePage() {
        val page = Intent(this, QuickNoteActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(
                    PendingIntent.getActivity(
                        this, 0, page,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            } else {
                // Android 13 及以下没有 PendingIntent 重载。
                @Suppress("DEPRECATION")
                startActivityAndCollapse(page)
            }
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.label = "速记"
            tile.subtitle = "点一下全屏写一句"
            tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_note)
        }
        tile.updateTile()
    }
}
