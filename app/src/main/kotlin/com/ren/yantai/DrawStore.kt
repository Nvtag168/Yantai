package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 一次抽签：抽到的两个词 + 有没有写成 */
data class DrawRecord(
    val id: String,
    val a: String,
    val b: String,
    val lines: Int,
    val time: Long,
    val written: Boolean
)

/** 抽签记录：抽了没写的也留着，写没写一眼看得出 */
class DrawStore(ctx: Context) {
    private val file = File(ctx.filesDir, "draws.json")
    private var cache: MutableList<DrawRecord>? = null

    init {
        if (!file.exists()) {
            val list = seedRows().toMutableList()
            cache = list
            persist(list)
        }
    }

    private fun seedRows(): List<DrawRecord> {
        val now = System.currentTimeMillis()
        return listOf(
            DrawRecord("${Demo.PREFIX}r0", "铁轨", "雪", 4, now - 3 * 86_400_000L, true),
            DrawRecord("${Demo.PREFIX}r1", "玻璃", "信", 0, now - 7 * 86_400_000L, false)
        )
    }

    private fun load(): MutableList<DrawRecord> {
        cache?.let { return it }
        val list = mutableListOf<DrawRecord>()
        if (file.exists()) runCatching {
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    DrawRecord(
                        o.optString("id"), o.optString("a"), o.optString("b"),
                        o.optInt("lines"), o.optLong("time"), o.optBoolean("written")
                    )
                )
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<DrawRecord>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("a", it.a).put("b", it.b)
                    .put("lines", it.lines).put("time", it.time).put("written", it.written)
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    fun all(): List<DrawRecord> = load().sortedByDescending { it.time }

    fun todayCount(): Int {
        val now = java.util.Calendar.getInstance()
        return load().count {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = it.time }
            c.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
                c.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
        }
    }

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

    fun add(a: String, b: String) {
        val list = load()
        list.add(DrawRecord("r-" + System.currentTimeMillis().toString(36), a, b, 0, System.currentTimeMillis(), false))
        persist(list)
    }

    /** 写成了：把这组词标成已写，记下写了几行 */
    fun markWritten(a: String, b: String, lines: Int) {
        val list = load()
        val i = list.indexOfFirst { it.a == a && it.b == b && !it.written }
        if (i >= 0) {
            list[i] = list[i].copy(written = true, lines = lines)
            persist(list)
        } else {
            list.add(
                DrawRecord("r-" + System.currentTimeMillis().toString(36), a, b, lines, System.currentTimeMillis(), true)
            )
            persist(list)
        }
    }
}
