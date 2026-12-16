package com.ren.yantai

import android.content.Context
import org.json.JSONObject

/** 一条碎片。[deletedAt] 不为 0 就是进了回收站，界面上不再出现 */
data class Snip(
    val id: String,
    val text: String,
    val tag: String,
    val time: Long,
    val deletedAt: Long = 0L
)

object Tags {
    val all = listOf("灵感", "待办", "情绪", "句子")
}

/**
 * 存在 App 私有目录下的一个 json 文件里。
 * 第一版不引数据库：碎片条数顶多几千，整份读进内存再整份写回足够快，
 * 而且出问题的时候可以直接拿记事本打开看，不用连 adb 查表。
 *
 * 全进程只有一份（[get]）：悬浮窗、控制中心磁贴、通知和主界面写的是同一份内存、
 * 同一个文件，不再各拿一个实例互相覆盖。落盘的安全性在 [JsonListStore] 里。
 */
class Store private constructor(ctx: Context) : JsonListStore<Snip>(ctx, "snips.json") {

    override fun encode(v: Snip): JSONObject = JSONObject()
        .put("id", v.id)
        .put("text", v.text)
        .put("tag", v.tag)
        .put("time", v.time)
        .put("deletedAt", v.deletedAt)

    override fun decode(o: JSONObject): Snip = Snip(
        id = o.getString("id").also { require(it.isNotBlank()) },
        text = o.getString("text"),
        tag = o.optString("tag", Tags.all.first()),
        time = o.optLong("time"),
        deletedAt = o.optLong("deletedAt")
    )

    // 只在文件真不存在时灌一次。不能用「列表空了就灌」——
    // 那样他把示例全删掉、重启又全回来，等于删不掉。
    protected override fun seed(): List<Snip> = seedRows()

    /** 示例碎片：id 带 seed- 前缀，「清除示例数据」靠它认 */
    private fun seedRows(): List<Snip> {
        val now = System.currentTimeMillis()
        val seed = listOf(
            "灵感" to "雨停之后路面反光，像有人在街上铺了一条河",
            "待办" to "把周三那节的笔记补到第三章",
            "情绪" to "今天出门忘了带伞，反而没觉得烦",
            "句子" to "黄昏是白天和夜晚之间那段没人认领的时间"
        )
        return seed.mapIndexed { i, (tag, text) ->
            Snip(id = "${Demo.PREFIX}s$i", text = text, tag = tag, time = now - (seed.size - i) * 60_000L)
        }
    }

    /** 没删的那些碎片，新的在前 */
    fun all(): List<Snip> = rows().filter { it.deletedAt == 0L }.sortedByDescending { it.time }

    fun add(text: String, tag: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        return edit { list ->
            list.add(
                Snip(
                    id = "s-" + System.currentTimeMillis().toString(36),
                    text = t, tag = tag, time = System.currentTimeMillis()
                )
            )
            true
        }
    }

    /** 软删除：只打一个删除时间，条目挪进回收站，文件里还在 */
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

    /** 从回收站捡回来 */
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

    /** 回收站里的，最近删的在前 */
    fun trash(): List<Snip> = rows().filter { it.deletedAt != 0L }.sortedByDescending { it.deletedAt }

    fun trashCount(): Int = rows().count { it.deletedAt != 0L }

    /** 彻底删掉一条，不进回收站 */
    fun purge(id: String) {
        edit { list -> list.removeAll { it.id == id && it.deletedAt != 0L } }
    }

    /** 清空回收站，返回清掉几条 */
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

    fun count(): Int = rows().count { it.deletedAt == 0L }

    fun demoCount(): Int = rows().count { Demo.isSeed(it.id) && it.deletedAt == 0L }

    /** 重新载入示例：缺哪条补哪条，被删进回收站的示例也捞回来，自己写的一条不动 */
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

    /** 只删示例 */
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

    companion object {
        @Volatile
        private var inst: Store? = null

        fun get(ctx: Context): Store = inst ?: synchronized(this) {
            inst ?: Store(ctx.applicationContext).also { inst = it }
        }
    }
}

/** 抽签用的意象词库。都是能落地的具体东西，不抽象，配起来才出画面。 */
object Words {
    val pool = listOf(
        "雨", "镜子", "旧钥匙", "走廊", "橘子", "铁丝网", "潮水", "褪色",
        "电梯", "晚风", "玻璃", "蚂蚁", "钟", "楼梯", "水壶", "晾衣绳",
        "路灯", "抽屉", "影子", "铁轨", "汽水", "面包", "白纸", "楼梯口",
        "晾着的衬衫", "蝉", "门槛", "井", "信封", "窗台", "瓷碗", "烟",
        "脚印", "月亮", "锈", "梯子", "毛巾", "石板", "车票", "硬币",
        "舌头", "指节", "口袋", "电线", "冰块", "沙", "盐", "巷口"
    )

    /** 抽两个不相邻的词 */
    fun drawTwo(): Pair<String, String> {
        val a = pool.random()
        var b = pool.random()
        var guard = 0
        while (b == a && guard++ < 30) b = pool.random()
        return a to b
    }
}
