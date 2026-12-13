package com.ren.yantai

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * 打磨页：稿子贴进来，一次看三件事。
 * 朗读一遍听拗口；句子长短看节奏；重复用词分「自动找」和「我填的词」。
 * 都是本地规则，不联网。以前填的词还存在原来的文件里，没删。
 */
@Composable
fun PolishScreen(
    mines: MineStore,
    version: Int,
    onChanged: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var autoMode by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var pickedWord by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }

    val myWords = remember(version) { mines.all() }
    val myHits = remember(text, version) { mines.scan(text) }
    val autoHits = remember(text) { autoRepeats(text) }
    val sentences = remember(text) { sentenceLengths(text) }
    val charCount = remember(text) { text.count { !it.isWhitespace() } }
    val paraCount = remember(text) {
        text.split(Regex("\\n\\s*\\n|\\n")).count { it.isNotBlank() }
    }

    // ── 朗读：用系统语音，音色看手机自带的
    val ctx = LocalContext.current
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var ttsNote by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = engine?.setLanguage(Locale.CHINA)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsNote = "这台手机的系统语音不支持中文，朗读用不了。去系统设置里装中文语音包，或者先看下面两项。"
                } else {
                    ttsReady = true
                }
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { speaking = true }
                    override fun onDone(id: String?) { speaking = false }
                    @Deprecated("deprecated")
                    override fun onError(id: String?) { speaking = false }
                    override fun onError(id: String?, code: Int) { speaking = false }
                })
            } else {
                ttsNote = "这台手机没有可用的系统语音，朗读用不了。先看下面两项。"
            }
        }
        tts = engine
        onDispose {
            engine?.stop()
            engine?.shutdown()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        PageTitle("打磨", "贴一段稿子，听一遍、看长短、找重复。", Modifier.fallingIn(0))

        Spacer(Modifier.height(14.dp))

        // ── 墨卡：这篇稿子的概况
        InkCard(Modifier.fallingIn(1)) {
            if (text.isBlank()) {
                Text(
                    "稿子贴进来",
                    fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
                    fontFamily = T.serif, color = T.inkBig
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "朗读、句子长短、重复用词，一次看完。耳朵比眼睛挑毛病准。",
                    fontSize = Ty.body, color = T.inkSub, lineHeight = 22.sp
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    HNum("$charCount", "字")
                    Spacer(Modifier.width(16.dp))
                    Text(
                        "${sentences.size} 句 · $paraCount 段",
                        fontSize = Ty.body, color = T.inkSub
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        autoHits.isNotEmpty() ->
                            "重复最多的是「${autoHits.first().first}」，用了 ${autoHits.first().second} 次。"
                        sentences.any { it > 40 } ->
                            "有句子超过 40 字，朗读一遍听听喘不喘。"
                        else -> "没看出明显的重复和长句，朗读一遍再确认。"
                    },
                    fontSize = Ty.body, color = T.inkSub, lineHeight = 22.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 稿子 + 朗读
        PaperCard(Modifier.fallingIn(2)) {
            BlockTitle("稿子", if (charCount > 0) "$charCount 字" else "贴进来或直接写")
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().heightIn(min = 140.dp)) {
                if (text.isEmpty()) {
                    Text("把写好的稿子贴在这儿", fontSize = 15.sp, color = T.faint, fontFamily = T.serif)
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    textStyle = TextStyle(fontSize = 15.sp, color = T.ink, fontFamily = T.serif, lineHeight = 27.sp),
                    cursorBrush = SolidColor(T.ac),
                    visualTransformation = remember(version, autoMode) {
                        if (autoMode) VisualTransformation.None else WordHighlight(mines)
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
            Row {
                Box(Modifier.weight(1f)) {
                    PButton(
                        if (speaking) "停下" else "朗读一遍",
                        enabled = text.isNotBlank() && (ttsReady || speaking)
                    ) {
                        if (speaking) {
                            tts?.stop()
                            speaking = false
                        } else {
                            speaking = true
                            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "polish-read")
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    GhostButton("清空") {
                        tts?.stop()
                        speaking = false
                        text = ""
                    }
                }
            }
            if (ttsNote.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(ttsNote, fontSize = Ty.note, color = T.faint, lineHeight = 18.sp)
            } else if (text.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("读的时候留意：拗口、重复、断句不对的地方，耳朵先听出来。", fontSize = Ty.note, color = T.faint, lineHeight = 18.sp)
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 句子长短
        PaperCard(Modifier.fallingIn(3)) {
            BlockTitle("句子长短", if (sentences.isEmpty()) "还没稿子" else "共 ${sentences.size} 句")
            Spacer(Modifier.height(10.dp))
            if (sentences.isEmpty()) {
                Text("贴了稿子，这里把每句多长画成条。连续几句一样长，读起来就平。", fontSize = Ty.body, color = T.mut, lineHeight = 22.sp)
            } else {
                val avg = sentences.average()
                val longest = sentences.max()
                var run = 0
                var maxRun = 0
                sentences.forEach { len ->
                    run = if (len > 35) run + 1 else 0
                    if (run > maxRun) maxRun = run
                }
                Text(
                    "平均每句 ${"%.0f".format(avg)} 字，最长一句 $longest 字。" +
                        when {
                            maxRun >= 3 -> "有 $maxRun 句连着超过 35 字，中间插一句短的缓一缓。"
                            longest > 50 -> "最长那句偏长，看看能不能拆成两句。"
                            sentences.size >= 4 && sentences.max() - sentences.min() <= 6 ->
                                "每句长短太接近，节奏容易平，试着放一句短的。"
                            else -> "长短有变化，节奏没大问题。"
                        },
                    fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                )
                Spacer(Modifier.height(12.dp))
                sentences.take(14).forEachIndexed { i, len ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("第${i + 1}句", fontSize = Ty.note, color = T.mut, modifier = Modifier.width(46.dp))
                        Box(Modifier.weight(1f)) { Prog(len.toFloat() / longest.toFloat()) }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "$len 字",
                            fontSize = Ty.body,
                            fontWeight = if (len > 40) FontWeight.Bold else FontWeight.Normal,
                            color = if (len > 40) T.seal else T.ink,
                            modifier = Modifier.width(48.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (sentences.size > 14) {
                    Text("只画了前 14 句，后面还有 ${sentences.size - 14} 句。", fontSize = Ty.note, color = T.faint)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 重复用词
        PaperCard(Modifier.fallingIn(4)) {
            BlockTitle("重复用词", if (autoMode) "自动找" else "我填的词")
            Spacer(Modifier.height(10.dp))
            Row {
                Box(Modifier.weight(1f)) {
                    if (autoMode) PButton("自动找") { } else GhostButton("自动找") { autoMode = true }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (!autoMode) PButton("我填的词") { } else GhostButton("我填的词") { autoMode = false }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (autoMode) {
                when {
                    text.isBlank() ->
                        Text("不用先想好查什么词。贴了稿子，它自己找重复最多的词。", fontSize = Ty.body, color = T.mut, lineHeight = 22.sp)
                    autoHits.isEmpty() ->
                        Text("没找到明显重复的词，这篇用词挺干净。", fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp)
                    else -> {
                        autoHits.forEachIndexed { i, (word, n) ->
                            RowLine(
                                left = "「$word」",
                                right = "$n 次",
                                last = i == autoHits.lastIndex
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("本地数出来的，不联网。次数多不一定是毛病，自己判断要不要换个说法。", fontSize = Ty.note, color = T.faint, lineHeight = 18.sp)
                    }
                }
            } else {
                if (myWords.isEmpty()) {
                    Text("还没填过词。把你总爱用的口头禅填进来，贴稿子时它帮你盯着。", fontSize = Ty.body, color = T.mut, lineHeight = 22.sp)
                } else {
                    FlowRowSimple {
                        myWords.forEach { m ->
                            Box(
                                Modifier.padding(end = 6.dp, bottom = 6.dp)
                                    .pressClickable {
                                        pickedWord = if (pickedWord == m.word) null else m.word
                                        confirmRemove = false
                                    }
                            ) {
                                Tag(
                                    "${m.word} · 这篇 ${myHits[m.word] ?: 0} 次",
                                    accent = pickedWord == m.word, square = true
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("点一个词可以删掉它；稿子里命中的词会标红。", fontSize = Ty.note, color = T.faint)
                    val picked = myWords.firstOrNull { it.word == pickedWord }
                    if (picked != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "「${picked.word}」这篇 ${myHits[picked.word] ?: 0} 次" +
                                    if (picked.count > 0) "，以前计过 ${picked.count} 次" else "",
                                fontSize = Ty.body, color = T.ink2, modifier = Modifier.weight(1f)
                            )
                            Box(Modifier.width(118.dp)) {
                                GhostButton(if (confirmRemove) "再点确认删除" else "删掉这个词") {
                                    if (confirmRemove) {
                                        mines.remove(picked.word)
                                        pickedWord = null
                                        confirmRemove = false
                                        onChanged()
                                    } else confirmRemove = true
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (adding) {
                    PaperField(draft, { draft = it }, "一个词，比如「其实」")
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Box(Modifier.weight(1f)) { GhostButton("收起") { adding = false } }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            PButton("加进来", enabled = draft.isNotBlank()) {
                                mines.add(draft)
                                draft = ""
                                adding = false
                                onChanged()
                            }
                        }
                    }
                } else {
                    GhostButton("加一个词") { adding = true }
                }
            }
        }

        Spacer(Modifier.height(110.dp))
    }
}

/** 每句多少字：按句号、问号、叹号、分号和换行切，标点不算字 */
private fun sentenceLengths(text: String): List<Int> =
    text.split(Regex("[。！？!?…；;\\n]+"))
        .map { part -> part.count { !it.isWhitespace() && it !in "，、：:「」『』（）()《》〈〉“”‘’·—-" } }
        .filter { it > 0 }

/**
 * 自动找重复：数 2 到 4 字的词组出现几次。
 * 长词组盖住它里面的短词组时，只留长的，免得一个词报三遍。
 */
private fun autoRepeats(text: String): List<Pair<String, Int>> {
    val runs = Regex("[\\u4e00-\\u9fff]+").findAll(text).map { it.value }.toList()
    if (runs.sumOf { it.length } < 20) return emptyList()
    val filler = setOf(
        "的了", "了的", "是的", "的是", "我的", "你的", "他的", "她的",
        "我们", "你们", "他们", "她们", "一个", "这个", "那个", "什么",
        "怎么", "没有", "可以", "不是", "已经", "还是", "或者",
        "然后的", "的时候", "了一下"
    )
    val counts = mutableMapOf<String, Int>()
    for (run in runs) {
        for (len in 2..4) {
            if (run.length < len) continue
            for (i in 0..run.length - len) {
                val w = run.substring(i, i + len)
                if (w in filler) continue
                counts[w] = (counts[w] ?: 0) + 1
            }
        }
    }
    val threshold = if (text.length < 300) 2 else 3
    val candidates = counts.entries
        .filter { it.value >= threshold }
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
            .thenByDescending { it.key.length })
    val picked = mutableListOf<Pair<String, Int>>()
    for ((word, n) in candidates) {
        // 已选的长词组包含它、且次数差不多，就不重复报
        if (picked.any { (p, pn) -> word in p && pn >= n - 1 }) continue
        // 它包含已选的短词组且次数一样，用长的换掉短的
        picked.removeAll { (p, pn) -> p in word && pn <= n }
        picked.add(word to n)
        if (picked.size >= 8) break
    }
    return picked.sortedByDescending { it.second }
}

/** 把「我填的词」在稿子里标红 */
private class WordHighlight(private val mines: MineStore) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val words = mines.all().map { it.word }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val spans = buildList {
            val raw = text.text
            words.forEach { w ->
                var i = 0
                while (true) {
                    val at = raw.indexOf(w, i)
                    if (at < 0) break
                    add(at to (at + w.length))
                    i = at + 1
                }
            }
        }
        val styled = buildAnnotatedString {
            append(text)
            spans.forEach { (a, b) ->
                addStyle(
                    SpanStyle(
                        color = Color(0xFFB3342B),
                        background = Color(0x1FB3342B),
                        fontWeight = FontWeight.Bold
                    ),
                    a, b
                )
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}
