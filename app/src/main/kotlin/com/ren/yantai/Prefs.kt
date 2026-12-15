package com.ren.yantai

import android.content.Context

/**
 * 用户自己能调的几个行为参数：左划删除的手感、撤销条停留多久、列表默认展开几条。
 *
 * 和摇一摇的开关住同一份 SharedPreferences。默认值就是以前写死在代码里的那套数值，
 * 不进设置页改，行为跟上一版一模一样；这里只把参数搬出来，没有多出别的功能。
 */
object Prefs {
    private const val PREFS = "yantai_prefs"
    private const val KEY_SWIPE = "swipe_level"
    private const val KEY_UNDO = "undo_stay_ms"
    private const val KEY_LIST = "list_preview_count"

    const val SWIPE_FIRM = 0
    const val SWIPE_NORMAL = 1
    const val SWIPE_LIGHT = 2

    /** 左划手感三档的名字，和 SWIPE_* 顺序对应 */
    val swipeNames = listOf("难划", "默认", "好划")

    /** 撤销条能停多久，毫秒；顺序就是设置页上药丸的顺序 */
    val undoChoices = listOf(4000L, 7500L, 12000L)

    /** 列表默认先摆几条 */
    val listChoices = listOf(4, 6, 8, 10)

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun swipe(ctx: Context): Int =
        prefs(ctx).getInt(KEY_SWIPE, SWIPE_NORMAL).coerceIn(SWIPE_FIRM, SWIPE_LIGHT)

    fun setSwipe(ctx: Context, level: Int) {
        prefs(ctx).edit().putInt(KEY_SWIPE, level.coerceIn(SWIPE_FIRM, SWIPE_LIGHT)).apply()
    }

    /**
     * 划动的手感：前 [dampZoneDp] 只按 [follow] 跟手（先给一点阻尼，一碰不会整行跑），
     * 过了这段一比一；行要滑开 [triggerDp] 才算到位，并且松手才真删。
     *
     * 「默认」这一档就是 v1.4.6.1 的那套数值（46dp / 0.6 / 96dp），手感没动。
     */
    data class SwipeFeel(val triggerDp: Float, val dampZoneDp: Float, val follow: Float)

    fun swipeFeel(ctx: Context): SwipeFeel = when (swipe(ctx)) {
        SWIPE_FIRM -> SwipeFeel(triggerDp = 118f, dampZoneDp = 58f, follow = 0.52f)
        SWIPE_LIGHT -> SwipeFeel(triggerDp = 76f, dampZoneDp = 32f, follow = 0.72f)
        else -> SwipeFeel(triggerDp = 96f, dampZoneDp = 46f, follow = 0.6f)
    }

    fun undoMs(ctx: Context): Long {
        val ms = prefs(ctx).getLong(KEY_UNDO, 7500L)
        return if (ms in undoChoices) ms else 7500L
    }

    fun setUndoMs(ctx: Context, ms: Long) {
        prefs(ctx).edit().putLong(KEY_UNDO, ms).apply()
    }

    fun undoLabel(ms: Long): String = when (ms) {
        4000L -> "4 秒"
        12000L -> "12 秒"
        else -> "7.5 秒"
    }

    fun listCount(ctx: Context): Int =
        prefs(ctx).getInt(KEY_LIST, 4).coerceIn(3, 12)

    fun setListCount(ctx: Context, n: Int) {
        prefs(ctx).edit().putInt(KEY_LIST, n.coerceIn(3, 12)).apply()
    }
}
