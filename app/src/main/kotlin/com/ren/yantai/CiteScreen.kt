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
    onChanged: () -> Unit
) {
    var idx by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    var draftSource by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var editSource by remember { mutableStateOf("") }
    var copying by remember { mutableStateOf(false) }

    val clip = LocalClipboardManager.current
    val all = remember(version) { cites.all() }
    val sourced = remember(version) { cites.sourced() }
    val pending = remember(version) { cites.pending() }
    val cur = sourced.getOrNull(idx % (sourced.size.coerceAtLeast(1)))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(12.dp))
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
            BlockTitle("待归位", "${pending.size} 条没写出处")
            Spacer(Modifier.height(16.dp))
            if (pending.isEmpty()) {
                Text("每条都有出处了，答辩前不用再翻书。", fontSize = Ty.body, color = T.mut)
            } else {
                val degs = listOf(-1.4f, 1.2f, -0.8f)
                pending.take(3).forEachIndexed { i, c ->
                    Cite(
                        text = c.text,
                        from = if (c.source.isBlank()) "来源未填 · ${shortDate(c.capturedAt)} 记下" else c.source,
                        deg = degs[i % degs.size],
                        modifier = Modifier.padding(bottom = 18.dp)
                    )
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
                sourced.take(5).forEachIndexed { i, c ->
                    RowLine(
                        left = c.source,
                        right = if (c.verified) "已核" else "待核",
                        rightColor = if (c.verified) T.ac else T.mut,
                        last = i == sourced.take(5).lastIndex
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "引文进正文时自动带出处，答辩前不用再翻书。",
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
                    Box(Modifier.weight(1f)) { GhostButton("收起") { adding = false } }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        PButton("存下", enabled = draftText.isNotBlank()) {
                            cites.add(draftText, draftSource)
                            draftText = ""
                            draftSource = ""
                            adding = false
                            onChanged()
                        }
                    }
                }
            }
        } else {
            GhostButton("从素材里挑一句", modifier = Modifier.fallingIn(4)) { adding = true }
        }

        Spacer(Modifier.height(110.dp))
    }
}
