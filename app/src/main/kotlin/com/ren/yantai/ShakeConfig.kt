package com.ren.yantai

import android.content.Context

/**
 * 摇一摇判定用的一组参数。想调手感只改这里，服务里没有散落的魔法数字。
 *
 * 判定过程：先低通估出重力、减掉，只看手甩出来的加速度。
 * 一次「单向甩动」要冲到 [ampFloor] 才算一次摆动；相邻两次甩动方向相反（来回）
 * 且间隔落在 [minFreqHz]~[maxFreqHz] 对应的区间里，才记一次来回；
 * [windowMs] 内连续来回 [minSwings] 次才算真的在摇。触发后 [cooldownMs] 内不再响应。
 */
data class ShakeTuning(
    /** 幅度下限：去重力后单次甩动的峰值，m/s²。调小更容易触发，调大更钝 */
    val ampFloor: Float,
    /** 需要连续来回方向反转几次。拿起、放下只算单向，永远凑不够 */
    val minSwings: Int,
    /** 摇动频率下限，Hz。低于它的（拿起手机、走路一步）不算来回 */
    val minFreqHz: Float,
    /** 摇动频率上限，Hz。高于它的是抖动噪声 */
    val maxFreqHz: Float,
    /** 来回统计窗口，毫秒 */
    val windowMs: Long,
    /** 触发后的冷却时间，毫秒 */
    val cooldownMs: Long
) {
    /** 相邻两次反向峰值的最长间隔：下限频率的半个周期 */
    val maxHalfPeriodMs: Long get() = (1000f / (2f * minFreqHz)).toLong()

    /** 相邻两次反向峰值的最短间隔：上限频率的半个周期 */
    val minHalfPeriodMs: Long get() = (1000f / (2f * maxFreqHz)).toLong()
}

/** 摇一摇速记的开关、灵敏度，都存在和界面同一份 SharedPreferences 里 */
object ShakeConfig {
    private const val PREFS = "yantai_prefs"
    private const val KEY_ON = "shake_snip"
    private const val KEY_NOTIF = "quick_note_notif"
    private const val KEY_SENS = "shake_sensitivity"
    private const val KEY_BALL = "quick_note_ball"
    private const val KEY_TILE = "quick_note_tile"
    private const val KEY_BALL_X = "quick_note_ball_x"
    private const val KEY_BALL_Y = "quick_note_ball_y"

    const val SENS_STEADY = 0
    const val SENS_NORMAL = 1
    const val SENS_SENSITIVE = 2

    /** 三档的名字，和 SENS_* 顺序对应 */
    val levelNames = listOf("稳", "默认", "灵")

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 摇一摇：默认关。这台机型会把后台进程冻住，不推荐打开 */
    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ON, false)

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ON, on).apply()
    }

    /**
     * 常驻速记通知：默认开。
     * 它是速记的主入口——通知上的「速记」按钮和摇一摇无关，只要它开着服务就一直挂着通知。
     */
    fun notifEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_NOTIF, true)

    fun setNotifEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_NOTIF, on).apply()
    }

    /**
     * 控制中心的「速记」磁贴有没有加进去。
     * 系统只在这个磁贴真的躺在面板里时才绑定它（onTileAdded / onStartListening），
     * 所以这个标记跟着那几个回调记，设置页靠它显示状态；直接读系统那份磁贴列表
     * 在这台机器上是被拒的。
     */
    fun tileAdded(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_TILE, false)

    fun setTileAdded(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_TILE, on).apply()
    }

    fun sensitivity(ctx: Context): Int =
        prefs(ctx).getInt(KEY_SENS, SENS_NORMAL).coerceIn(SENS_STEADY, SENS_SENSITIVE)

    fun setSensitivity(ctx: Context, level: Int) {
        prefs(ctx).edit().putInt(KEY_SENS, level.coerceIn(SENS_STEADY, SENS_SENSITIVE)).apply()
    }

    /** 屏幕边缘的速记悬浮球：默认关，和摇一摇各管各的 */
    fun ballEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_BALL, false)

    fun setBallEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_BALL, on).apply()
    }

    /** 上次停球的位置，单位 px；还没放过返回 null，由服务落到默认位置 */
    fun ballPos(ctx: Context): Pair<Int, Int>? {
        val p = prefs(ctx)
        val x = p.getInt(KEY_BALL_X, -1)
        val y = p.getInt(KEY_BALL_Y, -1)
        return if (x < 0 || y < 0) null else x to y
    }

    fun setBallPos(ctx: Context, x: Int, y: Int) {
        prefs(ctx).edit().putInt(KEY_BALL_X, x).putInt(KEY_BALL_Y, y).apply()
    }

    /**
     * 灵敏度三档对应的参数表。
     *
     * 参数按实机采集的曲线定（tag ShakeDetect / files/shake-debug.log）：
     * 真摇的相邻反向峰值间隔在 150~500 ms（约 1~3 Hz），幅度 5~46 m/s²；
     * 摇完的余波是一串 80~120 ms、幅度 3~4 m/s² 的小峰，所以频率上限压在 3.5~4 Hz、
     * 幅度下限压到 3~4.5，把余波和拿起手机的低频都挡在外面。
     */
    fun tuning(ctx: Context): ShakeTuning = when (sensitivity(ctx)) {
        SENS_STEADY -> ShakeTuning(
            ampFloor = 7.0f, minSwings = 4,
            minFreqHz = 1.0f, maxFreqHz = 3.5f,
            windowMs = 2500L, cooldownMs = 4500L
        )
        SENS_SENSITIVE -> ShakeTuning(
            ampFloor = 3.2f, minSwings = 3,
            minFreqHz = 0.8f, maxFreqHz = 4.0f,
            windowMs = 2500L, cooldownMs = 2500L
        )
        else -> ShakeTuning(
            ampFloor = 4.5f, minSwings = 3,
            minFreqHz = 0.8f, maxFreqHz = 3.5f,
            windowMs = 2500L, cooldownMs = 3200L
        )
    }
}
