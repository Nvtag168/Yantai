package com.ren.yantai

import android.content.Context
import org.json.JSONObject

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
    val verified: Boolean,
    val deletedAt: Long = 0L   // 不为 0 就在回收站里
)

class CiteStore(ctx: Context) : JsonListStore<Citation>(ctx, "cites.json") {

    override fun encode(v: Citation): JSONObject = JSONObject()
        .put("id", v.id).put("text", v.text)
        .put("source", v.source).put("capturedAt", v.capturedAt)
        .put("verified", v.verified).put("deletedAt", v.deletedAt)

    override fun decode(o: JSONObject): Citation = Citation(
        o.optString("id"), o.optString("text"), o.optString("source"),
        o.optLong("capturedAt"), o.optBoolean("verified"), o.optLong("deletedAt")
    )

    protected override fun seed(): List<Citation> = seedRows()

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

    fun all(): List<Citation> = rows().filter { it.deletedAt == 0L }.sortedByDescending { it.capturedAt }

    /** 没写出处、等着归位的 */
    fun pending(): List<Citation> = all().filter { it.source.isBlank() }

    /** 写好出处的 */
    fun sourced(): List<Citation> = all().filter { it.source.isNotBlank() }

    fun count(): Int = rows().count { it.deletedAt == 0L }

    fun demoCount(): Int = rows().count { Demo.isSeed(it.id) && it.deletedAt == 0L }

    /** 重新载入示例：缺哪条补哪条，被删进回收站的示例也捞回来 */
    fun reseed(): Int {
        var n = 0
        edit { list ->
            seedRows().forEach { row ->
                val i = list.indexOfFirst { it.id == row.id }
                if (i < 0) {
                    list.add(row)
                    n++
                } else if (list[i].deletedAt != 0L) {
                    list[i] = list[i].copy(deletedAt = 0L)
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

    fun add(text: String, source: String = "") {
        val t = text.trim()
        if (t.isEmpty()) return
        edit { list ->
            list.add(
                Citation(
                    "c-" + System.currentTimeMillis().toString(36), t, source.trim(),
                    System.currentTimeMillis(), source.isNotBlank()
                )
            )
            true
        }
    }

    fun setSource(id: String, source: String) {
        val s = source.trim()
        edit { list ->
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) {
                false
            } else {
                list[i] = list[i].copy(source = s, verified = s.isNotBlank())
                true
            }
        }
    }

    fun toggleVerified(id: String) {
        edit { list ->
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) {
                false
            } else {
                list[i] = list[i].copy(verified = !list[i].verified)
                true
            }
        }
    }

    fun trash(id: String) {
        val now = System.currentTimeMillis()
        edit { list ->
            val i = list.indexOfFirst { it.id == id && it.deletedAt == 0L }
            if (i < 0) {
                false
            } else {
                list[i] = list[i].copy(deletedAt = now)
                true
            }
        }
    }

    fun restore(id: String) {
        edit { list ->
            val i = list.indexOfFirst { it.id == id && it.deletedAt != 0L }
            if (i < 0) {
                false
            } else {
                list[i] = list[i].copy(deletedAt = 0L)
                true
            }
        }
    }

    fun trash(): List<Citation> = rows().filter { it.deletedAt != 0L }.sortedByDescending { it.deletedAt }

    fun trashCount(): Int = rows().count { it.deletedAt != 0L }

    fun purge(id: String) {
        edit { list -> list.removeAll { it.id == id && it.deletedAt != 0L } }
    }

    fun purgeAll(): Int {
        var n = 0
        edit { list ->
            val before = list.size
            list.removeAll { it.deletedAt != 0L }
            n = before - list.size
            n > 0
        }
        return n
    }

    /** 插入稿子时带出处的写法 */
    fun formatted(c: Citation): String =
        if (c.source.isBlank()) c.text else "${c.text}（${c.source}）"
}
