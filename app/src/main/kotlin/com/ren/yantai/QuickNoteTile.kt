package com.ren.yantai

import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/**
 * 控制中心里的「速记」磁贴：点一下浮出和摇一摇同一个速记窗。
 *
 * 磁贴状态就是服务可用性：悬浮窗权限没给、齿轮里摇一摇关着，都显示成不可用，
 * 点它是提示加直接送到该去开的那一页，不做成点了没反应。
 */
class QuickNoteTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (!ready()) {
            refresh()
            Toast.makeText(this, hint(), Toast.LENGTH_SHORT).show()
            openSystemPage()
            return
        }
        if (isLocked) unlockAndRun { fire() } else fire()
    }

    private fun ready(): Boolean = ShakeConfig.enabled(this) && Settings.canDrawOverlays(this)

    private fun hint(): String =
        if (!Settings.canDrawOverlays(this)) "先给砚台悬浮窗权限，速记窗才浮得出来"
        else "摇一摇速记关着：砚台 → 我的 → 齿轮 里打开"

    private fun fire() {
        ShakeService.quickNote(this)
    }

    /** 缺东西时点磁贴直接送到能开的那一页 */
    private fun openSystemPage() {
        val intent = if (!Settings.canDrawOverlays(this)) {
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        } else {
            Intent(this, MainActivity::class.java)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isLocked) unlockAndRun { runCatching { startActivity(intent) } }
        else runCatching { startActivity(intent) }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        tile.state = if (ready()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.label = "速记"
            tile.subtitle = when {
                !Settings.canDrawOverlays(this) -> "缺悬浮窗权限"
                !ShakeConfig.enabled(this) -> "摇一摇速记关着"
                else -> "点一下浮出速记窗"
            }
            tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_note)
        }
        tile.updateTile()
    }
}
