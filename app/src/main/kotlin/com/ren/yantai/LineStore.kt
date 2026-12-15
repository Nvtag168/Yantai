package com.ren.yantai

import android.content.Context
import org.json.JSONObject

/** 一条攒下来的句子（从书里划的线、路上听到的一句话） */
data class Line(val id: String, val text: String, val time: Long)

/**
 * 截句的句子库，另存一个文件，跟碎片分开。
 * 碎片是「我想到的」，句子是「我读到的」，混在一起就分不清了。
 */
class LineStore(ctx: Context) : JsonListStore<Line>(ctx, "lines.json") {

    override fun encode(v: Line): JSONObject =
        JSONObject().put("id", v.id).put("text", v.text).put("time", v.time)

    override fun decode(o: JSONObject): Line =
        Line(o.optString("id"), o.optString("text"), o.optLong("time"))

    protected override fun seed(): List<Line> = seedRows()

    private fun seedRows(): List<Line> {
        val now = System.currentTimeMillis()
        val seed = listOf(
            "人是一根会思想的芦苇",
            "所有的告别都是提前排练过的",
            "风把话吹散，人把话捡起来",
            "所有的故乡都在离开之后才成为故乡",
            "我慢慢地、慢慢地了解到，所谓父女母子一场，只不过意味着，你和他的缘分就是今生今世不断地在目送他的背影渐行渐远",
            "风把树吹成一种手势，好像在跟谁告别",
            "那时候我们以为日子是长的，长得用不完",
            "一个人只要还能被一件小事打动，就还没有彻底麻木",
            "夜里下过雨，早上石板路是黑的，像刚写过的字",
            "他把话说到一半就停了，剩下那半句在空气里慢慢凉掉"
        )
        return seed.mapIndexed { i, t ->
            Line(id = "${Demo.PREFIX}l$i", text = t, time = now - (seed.size - i) * 60_000L)
        }
    }

    fun all(): List<Line> = rows().sortedByDescending { it.time }

    fun add(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        edit { list ->
            list.add(Line("l-" + System.currentTimeMillis().toString(36), t, System.currentTimeMillis()))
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

    /** 随机拼一手：抽 3-5 句，尽量不重复 */
    fun collage(): List<Line> {
        val all = rows()
        if (all.isEmpty()) return emptyList()
        val n = (3..5).random().coerceAtMost(all.size)
        return all.shuffled().take(n)
    }
}
