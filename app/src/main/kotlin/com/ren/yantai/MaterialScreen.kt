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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * 素材页（v11.27 第 07 屏）
 *
 * 别人的句子、自己的梦、旧收藏，轮流回来。
 * 墨卡放句子库的总数；截句拼贴用纸条；梦按意象统计；返场抽一篇。
 */
@Composable
fun MaterialScreen(
    lines: LineStore,
    dreams: DreamStore,
    keeps: KeepStore,
    version: Int,
    onChanged: () -> Unit
) {
    var rolled by remember { mutableIntStateOf(0) }
    var collage by remember { mutableStateOf<List<Line>>(emptyList()) }
    var addingLine by remember { mutableStateOf(false) }
    var lineDraft by remember { mutableStateOf("") }

    var dreamText by remember { mutableStateOf("") }
    var dreamPicked by remember { mutableStateOf(setOf<String>()) }
    var writingDream by remember { mutableStateOf(false) }

    var drawn by remember { mutableStateOf<Keep?>(null) }
    var addingKeep by remember { mutableStateOf(false) }
    var keepTitle by remember { mutableStateOf("") }
    var keepFrom by remember { mutableStateOf("") }

    LaunchedEffect(rolled) { collage = lines.collage() }

    val lineCount = remember(version) { lines.count() }
    val dreamStats = remember(version) { dreams.stats() }
    val dreamMax = dreamStats.maxOfOrNull { it.second } ?: 1
    val unread = remember(version) { keeps.unread().size }
    val totalKeep = remember(version) { keeps.all().size }
    val readKeep = totalKeep - unread

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        PageTitle("素材", "别人的句子、自己的梦、旧收藏，轮流回来。", Modifier.fallingIn(0))

        Spacer(Modifier.height(14.dp))
        InkCard(Modifier.fallingIn(1)) {
            HNum("$lineCount", "条")
            Spacer(Modifier.height(4.dp))
            Text("句子库 · 已选中 ${collage.size} 句拼贴", fontSize = Ty.body, color = T.inkSub)
        }

        Spacer(Modifier.height(14.dp))

        // ── 截句拼贴
        PaperCard(Modifier.fallingIn(2)) {
            BlockTitle("截句拼贴", "选中 ${collage.size} · 纸条拼贴")
            Spacer(Modifier.height(16.dp))
            if (collage.isEmpty()) {
                Text("句库还是空的，先在下面加一句。", fontSize = Ty.body, color = T.mut)
            } else {
                val degs = listOf(-2.2f, 1.6f, -1f, 1.2f, -1.6f)
                key(rolled) {
                    collage.forEachIndexed { i, line ->
                        Strip(
                            text = line.text,
                            from = "",
                            deg = degs[i % degs.size],
                            modifier = Modifier.padding(bottom = 18.dp).fallingIn(i)
                        )
                    }
                }
                Text(
                    "纸条都是你收进来的句子。缺的那一句，留给你自己补。",
                    fontSize = Ty.bodyS, color = T.mut, lineHeight = 21.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Row {
                Box(Modifier.weight(1f)) {
                    PButton("拼一首") { rolled++ }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    GhostButton(if (addingLine) "收起" else "加一句") { addingLine = !addingLine }
                }
            }
            if (addingLine) {
                Spacer(Modifier.height(12.dp))
                PaperField(
                    value = lineDraft,
                    onChange = { lineDraft = it },
                    placeholder = "抄一句进来",
                    minHeight = 56.dp,
                    singleLine = false
                )
                Spacer(Modifier.height(10.dp))
                PButton("收进句库", enabled = lineDraft.isNotBlank()) {
                    lines.add(lineDraft)
                    lineDraft = ""
                    addingLine = false
                    onChanged()
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 梦境游标
        PaperCard(Modifier.fallingIn(3)) {
            BlockTitle("梦境游标", "本月 ${dreams.count()} 次")
            Spacer(Modifier.height(10.dp))
            val latest = dreams.all().firstOrNull()
            if (latest != null) {
                Text(shortDate(latest.time) + " · " + timeLabel(latest.time).substringAfter(" "),
                    fontSize = Ty.body, color = T.ink2)
                Spacer(Modifier.height(6.dp))
                Text(latest.text, fontSize = 15.sp, fontFamily = T.serif, color = T.ink, lineHeight = 29.sp)
                if (latest.images.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FlowRowSimple {
                        latest.images.forEach { im ->
                            Box(Modifier.padding(end = 6.dp, bottom = 6.dp)) { Tag(im, square = true) }
                        }
                    }
                }
            } else {
                Text("还没有记过梦。", fontSize = Ty.body, color = T.mut)
            }

            if (dreamStats.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                dreamStats.take(3).forEach { (name, n) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, fontSize = Ty.body, color = T.ink2, modifier = Modifier.width(52.dp))
                        Box(Modifier.weight(1f)) { Prog(n.toFloat() / dreamMax.toFloat()) }
                        Spacer(Modifier.width(10.dp))
                        Text("$n 次", fontSize = Ty.body, fontWeight = FontWeight.SemiBold, color = T.ink)
                    }
                    Spacer(Modifier.height(9.dp))
                }
            }

            Spacer(Modifier.height(12.dp))
            if (writingDream) {
                PaperField(
                    value = dreamText,
                    onChange = { dreamText = it },
                    placeholder = "梦里发生了什么",
                    minHeight = 70.dp,
                    singleLine = false
                )
                Spacer(Modifier.height(10.dp))
                FlowRowSimple {
                    DreamImages.all.forEach { name ->
                        Box(
                            Modifier.padding(end = 6.dp, bottom = 6.dp)
                                .pressClickable {
                                    dreamPicked = if (name in dreamPicked) dreamPicked - name else dreamPicked + name
                                }
                        ) {
                            Tag(name, accent = name in dreamPicked, square = true)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    Box(Modifier.weight(1f)) {
                        GhostButton("收起") { writingDream = false }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        PButton("记下", enabled = dreamText.isNotBlank()) {
                            dreams.add(dreamText, dreamPicked.toList())
                            dreamText = ""
                            dreamPicked = emptySet()
                            writingDream = false
                            onChanged()
                        }
                    }
                }
            } else {
                GhostButton("记一个梦") { writingDream = true }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 随机返场
        PaperCard(Modifier.fallingIn(4)) {
            BlockTitle("随机返场", "收藏 $totalKeep 篇 · 读完 $readKeep 篇")
            Spacer(Modifier.height(10.dp))
            val k = drawn
            if (k != null) {
                Text("《${k.title}》", fontSize = 17.sp, fontFamily = T.serif, fontWeight = FontWeight.Bold, color = T.ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${k.from} · ${shortDate(k.time)} 收藏",
                    fontSize = Ty.body, color = T.ink2, lineHeight = 21.sp
                )
                Spacer(Modifier.height(12.dp))
                PButton(if (k.read) "读完了" else "继续读这一篇") {
                    keeps.markRead(k.id)
                    drawn = keeps.all().firstOrNull { it.id == k.id }
                    onChanged()
                }
                Spacer(Modifier.height(8.dp))
                GhostButton("换一篇") { drawn = keeps.draw() }
            } else {
                Text(
                    when {
                        totalKeep == 0 -> "待读还是空的，先存一篇进来。"
                        unread > 0 -> "还有 $unread 篇没读，抽一篇逼自己读掉。"
                        else -> "都读完了，可以再抽一篇重读。"
                    },
                    fontSize = Ty.body, color = T.ink2, lineHeight = 21.sp
                )
                Spacer(Modifier.height(12.dp))
                PButton("抽一篇", enabled = totalKeep > 0) { drawn = keeps.draw() }
            }
            Spacer(Modifier.height(10.dp))
            keeps.all().take(2).forEachIndexed { i, item ->
                RowLine(
                    left = item.title,
                    right = "${shortDate(item.time)} 收藏",
                    last = i == keeps.all().take(2).lastIndex
                )
            }
            Spacer(Modifier.height(10.dp))
            if (addingKeep) {
                PaperField(keepTitle, { keepTitle = it }, "标题")
                Spacer(Modifier.height(8.dp))
                PaperField(keepFrom, { keepFrom = it }, "从哪来的，比如公众号")
                Spacer(Modifier.height(10.dp))
                Row {
                    Box(Modifier.weight(1f)) { GhostButton("收起") { addingKeep = false } }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        PButton("存进待读", enabled = keepTitle.isNotBlank()) {
                            keeps.add(keepTitle, keepFrom)
                            keepTitle = ""
                            keepFrom = ""
                            addingKeep = false
                            onChanged()
                        }
                    }
                }
            } else {
                GhostButton("存一篇待读") { addingKeep = true }
            }
        }

        Spacer(Modifier.height(110.dp))
    }
}

/** 极简的换行容器：不给 FlowRow 拉依赖，自己算摆得下几个 */
@Composable
fun FlowRowSimple(content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(
        content = content,
        modifier = Modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val maxW = constraints.maxWidth
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val rows = mutableListOf<MutableList<androidx.compose.ui.layout.Placeable>>()
        var cur = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var curW = 0
        placeables.forEach { p ->
            if (curW + p.width > maxW && cur.isNotEmpty()) {
                rows.add(cur)
                cur = mutableListOf()
                curW = 0
            }
            cur.add(p)
            curW += p.width
        }
        if (cur.isNotEmpty()) rows.add(cur)

        val h = rows.sumOf { row -> row.maxOfOrNull { it.height } ?: 0 }
        layout(maxW, h) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                row.forEach { p ->
                    p.placeRelative(x, y)
                    x += p.width
                }
                y += row.maxOfOrNull { it.height } ?: 0
            }
        }
    }
}
