package com.ren.yantai

/**
 * 示例数据统一管。
 *
 * 规矩跟白驹那套一样：示例条目 id 都以 seed- 开头（雷区词按词表认），
 * 「清除示例数据」只删这些，阿仁自己写的一条不动；
 * 「重新载入示例」按 id 一条条判断，缺哪条补哪条。
 */
object Demo {
    const val PREFIX = "seed-"

    /** 雷区词没有 id，按词表认是不是示例 */
    val MINE_WORDS = listOf("其实", "然后", "就是", "我觉得")

    fun isSeed(id: String): Boolean = id.startsWith(PREFIX)
    fun isSeedMine(word: String): Boolean = word in MINE_WORDS
}
