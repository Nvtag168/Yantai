package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 一条碎片 */
data class Snip(
    val id: String,
    val text: String,
    val tag: String,
    val time: Long
)

object Tags {
    val all = listOf("灵感", "待办", "情绪", "句子")
}

/**
 * 存在 App 私有目录下的一个 json 文件里。
 * 第一版不引数据库：碎片条数顶多几千，整份读进内存再整份写回足够快，
 * 而且出问题的时候可以直接拿记事本打开看，不用连 adb 查表。
 */
class Store(ctx: Context) {
    private val file = File(ctx.filesDir, "snips.json")
    private var cache: MutableList<Snip>? = null

    init {
        // 只在文件真不存在时灌一次。不能用「列表空了就灌」——
        // 那样他把示例全删掉、重启又全回来，等于删不掉。
        if (!file.exists()) {
            val list = seedRows().toMutableList()
            cache = list
            persist(list)
        }
    }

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

    private fun load(): MutableList<Snip> {
        cache?.let { return it }
        val list = mutableListOf<Snip>()
        if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        Snip(
                            id = o.optString("id"),
                            text = o.optString("text"),
                            tag = o.optString("tag", Tags.all.first()),
                            time = o.optLong("time")
                        )
                    )
                }
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<Snip>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("text", it.text)
                    .put("tag", it.tag)
                    .put("time", it.time)
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    /** 全部碎片，新的在前 */
    fun all(): List<Snip> = load().sortedByDescending { it.time }

    /**
     * 丢掉内存缓存，下次读时重新读文件。
     * 悬浮窗存速记走的是另一个 Store 实例、直接写文件；
     * 主界面这个实例不重读的话看不到新条目，再写一次还会把悬浮窗存的覆盖掉。
     */
    fun reload() {
        cache = null
    }

    fun add(text: String, tag: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val list = load()
        list.add(
            Snip(
                id = "s-" + System.currentTimeMillis().toString(36),
                text = t, tag = tag, time = System.currentTimeMillis()
            )
        )
        persist(list)
    }

    fun remove(id: String) {
        val list = load()
        list.removeAll { it.id == id }
        persist(list)
    }

    fun count(): Int = load().size

    fun demoCount(): Int = load().count { Demo.isSeed(it.id) }

    /** 重新载入示例：缺哪条补哪条，自己写的一条不动 */
    fun reseed(): Int {
        val list = load()
        val have = list.map { it.id }.toSet()
        var n = 0
        seedRows().forEach { row ->
            if (row.id !in have) {
                list.add(row)
                n++
            }
        }
        if (n > 0) persist(list)
        return n
    }

    /** 只删示例 */
    fun clearDemo(): Int {
        val list = load()
        val before = list.size
        list.removeAll { Demo.isSeed(it.id) }
        val n = before - list.size
        if (n > 0) persist(list)
        return n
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
