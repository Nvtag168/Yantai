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
 * 素材页：只做一件事——把收进来的句子递回去。
 * 句子库拼句子，拼好的能存回速记；随机翻一条把没怎么用的翻出来。
 */
@Composable
fun MaterialScreen(
    lines: LineStore,
    keeps: KeepStore,
    store: Store,
    version: Int,
    onChanged: () -> Unit,
    onDeleted: (UndoOffer) -> Unit
) {
    var rolled by remember { mutableIntStateOf(0) }
    var collage by remember { mutableStateOf<List<Line>>(emptyList()) }
    var addingLine by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var lineDraft by remember { mutableStateOf("") }
    var showAllLines by remember { mutableStateOf(false) }
    var showAllKeeps by remember { mutableStateOf(false) }

    var collageSaved by remember { mutableStateOf(false) }

    var drawn by remember { mutableStateOf<Keep?>(null) }
    var addingKeep by remember { mutableStateOf(false) }
    var keepTitle by remember { mutableStateOf("") }
    var keepFrom by remember { mutableStateOf("") }

    LaunchedEffect(rolled) { collage = lines.collage(); collageSaved = false }

    val lineCount = remember(version) { lines.count() }
    val allLines = remember(version) { lines.all() }
    val allKeeps = remember(version) { keeps.all() }
    val unread = remember(version) { keeps.unread().size }
    val totalKeep = allKeeps.size
    val readKeep = totalKeep - unread
    val keepsShown = if (showAllKeeps) allKeeps else allKeeps.take(2)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        PageTitle("素材", "收进来的句子，拼一拼，翻一翻。", Modifier.fallingIn(0))

        Spacer(Modifier.height(14.dp))
        InkCard(Modifier.fallingIn(1)) {
            HNum("$lineCount", "条")
            Spacer(Modifier.height(4.dp))
            // 这一页唯一的一处主色小字，放在墨卡里
            Row {
                Text("句子库 · 已选中 ", fontSize = Ty.body, color = T.inkSub)
                Text(
                    "${collage.size} 句拼句子", fontSize = Ty.body,
                    fontWeight = FontWeight.SemiBold, color = T.acc
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 拼句子
        PaperCard(Modifier.fallingIn(2)) {
            BlockTitle("拼句子", "选中 ${collage.size} 句")
            Spacer(Modifier.height(16.dp))
            if (collage.isEmpty()) {
                Text("句库还是空的，先在下面加一句。", fontSize = Ty.body, color = T.mut)
            } else {
                val degs = listOf(-2.2f, 1.6f, -1f, 1.2f, -1.6f)
                key(rolled) {
                    collage.forEachIndexed { i, line ->
                        SwipeToDelete(
                            key = line.id,
                            modifier = Modifier.padding(bottom = 18.dp),
                            onDelete = {
                                lines.trash(line.id)
                                collage = collage.filter { it.id != line.id }
                                onDeleted(UndoOffer("删了一句") { lines.restore(line.id) })
                                onChanged()
                            }
                        ) {
                            Strip(
                                text = line.text,
                                from = "",
                                deg = degs[i % degs.size],
                                modifier = Modifier.fallingIn(i)
                            )
                        }
                    }
                }
                Text(
                    "纸条都是你收进来的句子。缺的那一句，留给你自己补。",
                    fontSize = Ty.bodyS, color = T.mut, lineHeight = 21.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            // 主：整页唯一一颗实心蓝
            PButton("再拼一组") { rolled++ }
            Spacer(Modifier.height(10.dp))
            // 次：浅底两枚，等宽
            Row {
                Box(Modifier.weight(1f)) {
                    GhostButton(if (addingLine) "收起" else "加一句") { addingLine = !addingLine }
                }
                if (collage.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        GhostButton(if (collageSaved) "已存进速记" else "把这一组存进速记") {
                            if (!collageSaved) {
                                if (!store.add(collage.joinToString("\n") { it.text }, "句子")) return@GhostButton
                                collageSaved = true
                                onChanged()
                            }
                        }
                    }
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
                GhostButton("收进句库", enabled = lineDraft.isNotBlank()) {
                    lines.add(lineDraft)
                    lineDraft = ""
                    addingLine = false
                    onChanged()
                }
            }
            Spacer(Modifier.height(4.dp))
            // 文字链：无底蓝字，最后一级
            LinkButton("从微信读书导入划线和笔记") { importing = true }
            LinkButton(if (showAllLines) "收起句子库" else "句子库 · 全部 $lineCount 句") { showAllLines = !showAllLines }
            if (showAllLines) {
                Spacer(Modifier.height(4.dp))
                if (allLines.isEmpty()) {
                    Text("句子库是空的。", fontSize = Ty.body, color = T.mut)
                } else {
                    allLines.forEachIndexed { i, line ->
                        SwipeToDelete(
                            key = line.id,
                            onDelete = {
                                lines.trash(line.id)
                                collage = collage.filter { it.id != line.id }
                                onDeleted(UndoOffer("删了一句") { lines.restore(line.id) })
                                onChanged()
                            }
                        ) {
                            RowLine(left = line.text, last = i == allLines.lastIndex)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "长按一句，或者向左划一下，就删掉；删错的几秒内在底下点「撤销」还能捡回来。",
                    fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 随机翻一条：把存了没怎么用的翻出来
        PaperCard(Modifier.fallingIn(3)) {
            BlockTitle("随机翻一条", "待读 $totalKeep 篇 · 读完 $readKeep 篇")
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
                GhostButton(if (k.read) "读完了" else "继续读这一篇") {
                    keeps.markRead(k.id)
                    drawn = keeps.all().firstOrNull { it.id == k.id }
                    onChanged()
                }
                Spacer(Modifier.height(8.dp))
                LinkButton("换一条") { drawn = keeps.draw() }
            } else {
                Text(
                    when {
                        totalKeep == 0 -> "待读还是空的，先存一篇进来。"
                        unread > 0 -> "还有 $unread 篇没读，翻一条逼自己读掉。"
                        else -> "都读完了，可以再翻一条重读。"
                    },
                    fontSize = Ty.body, color = T.ink2, lineHeight = 21.sp
                )
                Spacer(Modifier.height(12.dp))
                GhostButton("翻一条", enabled = totalKeep > 0) { drawn = keeps.draw() }
            }
            Spacer(Modifier.height(10.dp))
            keepsShown.forEachIndexed { i, item ->
                SwipeToDelete(
                    key = item.id,
                    onDelete = {
                        keeps.trash(item.id)
                        if (drawn?.id == item.id) drawn = null
                        onDeleted(UndoOffer("删了一篇待读") { keeps.restore(item.id) })
                        onChanged()
                    }
                ) {
                    RowLine(
                        left = item.title,
                        right = "${shortDate(item.time)} 收藏",
                        last = i == keepsShown.lastIndex
                    )
                }
            }
            if (allKeeps.size > 2) {
                Spacer(Modifier.height(6.dp))
                LinkButton(
                    if (showAllKeeps) "收起，只看最近 2 篇" else "展开全部 ${allKeeps.size} 篇"
                ) { showAllKeeps = !showAllKeeps }
            }
            Spacer(Modifier.height(10.dp))
            if (addingKeep) {
                PaperField(keepTitle, { keepTitle = it }, "标题")
                Spacer(Modifier.height(8.dp))
                PaperField(keepFrom, { keepFrom = it }, "从哪来的，比如公众号")
                Spacer(Modifier.height(10.dp))
                Row {
                    Box(Modifier.weight(1f)) { LinkButton("收起") { addingKeep = false } }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        GhostButton("存进待读", enabled = keepTitle.isNotBlank()) {
                            keeps.add(keepTitle, keepFrom)
                            keepTitle = ""
                            keepFrom = ""
                            addingKeep = false
                            onChanged()
                        }
                    }
                }
            } else {
                LinkButton("存一篇待读") { addingKeep = true }
            }
        }

        PageBottomSpace()
    }
    if (importing) {
        WeReadImportSheet(
            onClose = { importing = false },
            onPick = { text, _ ->
                lines.add(text)
                importing = false
                onChanged()
            }
        )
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
