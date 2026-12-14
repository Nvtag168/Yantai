package com.ren.yantai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * 重启手机 / 应用被更新覆盖后，把摇一摇服务接回来。
 * 只认开关：用户在齿轮里关掉了就不起。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                if (Settings.canDrawOverlays(context) &&
                    (ShakeConfig.enabled(context) || ShakeConfig.ballEnabled(context))
                ) {
                    runCatching { ShakeService.start(context) }
                }
            }
        }
    }
}
