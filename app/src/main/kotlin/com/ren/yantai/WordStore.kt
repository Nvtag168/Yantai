package com.ren.yantai

import android.content.Context

/** 抽灵感词库：内置 / 我的词 / 我的句子，三个来源可切。我的词在齿轮里管。 */
object WordPool {
    const val BUILTIN = "builtin"
    const val MINE = "mine"
    const val SENTENCES = "sentences"
    private const val PREF = "word_pool"

    fun source(ctx: Context): String =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("source", BUILTIN) ?: BUILTIN

    fun setSource(ctx: Context, s: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("source", s).apply()
    }

    fun customWords(ctx: Context): List<String> =
        (ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getStringSet("custom", emptySet()) ?: emptySet()).sorted()

    fun addCustom(ctx: Context, word: String) {
        val w = word.trim()
        if (w.isBlank()) return
        val set = customWords(ctx).toMutableSet()
        set.add(w)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putStringSet("custom", set).apply()
    }

    fun removeCustom(ctx: Context, word: String) {
        val set = customWords(ctx).toMutableSet()
        set.remove(word)
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putStringSet("custom", set).apply()
    }

    /** 从自己的句子里挑词：2-3 字词组按出现次数排，取常出现的 */
    fun wordsFromSentences(texts: List<String>): List<String> {
        val counts = mutableMapOf<String, Int>()
        val stop = setOf("的", "了", "是", "我", "你", "他", "她", "在", "和", "就", "都", "也", "把", "被", "一个", "没有", "什么", "这个", "那个", "我们", "他们", "自己", "时候", "可以", "不是", "就是", "还是", "已经", "因为", "所以", "但是", "如果")
        texts.forEach { text ->
            val clean = text.filter { it.code in 0x3400..0x4DBF || it.code in 0x4E00..0x9FFF }
            for (len in 2..3) {
                for (i in 0..clean.length - len) {
                    val w = clean.substring(i, i + len)
                    if (w in stop || w.any { it.toString() in stop }) continue
                    counts[w] = (counts[w] ?: 0) + 1
                }
            }
        }
        return counts.entries.filter { it.value >= 2 }
            .sortedByDescending { it.value }.take(60).map { it.key }
    }

    fun draw(ctx: Context, sentenceTexts: List<String>): Pair<String, String> {
        val pool = when (source(ctx)) {
            MINE -> customWords(ctx).ifEmpty { Words.pool }
            SENTENCES -> wordsFromSentences(sentenceTexts).ifEmpty { Words.pool }
            else -> Words.pool
        }
        if (pool.size < 2) return Words.drawTwo()
        val a = pool.random()
        var b = pool.random()
        var guard = 0
        while ((b == a || a.contains(b) || b.contains(a)) && guard++ < 30) b = pool.random()
        return a to b
    }
}
