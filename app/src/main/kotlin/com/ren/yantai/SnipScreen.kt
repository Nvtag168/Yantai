package com.ren.yantai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * 速记页（v11.27 第 06 屏）
 *
 * 一屏三块：墨卡里竖排两个词 + 朱印「抽」；速记的碎片；
 * 抽签记录。整页只有一个朱红，就是那枚印。
 */
@Composable
fun SnipScreen(
    store: Store,
    lines: LineStore,
    draws: DrawStore,
    version: Int,
    shakeSignal: Int,
    onChanged: () -> Unit,
    onDeleted: (UndoOffer) -> Unit,
    onSavePoem: (String, String, String) -> Boolean
) {
    val ctx = LocalContext.current
    var source by remember { mutableStateOf(WordPool.source(ctx)) }
    fun sentenceTexts() = store.all().map { it.text } + lines.all().map { it.text }
    var pair by remember { mutableStateOf(WordPool.draw(ctx, sentenceTexts())) }
    var poem by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf(Tags.all.first()) }
    var round by remember { mutableIntStateOf(0) }
    var showAll by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    // 速记列表先摆几条，齿轮里能改；默认还是 4
    val listN = remember { Prefs.listCount(ctx) }
    // 摇一摇：打开记一条，并滚到输入框那儿，不然开了也看不见
    LaunchedEffect(shakeSignal) {
        if (shakeSignal > 0) {
            adding = true
            kotlinx.coroutines.delay(120)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    val snips = remember(version) { store.all() }
    val todayN = remember(version) { snips.count { isToday(it.time) } }
    val total = remember(version) { store.count() }
    val records = remember(version) { draws.all().take(4) }
    val drawN = remember(version) { draws.todayCount() }

    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))

        // ── 墨卡：竖排双词 + 朱印
        InkCard(Modifier.fallingIn(0)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(chineseDate(), fontSize = 14.5.sp, fontFamily = T.serif, color = T.inkBig)
                // 这一页唯一的一处主色小字，就留在墨卡这一行
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "今天 $todayN 条", fontSize = Ty.bodyS,
                        fontWeight = FontWeight.SemiBold, color = T.acc
                    )
                    Text(" · 共 $total 条", fontSize = Ty.bodyS, color = T.inkMute)
                }
            }
            Spacer(Modifier.height(10.dp))

            // 竖排双词：字从右往左立起来
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.Top
            ) {
                // 右边的词先出现，所以从右往左排
                WordFlip(pair.first, round, 0)
                Spacer(Modifier.width(22.dp))
                WordFlip(pair.second, round, 1)
            }

            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DrawSeal("抽", 56.dp) {
                    pair = WordPool.draw(ctx, sentenceTexts())
                    poem = ""
                    round++
                    draws.add(pair.first, pair.second)
                    onChanged()
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    "抽灵感 · 今天已抽 $drawN 次\n点印再抽，只负责把两个词放一起",
                    fontSize = 12.sp, color = T.inkMute, lineHeight = 20.sp
                )
            }
            Spacer(Modifier.height(12.dp))
            Row {
                listOf(
                    WordPool.BUILTIN to "内置词", WordPool.MINE to "我的词",
                    WordPool.SENTENCES to "我的句子"
                ).forEach { (key, label) ->
                    Box(Modifier.pressClickable {
                        source = key
                        WordPool.setSource(ctx, key)
                        pair = WordPool.draw(ctx, sentenceTexts())
                        round++
                    }) {
                        Tag(label, accent = source == key, ink = true)
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
            if (source == WordPool.MINE && WordPool.customWords(ctx).isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("我的词还是空的，先抽内置的。去「我的」齿轮里加词。", fontSize = 12.sp, color = T.inkMute)
            }
            if (source == WordPool.SENTENCES && WordPool.wordsFromSentences(sentenceTexts()).isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("你的句子还太少，挑不出词，先抽内置的。多写几条再来。", fontSize = 12.sp, color = T.inkMute)
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 速记
        PaperCard(Modifier.fallingIn(1)) {
            BlockTitle("速记")
            Spacer(Modifier.height(4.dp))
            if (snips.isEmpty()) {
                Text("还没有碎片。点下面「记一条」写第一句。", fontSize = Ty.body, color = T.mut)
            } else {
                val shownSnips = if (showAll) snips else snips.take(listN)
                shownSnips.forEachIndexed { i, s ->
                    SwipeToDelete(
                        key = s.id,
                        onDelete = {
                            store.trash(s.id)
                            onDeleted(UndoOffer("删了一条速记") { store.restore(s.id) })
                            onChanged()
                        }
                    ) {
                        NoteLine(s.text, "${timeLabel(s.time)} · ${s.tag}", last = i == shownSnips.lastIndex)
                    }
                }
                if (snips.size > listN) {
                    Spacer(Modifier.height(8.dp))
                    LinkButton(if (showAll) "收起，只看最近 $listN 条" else "展开全部 ${snips.size} 条") { showAll = !showAll }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "长按一条，或者向左划一下，就删掉；删错的几秒内在底下点「撤销」还能捡回来。",
                    fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 抽签记录
        PaperCard(Modifier.fallingIn(2)) {
            BlockTitle("抽签记录", "${records.size} 组词")
            Spacer(Modifier.height(2.dp))
            if (records.isEmpty()) {
                Text("还没抽过签，点上面的朱印抽一组。", fontSize = Ty.body, color = T.mut)
            } else {
                records.forEachIndexed { i, r ->
                    RowLine(
                        left = "${r.a} × ${r.b} · " + if (r.written) "写成了 ${r.lines} 行" else "还没动",
                        right = if (r.written) "${shortDate(r.time)} 已写" else "${shortDate(r.time)} 搁着",
                        last = i == records.lastIndex
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 写诗的地方（抽到词之后）
        if (poem.isNotEmpty() || round > 0) {
            PaperCard(Modifier.fallingIn(3)) {
                BlockTitle("写几句", "${pair.first} × ${pair.second}")
                Spacer(Modifier.height(10.dp))
                PaperField(
                    value = poem,
                    onChange = { poem = it },
                    placeholder = "把这两个词放进去，随便写",
                    minHeight = 96.dp,
                    singleLine = false
                )
                Spacer(Modifier.height(12.dp))
                GhostButton("存进停车场", enabled = poem.isNotBlank()) {
                    val lines = poem.trim().lines().size
                    if (!onSavePoem(pair.first, pair.second, poem.trim())) return@GhostButton
                    draws.markWritten(pair.first, pair.second, lines)
                    poem = ""
                    onChanged()
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // ── 记一条
        if (adding) {
            PaperCard(Modifier.fallingIn(0)) {
                BlockTitle("记一条")
                Spacer(Modifier.height(10.dp))
                PaperField(
                    value = draft,
                    onChange = { draft = it },
                    placeholder = "想到什么就写下来",
                    minHeight = 60.dp,
                    singleLine = false
                )
                Spacer(Modifier.height(10.dp))
                Row {
                    Tags.all.forEach { t ->
                        Box(Modifier.padding(end = 6.dp).pressClickable { tag = t }) {
                            Tag(t, accent = t == tag, square = true)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    Box(Modifier.weight(1f)) {
                        LinkButton("收起") { adding = false }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        GhostButton("存下", enabled = draft.isNotBlank()) {
                            if (!store.add(draft, tag)) return@GhostButton
                            draft = ""
                            adding = false
                            onChanged()
                        }
                    }
                }
            }
        } else {
            PButton("＋ 记一条", modifier = Modifier.fallingIn(4)) { adding = true }
        }

        PageBottomSpace()
    }
}

/** 朱印按钮：按一下抽一组 */
@Composable
private fun DrawSeal(text: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).graphicsLayer { rotationZ = -3f }
            .clip(RoundedCornerShape(3.dp))
            .background(T.seal)
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = 24.sp, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = T.sealText
        )
    }
}

/** 竖排的一个词：翻面开出来 */
@Composable
private fun WordFlip(word: String, round: Int, index: Int) {
    val flip = remember { Animatable(90f) }
    LaunchedEffect(round, index, word) {
        flip.snapTo(90f)
        kotlinx.coroutines.delay(index * 130L)
        flip.animateTo(0f, tween(420, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
    }
    Box(
        Modifier.graphicsLayer {
            rotationY = flip.value
            cameraDistance = 12f * density
        }
    ) {
        VerticalText(word, 54.sp, T.inkBig, FontWeight.SemiBold, gap = 0.dp)
    }
}

fun isToday(ms: Long): Boolean {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val now = java.util.Calendar.getInstance()
    return c.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
        c.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
}

fun shortDate(ms: Long): String =
    java.text.SimpleDateFormat("MM.dd", java.util.Locale.CHINA).format(java.util.Date(ms))

fun chineseDate(): String =
    java.text.SimpleDateFormat("M月d日", java.util.Locale.CHINA).format(java.util.Date())
