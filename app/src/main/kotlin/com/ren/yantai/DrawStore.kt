package com.ren.yantai

import android.content.Context
import org.json.JSONObject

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
class DrawStore(ctx: Context) : JsonListStore<DrawRecord>(ctx, "draws.json") {

    override fun encode(v: DrawRecord): JSONObject = JSONObject()
        .put("id", v.id).put("a", v.a).put("b", v.b)
        .put("lines", v.lines).put("time", v.time).put("written", v.written)

    override fun decode(o: JSONObject): DrawRecord = DrawRecord(
        o.optString("id"), o.optString("a"), o.optString("b"),
        o.optInt("lines"), o.optLong("time"), o.optBoolean("written")
    )

    protected override fun seed(): List<DrawRecord> = seedRows()

    private fun seedRows(): List<DrawRecord> {
        val now = System.currentTimeMillis()
        return listOf(
            DrawRecord("${Demo.PREFIX}r0", "铁轨", "雪", 4, now - 3 * 86_400_000L, true),
            DrawRecord("${Demo.PREFIX}r1", "玻璃", "信", 0, now - 7 * 86_400_000L, false)
        )
    }

    fun all(): List<DrawRecord> = rows().sortedByDescending { it.time }

    fun todayCount(): Int {
        val now = java.util.Calendar.getInstance()
        return rows().count {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = it.time }
            c.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
                c.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
        }
    }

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

    fun add(a: String, b: String) {
        edit { list ->
            list.add(DrawRecord("r-" + System.currentTimeMillis().toString(36), a, b, 0, System.currentTimeMillis(), false))
            true
        }
    }

    /** 写成了：把这组词标成已写，记下写了几行 */
    fun markWritten(a: String, b: String, lines: Int) {
        edit { list ->
            val i = list.indexOfFirst { it.a == a && it.b == b && !it.written }
            if (i >= 0) {
                list[i] = list[i].copy(written = true, lines = lines)
            } else {
                list.add(
                    DrawRecord("r-" + System.currentTimeMillis().toString(36), a, b, lines, System.currentTimeMillis(), true)
                )
            }
            true
        }
    }
}
