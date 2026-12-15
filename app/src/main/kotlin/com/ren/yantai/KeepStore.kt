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

/** 收藏待读的一篇（不用真连网，先记标题和来源）。[deletedAt] 不为 0 就在回收站里 */
data class Keep(
    val id: String,
    val title: String,
    val from: String,
    val read: Boolean,
    val time: Long,
    val deletedAt: Long = 0L
)

class KeepStore(ctx: Context) : JsonListStore<Keep>(ctx, "keeps.json") {

    override fun encode(v: Keep): JSONObject = JSONObject()
        .put("id", v.id).put("title", v.title)
        .put("from", v.from).put("read", v.read).put("time", v.time)
        .put("deletedAt", v.deletedAt)

    override fun decode(o: JSONObject): Keep = Keep(
        o.optString("id"), o.optString("title"), o.optString("from"),
        o.optBoolean("read"), o.optLong("time"), o.optLong("deletedAt")
    )

    protected override fun seed(): List<Keep> = seedRows()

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

    fun all(): List<Keep> = rows().filter { it.deletedAt == 0L }.sortedByDescending { it.time }

    fun unread(): List<Keep> = all().filter { !it.read }

    fun demoCount(): Int = rows().count { Demo.isSeed(it.id) && it.deletedAt == 0L }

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

    fun add(title: String, from: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        edit { list ->
            list.add(
                Keep(
                    "k-" + System.currentTimeMillis().toString(36), t,
                    from.ifBlank { "手动" }, false, System.currentTimeMillis()
                )
            )
            true
        }
    }

    fun markRead(id: String) {
        edit { list ->
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) {
                false
            } else {
                list[i] = list[i].copy(read = true)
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

    fun trash(): List<Keep> = rows().filter { it.deletedAt != 0L }.sortedByDescending { it.deletedAt }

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

    /** 抽一篇没读的；全都读完了就抽最早的一篇回来 */
    fun draw(): Keep? {
        val spare = unread()
        return if (spare.isNotEmpty()) spare.random() else all().minByOrNull { it.time }
    }
}

/** 反直觉里的收藏，单独存，怕和待读混。入口已砍，这份数据只留不删 */
class FactFavStore(ctx: Context) {
    private val file = File(ctx.applicationContext.filesDir, "factfav.json")

    fun ids(): Set<String> {
        val text = JsonFiles.read(file) ?: return emptySet()
        val arr = runCatching { JSONArray(text) }.getOrNull()
        if (arr == null) {
            JsonFiles.keepBroken(file)
            return emptySet()
        }
        return (0 until arr.length()).mapNotNull {
            runCatching { arr.getString(it) }.getOrNull()
        }.toSet()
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
        if (JsonFiles.write(file, arr.toString())) DataSignals.changed()
        return nowOn
    }
}
