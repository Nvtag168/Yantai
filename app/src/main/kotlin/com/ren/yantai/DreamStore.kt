package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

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

class DreamStore(ctx: Context) : JsonListStore<Dream>(ctx, "dreams.json") {

    override fun encode(v: Dream): JSONObject {
        val imgs = JSONArray()
        v.images.forEach { imgs.put(it) }
        return JSONObject()
            .put("id", v.id)
            .put("text", v.text)
            .put("images", imgs)
            .put("time", v.time)
    }

    override fun decode(o: JSONObject): Dream {
        val imgs = mutableListOf<String>()
        val ia = o.optJSONArray("images")
        if (ia != null) {
            for (k in 0 until ia.length()) imgs.add(ia.getString(k))
        }
        return Dream(o.optString("id"), o.optString("text"), imgs, o.optLong("time"))
    }

    protected override fun seed(): List<Dream> = seedRows()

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

    fun all(): List<Dream> = rows().sortedByDescending { it.time }

    fun add(text: String, images: List<String>) {
        val t = text.trim()
        if (t.isEmpty()) return
        edit { list ->
            list.add(Dream("d-" + System.currentTimeMillis().toString(36), t, images, System.currentTimeMillis()))
            true
        }
    }

    fun remove(id: String) {
        edit { list -> list.removeAll { it.id == id } }
    }

    fun count(): Int = rows().size

    fun demoCount(): Int = rows().count { Demo.isSeed(it.id) }

    fun reseed(): Int {
        var n = 0
        edit { list ->
            val have = list.map { it.id }.toSet()
            seedRows().forEach { row ->
                if (row.id !in have) {
                    list.add(row)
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
            list.removeAll { Demo.isSeed(it.id) }
            n = before - list.size
            n > 0
        }
        return n
    }

    /** 每个意象出现过几个梦，按次数从多到少 */
    fun stats(): List<Pair<String, Int>> {
        val map = mutableMapOf<String, Int>()
        rows().forEach { d -> d.images.forEach { map[it] = (map[it] ?: 0) + 1 } }
        return map.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
}
