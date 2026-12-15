package com.ren.yantai

import android.content.Context
import org.json.JSONObject

/** 我填的词 + 以前计过的次数（打磨页「重复用词」用，文件还是原来那个） */
data class Mine(val word: String, var count: Int)

/**
 * 我填的词。存在原来的文件里，界面上改名叫「重复用词 · 我填的词」。
 *
 * 统计不是靠「数一数刚才那段里出现几次」这种一次性的算法，
 * 而是每存一次稿就把每个词在这篇里出现的次数累加进总数。
 * 这样「你这个词用了 27 次」才是一路攒出来的真数，不是虚的。
 */
class MineStore(ctx: Context) : JsonListStore<Mine>(ctx, "mines.json") {

    override fun encode(v: Mine): JSONObject = JSONObject().put("word", v.word).put("count", v.count)

    override fun decode(o: JSONObject): Mine = Mine(o.optString("word"), o.optInt("count", 0))

    protected override fun seed(): List<Mine> = Demo.MINE_WORDS.map { Mine(it, 0) }

    fun all(): List<Mine> = rows()

    fun demoCount(): Int = rows().count { Demo.isSeedMine(it.word) }

    fun reseed(): Int {
        var n = 0
        edit { list ->
            val have = list.map { it.word }.toSet()
            Demo.MINE_WORDS.forEach { w ->
                if (w !in have) {
                    list.add(Mine(w, 0))
                    n++
                }
            }
            n > 0
        }
        return n
    }

    fun clearDemo(): Int {
        var n = 0
        edit { list ->
            val before = list.size
            list.removeAll { Demo.isSeedMine(it.word) }
            n = before - list.size
            n > 0
        }
        return n
    }

    fun add(word: String) {
        val w = word.trim()
        if (w.isEmpty()) return
        edit { list ->
            if (list.any { it.word == w }) {
                false
            } else {
                list.add(Mine(w, 0))
                true
            }
        }
    }

    fun remove(word: String) {
        edit { list -> list.removeAll { it.word == word } }
    }

    /** 把一篇稿里的命中次数累加进总数 */
    fun charge(text: String) {
        edit { list ->
            var touched = false
            list.forEach { mine ->
                val n = text.windowCount(mine.word)
                if (n > 0) {
                    mine.count += n
                    touched = true
                }
            }
            touched
        }
    }

    /** 这篇稿里每个词出现几次（不累加，只给实时检测用） */
    fun scan(text: String): Map<String, Int> =
        rows().associate { it.word to text.windowCount(it.word) }
}

/** 数一个词在文本里出现几次（重叠也算，比如「就是就是」算 2） */
private fun String.windowCount(word: String): Int {
    if (word.isEmpty()) return 0
    var n = 0
    var i = 0
    while (true) {
        val at = indexOf(word, i)
        if (at < 0) break
        n++
        i = at + 1
    }
    return n
}
