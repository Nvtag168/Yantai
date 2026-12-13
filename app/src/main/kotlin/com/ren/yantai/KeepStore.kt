package com.ren.yantai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** 一条反直觉冷知识。入口已在 v1.4.0.0 砍掉，代码留着备查，不再出现在界面上。 */
data class Fact(val id: String, val assumed: String, val truth: String)

object Facts {
    /** 内置一组，离线也能用。真正的写作 App 应该能自己加，先留这个入口 */
    val builtin = listOf(
        Fact("f1", "闪电会两次击中同一个地方", "不会。高塔和尖顶被反复击中，因为电场在那儿最强；平地就不一样了。"),
        Fact("f2", "舌头有味觉分区，甜在舌尖、苦在舌根", "分区图是误读出来的。舌头上到处都能尝出各种味道，只是敏感度略有差别。"),
        Fact("f3", "人一生只用了大脑的百分之十", "这是个广告词。任何一个动作、任何一刻，大脑都是整体在运转。"),
        Fact("f4", "金鱼只有三秒记忆", "金鱼能记住几个月前的事，还能学会按按钮换食物。"),
        Fact("f5", "冬天更容易感冒是因为外面冷", "是因为冬天人挤在通风差的屋里，病毒更好传。冷本身不致病。"),
        Fact("f6", "剃毛会让毛发长得更粗更快", "刚剃完的毛茬横截面是平的，摸起来扎手，看着也粗。毛囊没变，长出来的还是一样的毛。"),
        Fact("f7", "拿破仑很矮", "按当时法国的尺换算，他大约一米六八，比同龄法国男子的平均身高还高一点。"),
        Fact("f8", "把口香糖吞下去要七年才消化", "不会。它确实不被消化，但跟别的食物残渣一样，几天内就排出去了。"),
        Fact("f9", "热水比冷水结冰慢，这是常识", "反过来才怪：姆潘巴效应是说热的水有时反而先结冰，前提条件很挑，不是普遍规律。"),
        Fact("f10", "北极熊的毛是白色的", "毛是透明的空心管，看着白是因为散射光。皮是黑的，为了吸热。"),
        Fact("f11", "人睡觉时身体几乎不动", "一晚上要翻几十次身，只是自己不记得。不动反而会压出问题。"),
        Fact("f12", "读得慢就记得牢", "多数情况下相反。读得太慢，注意力反而散，理解和记忆都下降。")
    )

    /** 按日期取一条，同一天总是同一条，不会刷一下就变 */
    fun ofDay(offset: Int = 0): Fact {
        val d = LocalDate.now().plusDays(offset.toLong())
        val idx = ((d.toEpochDay() % builtin.size + builtin.size) % builtin.size).toInt()
        return builtin[idx]
    }
}

/** 收藏待读的一篇（不用真连网，先记标题和来源） */
data class Keep(val id: String, val title: String, val from: String, val read: Boolean, val time: Long)

class KeepStore(ctx: Context) {
    private val file = File(ctx.filesDir, "keeps.json")
    private var cache: MutableList<Keep>? = null

    init {
        if (!file.exists()) {
            val list = seedRows().toMutableList()
            cache = list
            persist(list)
        }
    }

    private fun seedRows(): List<Keep> {
        val now = System.currentTimeMillis()
        return listOf(
            Keep("${Demo.PREFIX}k0", "为什么我们记不住刚读过的书", "微信读书", false, now - 6 * 86_400_000L),
            Keep("${Demo.PREFIX}k1", "写作是把自己想清楚的过程", "公众号", false, now - 4 * 86_400_000L),
            Keep("${Demo.PREFIX}k2", "一个句子里的节奏", "豆瓣", false, now - 3 * 86_400_000L),
            Keep("${Demo.PREFIX}k3", "潮湿地方的记忆", "微信读书", true, now - 9 * 86_400_000L),
            Keep("${Demo.PREFIX}k4", "别用形容词，用动作", "公众号", false, now - 2 * 86_400_000L)
        )
    }

    private fun load(): MutableList<Keep> {
        cache?.let { return it }
        val list = mutableListOf<Keep>()
        if (file.exists()) {
            runCatching {
                val arr = JSONArray(file.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        Keep(
                            o.optString("id"), o.optString("title"), o.optString("from"),
                            o.optBoolean("read"), o.optLong("time")
                        )
                    )
                }
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<Keep>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("title", it.title)
                    .put("from", it.from).put("read", it.read).put("time", it.time)
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    fun all(): List<Keep> = load().sortedByDescending { it.time }

    fun unread(): List<Keep> = all().filter { !it.read }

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

    fun add(title: String, from: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        val list = load()
        list.add(Keep("k-" + System.currentTimeMillis().toString(36), t, from.ifBlank { "手动" }, false, System.currentTimeMillis()))
        persist(list)
    }

    fun markRead(id: String) {
        val list = load()
        list.firstOrNull { it.id == id }?.let {
            val i = list.indexOf(it)
            list[i] = it.copy(read = true)
            persist(list)
        }
    }

    fun remove(id: String) {
        val list = load()
        list.removeAll { it.id == id }
        persist(list)
    }

    /** 抽一篇没读的；全都读完了就抽最早的一篇回来 */
    fun draw(): Keep? {
        val spare = unread()
        return if (spare.isNotEmpty()) spare.random() else all().minByOrNull { it.time }
    }
}

/** 反直觉里的收藏，单独存，怕和待读混 */
class FactFavStore(ctx: Context) {
    private val file = File(ctx.filesDir, "factfav.json")

    fun ids(): Set<String> {
        if (!file.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        }.getOrDefault(emptySet())
    }

    fun toggle(id: String): Boolean {
        val cur = ids().toMutableSet()
        val nowOn = if (id in cur) {
            cur.remove(id); false
        } else {
            cur.add(id); true
        }
        val arr = JSONArray()
        cur.forEach { arr.put(it) }
        runCatching { file.writeText(arr.toString()) }
        return nowOn
    }
}
