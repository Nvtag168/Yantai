package com.ren.yantai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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

/**
 * 打磨页（v11.27 第 08 屏）
 *
 * 是提醒，不是禁令。墨卡放今日反直觉的一句结论；
 * 雷区词用朱红小方印；反直觉能往回翻、能存进素材。
 */
@Composable
fun PolishScreen(
    mines: MineStore,
    keeps: KeepStore,
    favs: FactFavStore,
    lines: LineStore,
    version: Int,
    onChanged: () -> Unit
) {
    var dayOffset by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var fact = remember(dayOffset) { Facts.ofDay(dayOffset) }
    var favOn by remember(dayOffset, version) { mutableStateOf(fact.id in favs.ids()) }

    var text by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var pickedMine by remember { mutableStateOf<String?>(null) }
    var confirmRemoveMine by remember { mutableStateOf(false) }

    val hits = remember(text, version) { mines.scan(text) }
    val hitWords = hits.filter { it.value > 0 }.keys
    val allMines = remember(version) { mines.all() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        PageTitle("打磨", "是提醒，不是禁令。", Modifier.fallingIn(0))

        Spacer(Modifier.height(14.dp))

        // ── 墨卡：今日反直觉的一句
        InkCard(Modifier.fallingIn(1)) {
            Tag("今日反直觉 · No.${fact.id.removePrefix("f")}", accent = true, ink = true)
            Spacer(Modifier.height(12.dp))
            Text(
                fact.assumed,
                fontSize = 30.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold,
                fontFamily = T.serif, color = T.inkBig
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (revealed) fact.truth else "先别急着点头。想一想，再去下面揭晓。",
                fontSize = Ty.body, color = T.inkSub, lineHeight = 22.sp
            )
        }

        Spacer(Modifier.height(14.dp))

        // ── 关键词雷区
        PaperCard(Modifier.fallingIn(2)) {
            BlockTitle("关键词雷区", "${allMines.size} 个雷")
            Spacer(Modifier.height(10.dp))
            FlowRowSimple {
                allMines.forEach { m ->
                    Box(
                        Modifier.padding(end = 6.dp, bottom = 6.dp)
                            .pressClickable {
                                pickedMine = if (pickedMine == m.word) null else m.word
                                confirmRemoveMine = false
                            }
                    ) {
                        Tag("不许出现 · ${m.word}", accent = pickedMine == m.word, square = true)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("点一个雷，只看它本月踩了几次，不会直接删掉。", fontSize = Ty.note, color = T.faint)
            val picked = allMines.firstOrNull { it.word == pickedMine }
            if (picked != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "「${picked.word}」本月已计 ${picked.count} 次",
                        fontSize = Ty.body, color = T.ink2, modifier = Modifier.weight(1f)
                    )
                    Box(Modifier.width(118.dp)) {
                        GhostButton(if (confirmRemoveMine) "再点确认删除" else "删掉这个雷") {
                            if (confirmRemoveMine) {
                                mines.remove(picked.word)
                                pickedMine = null
                                confirmRemoveMine = false
                                onChanged()
                            } else confirmRemoveMine = true
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            if (hitWords.isNotEmpty()) {
                Text(
                    "这篇踩到雷区 ——「${hitWords.first()}」在本月用过 ${allMines.firstOrNull { it.word == hitWords.first() }?.count ?: 0} 次。",
                    fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "「${hitWords.first()}」是你自己的词，是提醒，不是禁令。",
                    fontSize = 15.sp, fontFamily = T.serif, color = T.ink, lineHeight = 28.sp
                )
            } else if (text.isNotBlank()) {
                Text("这篇干净，一个雷都没踩。", fontSize = Ty.body, color = T.ink2)
            } else {
                Text("在下面写一段，命中的词会当场标红。", fontSize = Ty.body, color = T.mut)
            }

            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().heightIn(min = 120.dp)) {
                if (text.isEmpty()) {
                    Text("在这儿写一段试试", fontSize = 15.sp, color = T.faint, fontFamily = T.serif)
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it; saved = false },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    textStyle = TextStyle(fontSize = 15.sp, color = T.ink, fontFamily = T.serif, lineHeight = 27.sp),
                    cursorBrush = SolidColor(T.ac),
                    visualTransformation = remember(version) { MineHighlight(mines) }
                )
            }
            Spacer(Modifier.height(12.dp))
            PButton(if (saved) "计进总数了" else "存并计数", enabled = text.isNotBlank()) {
                mines.charge(text)
                saved = true
                text = ""
                onChanged()
            }

            Spacer(Modifier.height(10.dp))
            if (adding) {
                PaperField(draft, { draft = it }, "一个词，比如「反正」")
                Spacer(Modifier.height(10.dp))
                Row {
                    Box(Modifier.weight(1f)) { GhostButton("收起") { adding = false } }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        PButton("加进雷区", enabled = draft.isNotBlank()) {
                            mines.add(draft)
                            draft = ""
                            adding = false
                            onChanged()
                        }
                    }
                }
            } else {
                GhostButton("加一个雷") { adding = true }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── 今日反直觉
        PaperCard(Modifier.fallingIn(3)) {
            BlockTitle("今日反直觉", "No.${fact.id.removePrefix("f")}")
            Spacer(Modifier.height(10.dp))
            Row {
                Text("你以为：", fontSize = Ty.body, color = T.mut)
                Spacer(Modifier.width(6.dp))
                Text(fact.assumed, fontSize = 15.sp, fontFamily = T.serif, color = T.ink, lineHeight = 28.sp)
            }
            AnimatedVisibility(
                visible = revealed,
                enter = fadeIn(tween(300)) + slideInVertically(tween(400, easing = CubicBezierEasing(0.22f, 0.9f, 0.28f, 1f))) { it / 4 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 6 }
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Text("其实：", fontSize = Ty.body, color = T.mut)
                        Spacer(Modifier.width(6.dp))
                        Text(fact.truth, fontSize = 15.sp, fontFamily = T.serif, color = T.ink, lineHeight = 28.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row {
                Box(Modifier.weight(1f)) {
                    GhostButton(if (revealed) "收回去" else "其实呢") { revealed = !revealed }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    GhostButton(dayOffsetLabel(dayOffset - 1)) {
                        dayOffset -= 1
                        revealed = false
                        fact = Facts.ofDay(dayOffset)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Box(Modifier.weight(1f)) {
                    GhostButton(if (favOn) "收着了" else "收一下") {
                        favOn = favs.toggle(fact.id)
                        onChanged()
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    PButton("存进素材") {
                        lines.add("反直觉：${fact.assumed} → ${fact.truth}")
                        onChanged()
                    }
                }
            }
        }

        Spacer(Modifier.height(110.dp))
    }
}

/** 反直觉往回翻的按钮文字 */
private fun dayOffsetLabel(next: Int): String = when {
    next >= 0 -> "回到今天"
    next == -1 -> "昨天"
    next == -2 -> "前天"
    else -> "${-next} 天前"
}

/** 把命中的词就地换成朱红加淡底 */
private class MineHighlight(private val mines: MineStore) : VisualTransformation {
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
