package com.ren.yantai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 引文页（v11.27 第 09 屏）
 *
 * 写下来的句子，得说得清是从哪儿来的。
 * 一条引文 = 句子 + 出处 + 核对状态。墨卡放正在引用的那条，带一方朱印。
 */
@Composable
fun CiteScreen(
    cites: CiteStore,
    lines: LineStore,
    version: Int,
    onChanged: () -> Unit,
    onDeleted: (UndoOffer) -> Unit
) {
    var idx by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    var draftSource by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var editSource by remember { mutableStateOf("") }
    var copying by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var showAllPending by remember { mutableStateOf(false) }
    var showAllSourced by remember { mutableStateOf(false) }
    var pendingId by remember { mutableStateOf<String?>(null) }
    var pendingSource by remember { mutableStateOf("") }

    val clip = LocalClipboardManager.current
    val all = remember(version) { cites.all() }
    val sourced = remember(version) { cites.sourced() }
    val pending = remember(version) { cites.pending() }
    val cur = sourced.getOrNull(idx % (sourced.size.coerceAtLeast(1)))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        PageTitle("引文", "写下来的句子，得说得清是从哪儿来的。", Modifier.fallingIn(0))

        Spacer(Modifier.height(14.dp))

        // ── 墨卡：正在引用的那条
        InkCard(Modifier.fallingIn(1)) {
            if (cur != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Tag("正在引用 · 第 ${(idx % sourced.size) + 1} 张", ink = true)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "「${cur.text}」",
                            fontSize = 18.sp, fontFamily = T.serif, color = T.inkBig, lineHeight = 34.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${cur.source} · ${shortDate(cur.capturedAt)} 录入",
                            fontSize = Ty.bodyS, color = T.inkMute
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Seal("引文", 56.dp)
                }
                Spacer(Modifier.height(14.dp))
                if (editing) {
                    PaperField(editSource, { editSource = it }, "出处：书名 · 作者 · 第几页")
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Box(Modifier.weight(1f)) { InkGhostButton("收起") { editing = false } }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            InkButton("存下出处") {
                                cites.setSource(cur.id, editSource)
                                editSource = ""
                                editing = false
                                onChanged()
                            }
                        }
                    }
                } else {
                    InkButton(if (copying) "已复制" else "插入到稿子") {
                        clip.setText(AnnotatedString(cites.formatted(cur)))
                        copying = true
                    }
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Box(Modifier.weight(1f)) {
                            InkGhostButton("改出处") {
                                editSource = cur.source
                                editing = true
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            InkGhostButton("换一条") { idx++; copying = false }
                        }
                    }
                }
            } else {
                Text("还没有带出处的引文。", fontSize = Ty.body, color = T.inkSub)
                Spacer(Modifier.height(12.dp))
                InkButton("记一条") { adding = true }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 待归位
        PaperCard(Modifier.fallingIn(2)) {
            BlockTitle("待归位", "${pending.size} 条没写出处", hot = true)
            Spacer(Modifier.height(16.dp))
            if (pending.isEmpty()) {
                Text("每条都有出处了，答辩前不用再翻书。", fontSize = Ty.body, color = T.mut)
            } else {
                val degs = listOf(-1.4f, 1.2f, -0.8f)
                val pendingShown = if (showAllPending) pending else pending.take(3)
                pendingShown.forEachIndexed { i, c ->
                    SwipeToDelete(
                        key = c.id,
                        modifier = Modifier.padding(bottom = 18.dp),
                        onClick = {
                            pendingId = if (pendingId == c.id) null else c.id
                            pendingSource = ""
                        },
                        onDelete = {
                            cites.trash(c.id)
                            if (pendingId == c.id) pendingId = null
                            onDeleted(UndoOffer("删了一条引文") { cites.restore(c.id) })
                            onChanged()
                        }
                    ) {
                        Cite(
                            text = c.text,
                            from = "来源未填 · ${shortDate(c.capturedAt)} 记下 · 点纸条补出处",
                            deg = degs[i % degs.size]
                        )
                    }
                    if (pendingId == c.id) {
                        PaperField(pendingSource, { pendingSource = it }, "出处：书名 · 作者 · 第几页")
                        Spacer(Modifier.height(10.dp))
                        GhostButton("补上出处", enabled = pendingSource.isNotBlank()) {
                            cites.setSource(c.id, pendingSource)
                            pendingId = null
                            pendingSource = ""
                            onChanged()
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
                if (pending.size > 3) {
                    LinkButton(if (showAllPending) "收起" else "展开全部 ${pending.size} 条") {
                        showAllPending = !showAllPending
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 出处考据
        PaperCard(Modifier.fallingIn(3)) {
            BlockTitle("出处考据", "共 ${sourced.size} 条")
            Spacer(Modifier.height(2.dp))
            if (sourced.isEmpty()) {
                Text("还没有带出处的引文。", fontSize = Ty.body, color = T.mut)
            } else {
                val sourcedShown = if (showAllSourced) sourced else sourced.take(5)
                sourcedShown.forEachIndexed { i, c ->
                    SwipeToDelete(
                        key = c.id,
                        onClick = { cites.toggleVerified(c.id); onChanged() },
                        onDelete = {
                            cites.trash(c.id)
                            onDeleted(UndoOffer("删了一条引文") { cites.restore(c.id) })
                            onChanged()
                        }
                    ) {
                        RowLine(
                            left = c.source,
                            right = if (c.verified) "已核" else "待核",
                            rightColor = if (c.verified) T.ink2 else T.faint,
                            last = i == sourcedShown.lastIndex,
                            sub = "点一行切换核对状态"
                        )
                    }
                }
                if (sourced.size > 5) {
                    Spacer(Modifier.height(8.dp))
                    LinkButton(if (showAllSourced) "收起" else "展开全部 ${sourced.size} 条") {
                        showAllSourced = !showAllSourced
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "引文进正文时自动带出处，答辩前不用再翻书。长按一条或向左划一下能删掉。",
                fontSize = 12.sp, color = T.mut, lineHeight = 20.sp
            )
        }

        Spacer(Modifier.height(14.dp))

        // ── 加一条
        if (adding) {
            PaperCard(Modifier.fallingIn(0)) {
                BlockTitle("记一条引文")
                Spacer(Modifier.height(10.dp))
                PaperField(
                    draftText, { draftText = it },
                    "引文原句", minHeight = 60.dp, singleLine = false
                )
                Spacer(Modifier.height(8.dp))
                PaperField(draftSource, { draftSource = it }, "出处（可以先空着）")
                Spacer(Modifier.height(12.dp))
                Row {
                    Box(Modifier.weight(1f)) { LinkButton("收起") { adding = false } }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        GhostButton("存下", enabled = draftText.isNotBlank()) {
                            cites.add(draftText, draftSource)
                            draftText = ""
                            draftSource = ""
                            adding = false
                            onChanged()
                        }
                    }
                }
            }
        } else if (picking) {
            PaperCard(Modifier.fallingIn(0)) {
                BlockTitle("从素材里挑一句", "点一句带过来")
                Spacer(Modifier.height(4.dp))
                val pool = remember(version) { lines.all().take(8) }
                if (pool.isEmpty()) {
                    Text("素材句库还是空的，先去素材页收一句。", fontSize = Ty.body, color = T.mut)
                } else {
                    pool.forEachIndexed { i, line ->
                        Box(Modifier.pressClickable {
                            draftText = line.text
                            draftSource = ""
                            picking = false
                            adding = true
                        }) {
                            RowLine(left = line.text, last = i == pool.lastIndex)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinkButton("收起") { picking = false }
            }
        } else {
            // 次：手写一条；文字链：从素材挑、微信读书导入
            GhostButton("手写一条", modifier = Modifier.fallingIn(4)) { adding = true }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fallingIn(4)) {
                Box(Modifier.weight(1f)) { LinkButton("从素材里挑一句") { picking = true } }
                Box(Modifier.weight(1f)) { LinkButton("微信读书导入") { importing = true } }
            }
        }

        PageBottomSpace()
    }
    if (importing) {
        WeReadImportSheet(
            onClose = { importing = false },
            onPick = { text, source ->
                cites.add(text, source)
                importing = false
                onChanged()
            }
        )
    }
}
