package com.ren.yantai

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/**
 * 控制中心里的「速记」磁贴：点一下浮出速记窗，和通知上的「速记」按钮是同一个窗。
 *
 * 磁贴只认悬浮窗权限——摇一摇关不关都不影响它。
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
        if (!ready()) {
            refresh()
            Toast.makeText(this, hint(), Toast.LENGTH_SHORT).show()
            openSystemPage()
            return
        }
        if (isLocked) unlockAndRun { collapseAndFire() } else collapseAndFire()
    }

    /**
     * 先弹浮层，再借系统的「启动界面并收起控制中心」把面板收掉：
     * 面板不收，浮层就被盖住一半；而这台 ROM 只有真的去启动一个界面时才肯收面板
     * （只给一个服务的 Intent 它照样敞着），所以走那个一帧透明页。
     * 先自己把浮层叫起来，是防着有的 ROM 收了面板却不发 Intent，浮层至少还在。
     */
    private fun collapseAndFire() {
        fire()
        val proxy = Intent(this, QuickNoteProxyActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(
                    PendingIntent.getActivity(
                        this, 0, proxy,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(proxy)
            }
        }
    }

    private fun ready(): Boolean = Settings.canDrawOverlays(this)

    private fun hint(): String = "先给砚台悬浮窗权限，速记窗才浮得出来"

    private fun fire() {
        ShakeService.quickNote(this)
    }

    /** 缺悬浮窗权限时点磁贴直接送到能开的那一页 */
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
            tile.subtitle = if (Settings.canDrawOverlays(this)) "点一下浮出速记窗" else "缺悬浮窗权限"
            tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_note)
        }
        tile.updateTile()
    }
}
