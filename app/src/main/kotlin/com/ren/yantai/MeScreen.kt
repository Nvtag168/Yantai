package com.ren.yantai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 我的页（v11.27 第 10 屏）
 *
 * 页面：墨卡（一条大数 + 名字印）、六格数字、这个月的字墙、最近写的几句。
 * 设置、导出、示例数据、更新日志都收进右上角齿轮点开的底部抽屉。
 */
@Composable
fun MeScreen(
    store: Store,
    lines: LineStore,
    dreams: DreamStore,
    keeps: KeepStore,
    cites: CiteStore,
    draws: DrawStore,
    mines: MineStore,
    version: Int,
    shakeOn: Boolean,
    onShakeToggle: (Boolean) -> Unit,
    onChanged: () -> Unit
) {
    var sheet by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    val clip = LocalClipboardManager.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val monthLabel = remember {
        java.text.SimpleDateFormat("M月", java.util.Locale.CHINA).format(java.util.Date())
    }
    var confirmClear by remember { mutableStateOf(false) }

    val total = remember(version) { store.count() }
    val todayN = remember(version) { store.all().count { isToday(it.time) } }
    val drawN = remember(version) { draws.todayCount() }
    val lineN = remember(version) { lines.count() }
    val keepN = remember(version) { keeps.all().size }
    val readN = remember(version) { keeps.all().count { it.read } }
    val citeN = remember(version) { cites.count() }
    val shown = countUp(total)

    val demoN = remember(version) {
        store.demoCount() + lines.demoCount() + dreams.demoCount() +
            keeps.demoCount() + cites.demoCount() + draws.demoCount() + mines.demoCount()
    }

    // 字墙：按速记和句子里出现的次数排，写得越多的字摆得越大
    val wall = remember(version) {
        val counts = linkedMapOf<String, Int>()
        (store.all().map { it.text } + lines.all().map { it.text }).forEach { text ->
            text.filter { it.code in 0x3400..0x4DBF || it.code in 0x4E00..0x9FFF }.forEach { ch ->
                val k = ch.toString()
                counts[k] = (counts[k] ?: 0) + 1
            }
        }
        counts.entries.sortedByDescending { it.value }.take(18).map { it.key to it.value }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(26.dp))

            Row(
                Modifier.fillMaxWidth().fallingIn(0),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "砚台 · 我的", fontSize = Ty.ptitle, fontWeight = FontWeight.Bold,
                        fontFamily = T.serif, color = T.ink
                    )
                    Spacer(Modifier.height(5.dp))
                    Text("$monthLabel · 写下来的，都还算数。", fontSize = Ty.bodyS, color = T.mut)
                }
                GearButton { sheet = true }
            }

            Spacer(Modifier.height(14.dp))

            // ── 墨卡
            InkCard(Modifier.fallingIn(1)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        HNum("$shown", "条")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "条速记，是这个月回头看的路。收进来的句子，都在替你留着没说完的话。",
                            fontSize = Ty.body, color = T.inkSub, lineHeight = 22.sp
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    NameSeal("砚台", T.ac)
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag("今天 $todayN 条", accent = true, ink = true)
                    Spacer(Modifier.width(8.dp))
                    Tag("今天已抽 $drawN 次", ink = true)
                }
            }

            Spacer(Modifier.height(14.dp))

            // ── 账目：一张卡记清，不摆六个大块
            PaperCard(Modifier.fallingIn(2)) {
                val rows = listOf(
                    "速记 · 今天" to "$todayN 条", "抽签 · 今天" to "$drawN 次",
                    "句子库 · 拼句子" to "$lineN 条", "速记 · 全部" to "$total 条",
                    "待读 · 读完 $readN 篇" to "$keepN 篇", "引文 · 带出处" to "$citeN 条"
                )
                rows.chunked(2).forEachIndexed { ri, pair ->
                    if (ri > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
                        pair.forEachIndexed { ci, (label, value) ->
                            if (ci > 0) Spacer(Modifier.width(18.dp))
                            Row(
                                Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, fontSize = Ty.bodyS, color = T.mut)
                                Text(
                                    value, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                    fontFamily = T.serif, color = T.ink
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ── 字墙：写过的句子里各取一个字
            PaperCard(Modifier.fallingIn(3)) {
                BlockTitle("这一年的字", "${wall.size} 个")
                Spacer(Modifier.height(12.dp))
                if (wall.isEmpty()) {
                    Text("还没有字可摆，先去写一句。", fontSize = Ty.body, color = T.mut)
                } else {
                    FlowRowSimple {
                        val maxN = wall.maxOf { it.second }.coerceAtLeast(1)
                        wall.forEachIndexed { i, (ch, n) ->
                            if (i == 0) {
                                Box(
                                    Modifier.padding(end = 10.dp, bottom = 8.dp)
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(T.seal),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        ch, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                                        fontFamily = T.serif, color = Color.White
                                    )
                                }
                            } else {
                                val size = 17 + (n.toFloat() / maxN * 17).toInt()
                                Text(
                                    ch, fontSize = size.sp, fontWeight = FontWeight.Bold,
                                    fontFamily = T.serif,
                                    color = if (n >= 3) T.ink else T.ink2.copy(alpha = 0.72f),
                                    modifier = Modifier.padding(end = 9.dp, bottom = 8.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("写得越多的字越大，最常写的那个盖成印。标点不算。", fontSize = Ty.note, color = T.faint)
            }

            Spacer(Modifier.height(14.dp))

            // ── 最近写的
            PaperCard(Modifier.fallingIn(4)) {
                BlockTitle("最近写的", "最新 4 条")
                Spacer(Modifier.height(4.dp))
                val recent = remember(version) { store.all().take(4) }
                if (recent.isEmpty()) {
                    Text("还没有写过。", fontSize = Ty.body, color = T.mut)
                } else {
                    recent.forEachIndexed { i, s ->
                        RowLine(
                            left = s.text,
                            sub = "${timeLabel(s.time)} · ${s.tag}",
                            last = i == recent.lastIndex
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Spacer(Modifier.height(14.dp))
            Text(
                "想调设置、看更新日志，点右上角的齿轮",
                fontSize = Ty.bodyS, color = T.mut,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            Spacer(Modifier.height(110.dp))
        }

        // ── 齿轮抽屉
        AnimatedVisibility(
            visible = sheet,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().background(Color(0x61262018))
                        .pressClickable { sheet = false }
                )
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.88f)
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(T.paper)
                        .border(1.dp, T.cline, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 26.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("设置与日志", fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = T.serif, color = T.ink)
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
                                .border(1.dp, T.cline, RoundedCornerShape(16.dp))
                                .pressClickable { sheet = false },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("×", fontSize = 16.sp, color = T.ink)
                        }
                    }

                    Column(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    ) {
                        Spacer(Modifier.height(14.dp))

                        PaperCard {
                            BlockTitle("功能")
                            Spacer(Modifier.height(4.dp))
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("摇一摇速记", fontSize = Ty.body, color = T.ink2)
                                    Spacer(Modifier.height(3.dp))
                                    Text("在别的 App 里摇一摇，弹出速记窗", fontSize = Ty.note, color = T.faint, lineHeight = 17.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(shakeOn) {
                                    if (!shakeOn && !android.provider.Settings.canDrawOverlays(ctx)) {
                                        val intent = android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:" + ctx.packageName)
                                        )
                                        ctx.startActivity(intent)
                                        toast = "先允许砚台显示悬浮窗，回来再打开开关"
                                    }
                                    if (!shakeOn && android.os.Build.VERSION.SDK_INT >= 33) {
                                        (ctx as? android.app.Activity)?.requestPermissions(
                                            arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7
                                        )
                                    }
                                    onShakeToggle(!shakeOn)
                                }
                            }
                            GhostButton("不弹？去开后台弹出和自启动") {
                                val intent = android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:" + ctx.packageName)
                                )
                                ctx.startActivity(intent)
                            }
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(14.dp))
                            Text("微信读书", fontSize = Ty.body, color = T.ink2)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "填 Key 后能导入划线和笔记。Key 在微信读书「我 → 设置 → 微信读书 Skill」里复制，只存本机。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            var wereadKey by remember { mutableStateOf(WeRead.getKey(ctx)) }
                            PaperField(
                                value = wereadKey,
                                onChange = { wereadKey = it; WeRead.setKey(ctx, it) },
                                placeholder = "wrk- 开头的 Key"
                            )
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(14.dp))
                            Text("抽灵感词库", fontSize = Ty.body, color = T.ink2)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "加的词进「我的词」，在速记页切换来源。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            var wordDraft by remember { mutableStateOf("") }
                            var customWords by remember { mutableStateOf(WordPool.customWords(ctx)) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    PaperField(
                                        value = wordDraft,
                                        onChange = { wordDraft = it },
                                        placeholder = "加一个词，比如：天台"
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(Modifier.width(76.dp)) {
                                    PButton("加上", enabled = wordDraft.isNotBlank()) {
                                        WordPool.addCustom(ctx, wordDraft)
                                        wordDraft = ""
                                        customWords = WordPool.customWords(ctx)
                                    }
                                }
                            }
                            if (customWords.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                customWords.forEachIndexed { i, w ->
                                    Box(Modifier.pressClickable {
                                        WordPool.removeCustom(ctx, w)
                                        customWords = WordPool.customWords(ctx)
                                        toast = "删了「$w」"
                                    }) {
                                        RowLine(left = w, right = "点删", last = i == customWords.lastIndex)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        PaperCard {
                            BlockTitle("数据")
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "速记、句子、待读和引文都只存这台手机。导出会把它们拼成一段文字复制到剪贴板，你可以粘到任何地方留底。",
                                fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            if (toast.isNotEmpty()) {
                                Text(toast, fontSize = Ty.bodyS, color = T.ac)
                                Spacer(Modifier.height(8.dp))
                            }
                            PButton("导出到剪贴板") {
                                val out = buildString {
                                    appendLine("砚台导出 · $monthLabel")
                                    appendLine()
                                    appendLine("【速记】")
                                    store.all().forEach { appendLine("- ${it.text}（${it.tag}）") }
                                    appendLine()
                                    appendLine("【句子库】")
                                    lines.all().forEach { appendLine("- ${it.text}") }
                                    appendLine()
                                    appendLine("【梦（以前记的）】")
                                    dreams.all().forEach { appendLine("- ${it.text}") }
                                    appendLine()
                                    appendLine("【待读】")
                                    keeps.all().forEach { appendLine("- 《${it.title}》 ${it.from}") }
                                    appendLine()
                                    appendLine("【引文】")
                                    cites.all().forEach { appendLine("- ${cites.formatted(it)}") }
                                }
                                clip.setText(AnnotatedString(out))
                                toast = "已复制到剪贴板"
                            }
                        }

                        Spacer(Modifier.height(14.dp))

            // ── 示例数据
            PaperCard(Modifier.fallingIn(5)) {
                BlockTitle("示例数据", if (demoN > 0) "现在有 $demoN 条" else "已经没有示例了")
                Spacer(Modifier.height(8.dp))
                Text(
                    "第一次打开时会灌一批示例碎片、句子、梦和待读，好让界面不空着。" +
                        "清掉它们只删示例，你自己写的一条不动；清掉了想再看一遍，点「重新载入示例」就能补回来。",
                    fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                )
                Spacer(Modifier.height(12.dp))
                if (toast.isNotEmpty()) {
                    Text(toast, fontSize = Ty.bodyS, color = T.ac)
                    Spacer(Modifier.height(8.dp))
                }
                Row {
                    Box(Modifier.weight(1f)) {
                        GhostButton("重新载入示例") {
                            val n = store.reseed() + lines.reseed() + dreams.reseed() +
                                keeps.reseed() + cites.reseed() + draws.reseed() + mines.reseed()
                            toast = if (n > 0) "补了 $n 条示例" else "示例都在，不用重灌"
                            onChanged()
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (confirmClear) {
                            PButton("再点一次确认") {
                                val n = store.clearDemo() + lines.clearDemo() + dreams.clearDemo() +
                                    keeps.clearDemo() + cites.clearDemo() + draws.clearDemo() + mines.clearDemo()
                                toast = "清掉了 $n 条示例"
                                confirmClear = false
                                onChanged()
                            }
                        } else {
                            GhostButton("清除示例数据") {
                                if (demoN == 0) toast = "已经没有示例了"
                                else confirmClear = true
                            }
                        }
                    }
                }
            }



                        Spacer(Modifier.height(14.dp))

                        PaperCard {
                            BlockTitle("更新日志", CURRENT_VERSION)
                            Spacer(Modifier.height(12.dp))
                            var openRel by remember { mutableStateOf<String?>(null) }
                            var showOld by remember { mutableStateOf(false) }
                            RELEASES.forEachIndexed { i, rel ->
                                if (i == 1) {
                                    Box(Modifier.fillMaxWidth().pressClickable { showOld = !showOld }) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("以前的版本（${RELEASES.size - 1} 版）", fontSize = Ty.note, color = T.mut)
                                            Text(if (showOld) "收起" else "展开", fontSize = Ty.note, color = T.faint)
                                        }
                                    }
                                }
                                if (i == 0 || showOld) {
                                if (i > 0) {
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(T.rowLine))
                                    Spacer(Modifier.height(10.dp))
                                }
                                val expanded = i == 0 || openRel == rel.version
                                Box(Modifier.fillMaxWidth().pressClickable {
                                    if (i > 0) openRel = if (openRel == rel.version) null else rel.version
                                }) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(rel.version, fontSize = Ty.note, fontWeight = FontWeight.Bold, color = T.ac)
                                            Spacer(Modifier.width(8.dp))
                                            Text(rel.date, fontSize = Ty.note, color = T.faint)
                                            if (i == 0) {
                                                Spacer(Modifier.width(8.dp))
                                                Text("最新", fontSize = Ty.note, color = T.seal)
                                            }
                                        }
                                        if (i > 0) {
                                            Text(if (expanded) "收起" else "展开", fontSize = Ty.note, color = T.faint)
                                        }
                                    }
                                }
                                if (expanded) {
                                    Spacer(Modifier.height(5.dp))
                                    rel.points.forEach { pt ->
                                        Row(Modifier.padding(bottom = 3.dp)) {
                                            Text("·", fontSize = 13.sp, color = T.cline, modifier = Modifier.padding(end = 6.dp))
                                            Text(pt, fontSize = 13.sp, color = T.ink2, lineHeight = 20.sp)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.rowLine))
                                    Spacer(Modifier.height(12.dp))
                            Text(
                                "砚台 · 写给你的，也写给自己的。数据只存这台手机，不上传。",
                                fontSize = 12.sp, color = T.mut, lineHeight = 18.sp
                            )
                        }
                        Spacer(Modifier.height(110.dp))

                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.height(92.dp).clip(RoundedCornerShape(T.rIn))
            .background(T.card)
            .border(1.dp, T.cline, RoundedCornerShape(T.rIn))
            .padding(14.dp)
    ) {
        Text(
            value, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = T.ink
        )
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = Ty.note, color = T.mut, lineHeight = 16.sp)
    }
}
