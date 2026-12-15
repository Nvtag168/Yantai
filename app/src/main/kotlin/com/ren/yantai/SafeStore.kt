package com.ren.yantai

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 「数据变了」的进程内信号。
 *
 * 悬浮窗、控制中心磁贴、通知里的速记写进同一个 Store 之后发一下，
 * 主界面收到就重读并刷新。砚台在前台时点悬浮球不会让 Activity pause，
 * 光靠 ON_RESUME 是等不到这一下的。
 */
object DataSignals {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun listen(onChanged: () -> Unit): () -> Unit {
        listeners.add(onChanged)
        return { listeners.remove(onChanged) }
    }

    fun changed() {
        val fire = { listeners.forEach { runCatching { it() } } }
        if (Looper.myLooper() == Looper.getMainLooper()) fire() else main.post(fire)
    }
}

/**
 * 一个 json 文件怎么落盘，所有 store 共用这一份。
 *
 * 写：先写 xxx.json.tmp、fsync，再 rename 顶掉正式文件。
 * 写到一半被杀或断电，正式文件还是上一份完整的，不会剩下半截 json。
 */
internal object JsonFiles {
    fun tmpOf(file: File) = File(file.parentFile, file.name + ".tmp")
    fun bakOf(file: File) = File(file.parentFile, file.name + ".bak")

    fun read(file: File): String? =
        if (!file.exists()) null else runCatching { file.readText() }.getOrNull()

    /** 返回是否落盘成功 */
    fun write(file: File, text: String): Boolean = runCatching {
        val tmp = tmpOf(file)
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            // 个别机型 rename 到已存在的文件会失败，退回「删掉旧的再 rename」
            file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
        true
    }.getOrDefault(false)

    /** 写之前把上一份读得通的文件留成 .bak；读坏过的那份不拿它盖好备份 */
    fun backup(file: File) {
        if (!file.exists()) return
        runCatching { file.copyTo(bakOf(file), overwrite = true) }
    }

    /** 解析不了时把原文件原样留成 .bak。已经有 .bak 就不动它，绝不覆盖 */
    fun keepBroken(file: File) {
        if (!file.exists()) return
        val bak = bakOf(file)
        if (bak.exists()) return
        runCatching { file.copyTo(bak, overwrite = false) }
    }
}

/**
 * 「整份数据存成一个 json 数组」的 store 基类，速记 / 句子 / 我的词 / 梦 / 待读 / 引文 / 抽签共用。
 *
 * 三道保险：
 * 1. 每次改数据前先从磁盘重读再合并，内存里的旧列表不再直接整份写回，
 *    别处（悬浮窗）刚存的那条不会被这边的一次保存盖掉。
 * 2. 写临时文件再 rename，正式文件要么是旧的要么是新的，不会是半截。
 * 3. 解析失败时把原文件留成 .bak，不让一次读坏连带把全部数据清空。
 */
abstract class JsonListStore<T>(ctx: Context, name: String) {
    private val file = File(ctx.applicationContext.filesDir, name)
    private val lock = Any()
    private var cache: MutableList<T>? = null
    /** 上一次读盘读通了没有：决定这次写之前要不要留 .bak */
    private var healthy = true

    protected abstract fun encode(v: T): JSONObject

    protected abstract fun decode(o: JSONObject): T

    /** 文件第一次出现时灌的示例；没有示例就返回空表 */
    protected open fun seed(): List<T> = emptyList()

    /** 只读快照，走缓存 */
    protected fun rows(): MutableList<T> = synchronized(lock) { cache ?: readFromDisk() }

    /**
     * 改数据：先重读磁盘再改，改完原子写回。
     * [block] 返回 true 才算真改了，才落盘。
     */
    protected fun edit(block: (MutableList<T>) -> Boolean) {
        synchronized(lock) {
            val list = readFromDisk()
            if (!block(list)) return
            writeToDisk(list, notify = true)
        }
    }

    /** 丢掉内存缓存，下次读时重新读文件 */
    fun reload() = synchronized(lock) { cache = null }

    private fun readFromDisk(): MutableList<T> {
        if (!file.exists()) {
            val first = seed().toMutableList()
            cache = first
            if (first.isNotEmpty()) writeToDisk(first, notify = false)
            return first
        }
        val arr = JsonFiles.read(file)?.let { runCatching { JSONArray(it) }.getOrNull() }
        if (arr == null) {
            // 读坏了：原文件留成 .bak，这一次先当空的，别在上面继续写
            JsonFiles.keepBroken(file)
            healthy = false
            return mutableListOf<T>().also { cache = it }
        }
        healthy = true
        val list = mutableListOf<T>()
        for (i in 0 until arr.length()) {
            // 单条坏了只丢这一条，不再连累后面所有条目
            runCatching { list.add(decode(arr.getJSONObject(i))) }
        }
        cache = list
        return list
    }

    private fun writeToDisk(list: MutableList<T>, notify: Boolean) {
        val arr = JSONArray()
        list.forEach { arr.put(encode(it)) }
        if (healthy) JsonFiles.backup(file)
        val ok = JsonFiles.write(file, arr.toString())
        if (ok) healthy = true
        cache = list
        if (ok && notify) DataSignals.changed()
    }
}
