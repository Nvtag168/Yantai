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
    shakeSens: Int,
    onShakeToggle: (Boolean) -> Unit,
    onShakeSens: (Int) -> Unit,
    ballOn: Boolean,
    onBallToggle: (Boolean) -> Unit,
    notifOn: Boolean,
    onNotifToggle: (Boolean) -> Unit,
    onChanged: () -> Unit
) {
    var sheet by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    val clip = LocalClipboardManager.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // 每次回到界面（version 变化）都重新对一遍权限，去系统里开完回来状态就是新的
    val canOverlay = remember(version) { android.provider.Settings.canDrawOverlays(ctx) }
    // 系统层面的通知权限（和下面「速记通知」那个开关不是一回事，别重名）
    val notifAllowed = remember(version) {
        androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }
    val ignoringBattery = remember(version) {
        (ctx.getSystemService(android.os.PowerManager::class.java))
            ?.isIgnoringBatteryOptimizations(ctx.packageName) == true
    }
    // 控制中心里有没有「速记」磁贴：主看磁贴自己被系统绑定时记下的标记
    // （onTileAdded / onStartListening 才会触发），再顺手对一下系统的磁贴列表。
    // 直接读那份列表有的 ROM 不让，读不到就只认标记。
    val tileAdded = remember(version) {
        ShakeConfig.tileAdded(ctx) || runCatching {
            listOf("sysui_qs_tiles", "qs_tiles").firstNotNullOfOrNull { key ->
                android.provider.Settings.Secure.getString(ctx.contentResolver, key)
            }
        }.getOrNull()?.contains("QuickNoteTile") == true
    }
    fun openSystem(intent: android.content.Intent) {
        runCatching {
            if (ctx !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }.onFailure { toast = "打不开这个系统页，去 设置 → 应用 → 砚台 里手动开" }
    }
    val monthLabel = remember {
        java.text.SimpleDateFormat("M月", java.util.Locale.CHINA).format(java.util.Date())
    }
    var confirmClear by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    val bin = remember { TrashBin(store, lines, cites, keeps) }
    val trashN = remember(version) { bin.count() }

    // 齿轮里能调的三个参数，默认值就是以前写死的那套
    var swipeLevel by remember { mutableIntStateOf(Prefs.swipe(ctx)) }
    var undoMs by remember { mutableLongStateOf(Prefs.undoMs(ctx)) }
    var listN by remember { mutableIntStateOf(Prefs.listCount(ctx)) }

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
                    // 这一页唯一的一枚蓝徽章
                    Tag("今天 $todayN 条", accent = true, ink = true)
                    Spacer(Modifier.width(10.dp))
                    Text("今天已抽 $drawN 次", fontSize = Ty.tiny, color = T.inkMute)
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
                BlockTitle("最近写的", "最新 $listN 条")
                Spacer(Modifier.height(4.dp))
                val recent = remember(version, listN) { store.all().take(listN) }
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

            // ── 回收站：删掉的速记、句子、引文、待读都在这儿
            PaperCard(Modifier.fallingIn(5)) {
                BlockTitle("回收站", if (trashN > 0) "$trashN 条" else "空的")
                Spacer(Modifier.height(8.dp))
                Text(
                    "速记、句子、引文、待读删掉之后先来这儿，随时能捡回来；在回收站里再删一次才真的没了。",
                    fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                )
                Spacer(Modifier.height(12.dp))
                GhostButton(if (trashN > 0) "打开回收站 · $trashN 条" else "打开回收站") { showTrash = true }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "想调设置、看更新日志，点右上角的齿轮",
                fontSize = Ty.bodyS, color = T.mut,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            PageBottomSpace()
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
                            BlockTitle("速记的三个入口")
                            Spacer(Modifier.height(4.dp))

                            // ① 常驻通知：速记的主入口，和摇一摇无关
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("速记通知", fontSize = Ty.body, color = T.ink2)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        if (notifOn) "通知栏常驻一条，点上面的「速记」就能写一句，跟摇一摇开不开无关"
                                        else "关着：通知栏里没有「速记」按钮",
                                        fontSize = Ty.note, color = if (notifOn) T.faint else T.ac,
                                        lineHeight = 17.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(notifOn) {
                                    if (!notifOn && android.os.Build.VERSION.SDK_INT >= 33) {
                                        (ctx as? android.app.Activity)?.requestPermissions(
                                            arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7
                                        )
                                    }
                                    onNotifToggle(!notifOn)
                                }
                            }
                            Text(
                                "关掉之后通知栏就干净了；摇一摇和悬浮球也关着时，后台服务会一起停。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )

                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(12.dp))

                            // ② 控制中心磁贴：状态来自磁贴自己的绑定回调
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("控制中心磁贴", fontSize = Ty.body, color = T.ink2)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        if (tileAdded) "已经加进控制中心了，下拉点「速记」直接开全屏速记页"
                                        else "还没加进控制中心",
                                        fontSize = Ty.note,
                                        color = if (tileAdded) T.faint else T.ac,
                                        lineHeight = 17.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Tag(
                                    if (tileAdded) "已加入" else "未加入",
                                    accent = !tileAdded
                                )
                            }
                            Text(
                                "加进去的办法：下拉通知栏 → 点右上角的编辑（铅笔）→ 把「速记」拖到上面。" +
                                    "系统没给应用直接打开编辑页的口子，这一步只能手动拖一次；拖完回来看，这里就变成「已加入」。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )

                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(12.dp))

                            // ③ 悬浮球：默认关，开了在屏幕边上常驻一个「记」，点一下就是速记窗
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("屏幕边缘悬浮球", fontSize = Ty.body, color = T.ink2)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        "开着一个「记」字小球，点一下弹出速记窗；能拖，松手的位置会记住",
                                        fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(ballOn) {
                                    if (!ballOn && !canOverlay) {
                                        openSystem(
                                            android.content.Intent(
                                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                android.net.Uri.parse("package:" + ctx.packageName)
                                            )
                                        )
                                        toast = "先允许砚台显示悬浮窗，回来再打开开关"
                                    }
                                    onBallToggle(!ballOn)
                                }
                            }
                            Text(
                                "写进去的都在速记页里：磁贴开的是全屏页，通知按钮和悬浮球弹的还是浮窗。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )

                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(12.dp))

                            // 摇一摇：留着，但这一版默认关，也不再推荐
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("摇一摇速记（不推荐）", fontSize = Ty.body, color = T.ink2)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        "在别的 App 里摇手机，弹出速记窗",
                                        fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Switch(shakeOn) {
                                    if (!shakeOn && !canOverlay) {
                                        openSystem(
                                            android.content.Intent(
                                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                android.net.Uri.parse("package:" + ctx.packageName)
                                            )
                                        )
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
                            Text(
                                "这个机型（vivo / iQOO 这类）会把在后台听传感器的进程冻住，摇一摇经常在锁屏或别的 App 里失灵，" +
                                    "这一版默认关掉、也不打算再绕系统。要用上面的通知、磁贴、小球就够了。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )

                            // 灵敏度只在摇一摇开着时才有意义
                            if (shakeOn) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("灵敏度", fontSize = Ty.body, color = T.ink2)
                                    Spacer(Modifier.weight(1f))
                                    ShakeConfig.levelNames.forEachIndexed { i, name ->
                                        Box(Modifier.pressClickable { onShakeSens(i) }) {
                                            Tag(name, accent = shakeSens == i)
                                        }
                                        if (i != ShakeConfig.levelNames.lastIndex) {
                                            Spacer(Modifier.width(8.dp))
                                        }
                                    }
                                }
                                Text(
                                    "摇不出来选「灵」，走路颠簸也乱弹选「稳」。",
                                    fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                                )
                            } else {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "灵敏度：摇一摇关着，打开开关后才能调。",
                                    fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(12.dp))

                            Text("要哪些权限", fontSize = Ty.body, color = T.ink2)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "速记通知要通知权限；悬浮球、摇一摇要悬浮窗权限，磁贴不用。点右边直接进系统页。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            PermRow("悬浮窗", canOverlay) {
                                openSystem(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + ctx.packageName)
                                    )
                                )
                            }
                            PermRow("通知", notifAllowed) {
                                openSystem(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                    ).putExtra(
                                        android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName
                                    )
                                )
                            }
                            PermRow("后台运行（忽略电池优化）", ignoringBattery) {
                                openSystem(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        android.net.Uri.parse("package:" + ctx.packageName)
                                    )
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "自启动在 设置 → 应用 → 砚台 里：小米是「自启动」和「后台弹出界面」，" +
                                    "华为是「应用启动管理」，OPPO / vivo 是「自启动 · 后台运行」，都要打开。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            GhostButton("打开砚台的系统设置页（应用信息）") {
                                openSystem(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:" + ctx.packageName)
                                    )
                                )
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

                        // 手感与列表：以前写死在代码里的三样，搬出来给用户调；默认值一个没动
                        PaperCard {
                            BlockTitle("手感与列表")
                            Spacer(Modifier.height(4.dp))

                            // ① 左划删除的判定距离与阻尼
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("左划删除", fontSize = Ty.body, color = T.ink2)
                                Spacer(Modifier.weight(1f))
                                Prefs.swipeNames.forEachIndexed { i, name ->
                                    Box(Modifier.pressClickable {
                                        swipeLevel = i
                                        Prefs.setSwipe(ctx, i)
                                        onChanged()
                                    }) {
                                        Tag(name, accent = swipeLevel == i)
                                    }
                                    if (i != Prefs.swipeNames.lastIndex) Spacer(Modifier.width(8.dp))
                                }
                            }
                            Text(
                                "「默认」跟以前一模一样：行要划开将近一指宽才算到位，而且要松手才真删。" +
                                    "嫌费劲选「好划」，总误删选「难划」。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )

                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(12.dp))

                            // ② 撤销条留多久
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("撤销条停留", fontSize = Ty.body, color = T.ink2)
                                Spacer(Modifier.weight(1f))
                                Prefs.undoChoices.forEachIndexed { i, ms ->
                                    Box(Modifier.pressClickable {
                                        undoMs = ms
                                        Prefs.setUndoMs(ctx, ms)
                                        onChanged()
                                    }) {
                                        Tag(Prefs.undoLabel(ms), accent = undoMs == ms)
                                    }
                                    if (i != Prefs.undoChoices.lastIndex) Spacer(Modifier.width(8.dp))
                                }
                            }
                            Text(
                                "删完底下那条「撤销」留多久，默认 7.5 秒；连着删几条，以最后一条为准重新计时。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )

                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(T.cline))
                            Spacer(Modifier.height(12.dp))

                            // ③ 列表默认先摆几条
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("列表默认显示", fontSize = Ty.body, color = T.ink2)
                                Spacer(Modifier.weight(1f))
                                Prefs.listChoices.forEachIndexed { i, n ->
                                    Box(Modifier.pressClickable {
                                        listN = n
                                        Prefs.setListCount(ctx, n)
                                        onChanged()
                                    }) {
                                        Tag("$n 条", accent = listN == n)
                                    }
                                    if (i != Prefs.listChoices.lastIndex) Spacer(Modifier.width(8.dp))
                                }
                            }
                            Text(
                                "速记页和「最近写的」先摆几条，多的照旧收在「展开全部」里；默认还是 4 条，一条没删。",
                                fontSize = Ty.note, color = T.faint, lineHeight = 17.sp
                            )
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
                        "清掉它们只删示例，你自己写的一条不动，回收站里的示例也一起清掉；" +
                        "清掉了想再看一遍，点「重新载入示例」就能补回来，删进回收站的示例也一并捡回来。",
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
                                val expanded = true
                                Box(Modifier.fillMaxWidth()) {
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

        // ── 回收站：整页盖上来，能恢复也能彻底删
        AnimatedVisibility(
            visible = showTrash,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            TrashSheet(
                bin = bin,
                version = version,
                onChanged = { onChanged() },
                onClose = { showTrash = false }
            )
        }
    }
}

/** 权限一行：左边名字和状态，右边一颗「去开 / 再看」的药丸 */
@Composable
private fun PermRow(name: String, ok: Boolean, onGo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = Ty.body, color = T.ink2, lineHeight = 19.sp)
            Text(if (ok) "已开" else "未开", fontSize = Ty.note, color = if (ok) T.faint else T.ac)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.pressClickable { onGo() }) {
            Tag(if (ok) "再看" else "去开", accent = !ok)
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {    Column(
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
