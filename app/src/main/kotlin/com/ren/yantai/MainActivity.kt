package com.ren.yantai

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView)?.apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            // 原型按 375pt 宽画的：整屏按「实际宽度 / 375」等比放大，字号、间距、圆角一起走
            val base = LocalDensity.current
            val screenW = LocalConfiguration.current.screenWidthDp.toFloat()
            val k = (screenW / 375f).coerceIn(1f, 1.30f)
            CompositionLocalProvider(
                LocalDensity provides Density(base.density * k, base.fontScale)
            ) { YantaiApp() }
        }
    }
}

fun todayLabel(): String {
    val now = java.util.Calendar.getInstance()
    val md = java.text.SimpleDateFormat("M月d日", java.util.Locale.CHINA).format(java.util.Date())
    val week = when (now.get(java.util.Calendar.DAY_OF_WEEK)) {
        java.util.Calendar.MONDAY -> "周一"
        java.util.Calendar.TUESDAY -> "周二"
        java.util.Calendar.WEDNESDAY -> "周三"
        java.util.Calendar.THURSDAY -> "周四"
        java.util.Calendar.FRIDAY -> "周五"
        java.util.Calendar.SATURDAY -> "周六"
        else -> "周日"
    }
    return "$md $week"
}

fun timeLabel(ms: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val now = java.util.Calendar.getInstance()
    val sameDay = c.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
        c.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR)
    val hm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(ms))
    return if (sameDay) "今天 $hm" else java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.CHINA).format(java.util.Date(ms))
}

/** 梦按日期记，不显示到分钟：醒来记的具体几点没意义 */
fun dayLabel(ms: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val now = java.util.Calendar.getInstance()
    val days = ((now.timeInMillis - ms) / 86_400_000L).toInt()
    return when {
        c.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR) &&
            c.get(java.util.Calendar.DAY_OF_YEAR) == now.get(java.util.Calendar.DAY_OF_YEAR) -> "今天"
        days in 1..2 -> "${days + 1} 天前"
        else -> java.text.SimpleDateFormat("M月d日", java.util.Locale.CHINA).format(java.util.Date(ms))
    }
}

/** 五页固定：速记 / 素材 / 打磨 / 引文 / 我的 */
private val TABS = listOf("速记", "素材", "打磨", "引文", "我的")

