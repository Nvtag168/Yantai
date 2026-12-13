package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 一个梦：正文 + 若干意象。梦境入口已在 v1.4.0.0 砍掉，这个文件留着只为旧数据还能导出，不删数据。 */
data class Dream(
    val id: String,
    val text: String,
    val images: List<String>,
    val time: Long
)

object DreamImages {
    val all = listOf("水", "房子", "追赶", "坠落", "飞行", "陌生人", "迷宫", "动物", "牙齿")
}

class DreamStore(ctx: Context) {
    private val file = File(ctx.filesDir, "dreams.json")
    private var cache: MutableList<Dream>? = null

    init {
        if (!file.exists()) {
            val list = seedRows().toMutableList()
            cache = list
            persist(list)
        }
    }

    private fun seedRows(): List<Dream> {
        val now = System.currentTimeMillis()
        return listOf(
            Dream(
                "${Demo.PREFIX}d0",
                "在一条很长的路上走，路中间是水，水也不深，我就这么踩过去。",
                listOf("水", "陌生人"),
                now - 3 * 86_400_000L
            ),
            Dream(
                "${Demo.PREFIX}d1",
                "回到小时候住的那间屋子，屋里比记忆里小一半，衣柜门开着。",
                listOf("房子"),
                now - 2 * 86_400_000L
            )
        )
    }

    private fun load(): MutableList<Dream> {
        cache?.let { return it }
        val list = mutableListOf<Dream>()
        if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val imgs = mutableListOf<String>()
                    val ia = o.optJSONArray("images")
                    if (ia != null) {
                        for (k in 0 until ia.length()) imgs.add(ia.getString(k))
                    }
                    list.add(Dream(o.optString("id"), o.optString("text"), imgs, o.optLong("time")))
                }
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<Dream>) {
        val arr = JSONArray()
        list.forEach { d ->
            val imgs = JSONArray()
            d.images.forEach { imgs.put(it) }
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("text", d.text)
                    .put("images", imgs)
                    .put("time", d.time)
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    fun all(): List<Dream> = load().sortedByDescending { it.time }

    fun add(text: String, images: List<String>) {
        val t = text.trim()
        if (t.isEmpty()) return
        val list = load()
        list.add(Dream("d-" + System.currentTimeMillis().toString(36), t, images, System.currentTimeMillis()))
        persist(list)
    }

    fun remove(id: String) {
        val list = load()
        list.removeAll { it.id == id }
        persist(list)
    }

    fun count(): Int = load().size

    fun demoCount(): Int = load().count { Demo.isSeed(it.id) }

    fun reseed(): Int {
        val list = load()
        val have = list.map { it.id }.toSet()
        var n = 0
        seedRows().forEach { row -> if (row.id !in have) { list.add(row); n++ } }
        if (n > 0) persist(list)
        return n
    }

    fun clearDemo(): Int {
        val list = load()
        val before = list.size
        list.removeAll { Demo.isSeed(it.id) }
        val n = before - list.size
        if (n > 0) persist(list)
        return n
    }

    /** 每个意象出现过几个梦，按次数从多到少 */
    fun stats(): List<Pair<String, Int>> {
        val map = mutableMapOf<String, Int>()
        load().forEach { d -> d.images.forEach { map[it] = (map[it] ?: 0) + 1 } }
        return map.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
}
