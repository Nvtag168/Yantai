package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import java.io.File

/** 我填的词 + 以前计过的次数（打磨页「重复用词」用，文件还是原来那个） */
data class Mine(val word: String, var count: Int)

/**
 * 我填的词。存在原来的文件里，界面上改名叫「重复用词 · 我填的词」。
 *
 * 统计不是靠「数一数刚才那段里出现几次」这种一次性的算法，
 * 而是每存一次稿就把每个词在这篇里出现的次数累加进总数。
 * 这样「你这个词用了 27 次」才是一路攒出来的真数，不是虚的。
 */
class MineStore(ctx: Context) {
    private val file = File(ctx.filesDir, "mines.json")
    private var cache: MutableList<Mine>? = null

    init {
        if (!file.exists()) {
            cache = Demo.MINE_WORDS.map { Mine(it, 0) }.toMutableList()
            persist(cache!!)
        }
    }

    private fun load(): MutableList<Mine> {
        cache?.let { return it }
        val list = mutableListOf<Mine>()
        if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(Mine(o.optString("word"), o.optInt("count", 0)))
                }
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<Mine>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(org.json.JSONObject().put("word", it.word).put("count", it.count))
        }
        runCatching { file.writeText(arr.toString()) }
    }

    fun all(): List<Mine> = load()

    fun demoCount(): Int = load().count { Demo.isSeedMine(it.word) }

    fun reseed(): Int {
        val list = load()
        val have = list.map { it.word }.toSet()
        var n = 0
        Demo.MINE_WORDS.forEach { w -> if (w !in have) { list.add(Mine(w, 0)); n++ } }
        if (n > 0) persist(list)
        return n
    }

    fun clearDemo(): Int {
        val list = load()
        val before = list.size
        list.removeAll { Demo.isSeedMine(it.word) }
        val n = before - list.size
        if (n > 0) persist(list)
        return n
    }

    fun add(word: String) {
        val w = word.trim()
        if (w.isEmpty()) return
        val list = load()
        if (list.any { it.word == w }) return
        list.add(Mine(w, 0))
        persist(list)
    }

    fun remove(word: String) {
        val list = load()
        list.removeAll { it.word == word }
        persist(list)
    }

    /** 把一篇稿里的命中次数累加进总数 */
    fun charge(text: String) {
        val list = load()
        var touched = false
        list.forEach {
            val n = text.windowCount(it.word)
            if (n > 0) {
                it.count += n
                touched = true
            }
        }
        if (touched) persist(list)
    }

    /** 这篇稿里每个词出现几次（不累加，只给实时检测用） */
    fun scan(text: String): Map<String, Int> =
        load().associate { it.word to text.windowCount(it.word) }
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
