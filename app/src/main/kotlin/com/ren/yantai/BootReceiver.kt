package com.ren.yantai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 重启手机 / 应用被更新覆盖后，把速记服务接回来。
 * 只认开关：速记通知、摇一摇、悬浮球三个全关才不起。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                if (ShakeConfig.notifEnabled(context) ||
                    ShakeConfig.enabled(context) || ShakeConfig.ballEnabled(context)
                ) {
                    runCatching { ShakeService.start(context) }
                }
            }
        }
    }
}