@Composable
fun YantaiApp() {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val lines = remember { LineStore(ctx) }
    val mines = remember { MineStore(ctx) }
    val dreams = remember { DreamStore(ctx) }
    val keeps = remember { KeepStore(ctx) }
    val cites = remember { CiteStore(ctx) }
    val draws = remember { DrawStore(ctx) }
    var version by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var shakeSignal by remember { mutableIntStateOf(0) }
    var shakeOn by remember { mutableStateOf(ShakeConfig.enabled(ctx)) }
    var shakeSens by remember { mutableIntStateOf(ShakeConfig.sensitivity(ctx)) }
    var ballOn by remember { mutableStateOf(ShakeConfig.ballEnabled(ctx)) }
    var notifOn by remember { mutableStateOf(ShakeConfig.notifEnabled(ctx)) }
    // 刚删掉的那条：底下给一条「撤销」，几秒后自己消失
    var undo by remember { mutableStateOf<UndoOffer?>(null) }
    var undoToken by remember { mutableIntStateOf(0) }
    val offerUndo: (UndoOffer) -> Unit = { o ->
        undo = o
        undoToken++
    }
    val haptic = LocalHapticFeedback.current

    // 速记通知 / 摇一摇 / 悬浮球都住在同一个前台服务里：开着一个服务就活着，全关才停。
    // 速记通知是主入口，不依赖摇一摇；摇一摇和悬浮球还要悬浮窗权限才使得上劲
    fun syncShakeService() {
        val canOverlay = android.provider.Settings.canDrawOverlays(ctx)
        val alive = notifOn || ((shakeOn || ballOn) && canOverlay)
        if (alive) ShakeService.start(ctx) else ShakeService.stop(ctx)
    }
    LaunchedEffect(notifOn, shakeOn, ballOn) { syncShakeService() }
    // 从悬浮窗授权页回来时再对一次，不然刚授权完服务还没起来
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, shakeOn, ballOn, notifOn) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                // 悬浮窗可能在应用外往速记里存了新条目，回来先重读文件再刷新界面
                store.reload()
                version++
                syncShakeService()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 悬浮窗、控制中心磁贴、通知里写完会发这个信号。
    // 砚台在前台时点悬浮球不会让 Activity pause，光靠 ON_RESUME 等不到那一下，
    // 这条让速记页当场重读并刷新，也保证下一下保存不会拿着旧缓存整份写回
    DisposableEffect(Unit) {
        val off = DataSignals.listen {
            store.reload()
            version++
        }
        onDispose { off() }
    }

    Box(Modifier.fillMaxSize().background(T.paper)) {
        XuanPaper()
        Box(Modifier.fillMaxSize()) {
            when (tab) {
                0 -> key("snip") {
                    SnipScreen(store, lines, draws, version, shakeSignal, { version++ }, offerUndo) { a, b, poem ->
                        store.add("【$a/$b】$poem", "句子")
                        version++
                    }
                }
                1 -> key("material") {
                    MaterialScreen(lines, keeps, store, version, { version++ }, offerUndo)
                }
                2 -> key("polish") {
                    PolishScreen(mines, version) { version++ }
                }
                3 -> key("cite") {
                    CiteScreen(cites, lines, version, { version++ }, offerUndo)
                }
                else -> key("me") {
                    MeScreen(store, lines, dreams, keeps, cites, draws, mines, version, shakeOn, shakeSens, { on ->
                        shakeOn = on
                        ShakeConfig.setEnabled(ctx, on)
                    }, { level ->
                        shakeSens = level
                        ShakeConfig.setSensitivity(ctx, level)
                        // 让服务换一套判定参数
                        syncShakeService()
                    }, ballOn, { on ->
                        ballOn = on
                        ShakeConfig.setBallEnabled(ctx, on)
                    }, notifOn, { on ->
                        notifOn = on
                        ShakeConfig.setNotifEnabled(ctx, on)
                    }) { version++ }
                }
            }
        }
        NavCapsule(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        // 撤销条压在导航胶囊上面，删完几秒内点得到
        UndoBar(
            offer = undo,
            token = undoToken,
            onUndo = {
                undo?.restore?.invoke()
                undo = null
                version++
            },
            onExpire = { undo = null },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
            // 留多久在齿轮里调，默认 7.5 秒
            stayMs = Prefs.undoMs(ctx)
        )
    }
}

/** 宣纸底纹：照真实宣纸做的图——细密纸浆颗粒、长纤维和暖黄云絮，五页同一张。 */
@Composable
private fun XuanPaper() {
    Image(
        painter = painterResource(R.drawable.xuan_paper),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
    )
}

/**
 * 悬浮图标胶囊（v11.14/11.15）：同纸提亮的实色底、全圆角、高 60dp，
 * 当前页是主色实心胶囊且比其余页宽一档（flex 1.45）。
 */
@Composable
private fun NavCapsule(current: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    Row(
        modifier.padding(horizontal = 18.dp).padding(bottom = NavSpace.gap)
            .shadow(NavSpace.shadow, RoundedCornerShape(30.dp), ambientColor = Color(0x5A3C3020))
            .clip(RoundedCornerShape(30.dp))
            .background(T.navbg)
            .height(NavSpace.capsule)
            .padding(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TABS.forEachIndexed { i, label ->
            val on = i == current
            val s by animateFloatAsState(
                if (on) 1f else 0.92f,
                spring(stiffness = 420f, dampingRatio = 0.5f),
                label = "navScale$i"
            )
            Row(
                Modifier.then(if (on) Modifier.weight(1.45f) else Modifier.weight(1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(25.dp))
                    .background(if (on) T.ac else Color.Transparent)
                    .pressClickable { onPick(i) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer(scaleX = s, scaleY = s)
                ) {
                    val c = if (on) Color.White else Color(0xFF97907F)
                    when (i) {
                        0 -> IconPen(c)
                        1 -> IconStack(c)
                        2 -> IconSpark(c)
                        3 -> IconQuote(c)
                        else -> IconPerson(c)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        label, fontSize = 11.5.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = T.serif,
                        color = if (on) Color.White else Color(0xFF97907F)
                    )
                }
            }
        }
    }
}
