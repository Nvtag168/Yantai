package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 一条引文 = 句子 + 出处 + 核对状态。
 * 写论文、写稿最痛的一步，是把句子摆进正文之后还得回去找页码；
 * 这页管的就是「这句话是从哪儿来的」。
 */
data class Citation(
    val id: String,
    val text: String,
    val source: String,     // 《社会学的想象力》· 米尔斯 · 第 47 页
    val capturedAt: Long,
    val verified: Boolean
)

class CiteStore(ctx: Context) {
    private val file = File(ctx.filesDir, "cites.json")
    private var cache: MutableList<Citation>? = null

    init {
        if (!file.exists()) {
            val list = seedRows().toMutableList()
            cache = list
            persist(list)
        }
    }

    private fun seedRows(): List<Citation> {
        val now = System.currentTimeMillis()
        return listOf(
            Citation(
                "${Demo.PREFIX}c0",
                "记忆是有时辰的，早上记下的东西，晚上会自己回来一次。",
                "《社会学的想象力》· 米尔斯 · 第 47 页",
                now - 5 * 86_400_000L, true
            ),
            Citation(
                "${Demo.PREFIX}c1",
                "人不是被事件推动的，是被自己对事件的解释推动的。",
                "",
                now - 7 * 86_400_000L, false
            ),
            Citation(
                "${Demo.PREFIX}c2",
                "慢下来的时候，句子才有地方落。",
                "",
                now - 9 * 86_400_000L, false
            )
        )
    }

    private fun load(): MutableList<Citation> {
        cache?.let { return it }
        val list = mutableListOf<Citation>()
        if (file.exists()) runCatching {
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Citation(
                        o.optString("id"), o.optString("text"), o.optString("source"),
                        o.optLong("capturedAt"), o.optBoolean("verified")
                    )
                )
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<Citation>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("text", it.text)
                    .put("source", it.source).put("capturedAt", it.capturedAt)
                    .put("verified", it.verified)
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    fun all(): List<Citation> = load().sortedByDescending { it.capturedAt }

    /** 没写出处、等着归位的 */
    fun pending(): List<Citation> = all().filter { it.source.isBlank() }

    /** 写好出处的 */
    fun sourced(): List<Citation> = all().filter { it.source.isNotBlank() }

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

    fun add(text: String, source: String = "") {
        val t = text.trim()
        if (t.isEmpty()) return
        val list = load()
        list.add(
            Citation(
                "c-" + System.currentTimeMillis().toString(36), t, source.trim(),
                System.currentTimeMillis(), source.isNotBlank()
            )
        )
        persist(list)
    }

    fun setSource(id: String, source: String) {
        val list = load()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        val s = source.trim()
        list[i] = list[i].copy(source = s, verified = s.isNotBlank())
        persist(list)
    }

    fun toggleVerified(id: String) {
        val list = load()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        list[i] = list[i].copy(verified = !list[i].verified)
        persist(list)
    }

    fun remove(id: String) {
        val list = load()
        list.removeAll { it.id == id }
        persist(list)
    }

    /** 插入稿子时带出处的写法 */
    fun formatted(c: Citation): String =
        if (c.source.isBlank()) c.text else "${c.text}（${c.source}）"
}
