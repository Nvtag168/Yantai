package com.ren.yantai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 删、撤销、回收站。
 *
 * 删除一律是软删除：条目照旧留在原来的 json 里，只多记一个 deletedAt，
 * 界面各处读 [Store.all] 这类方法时把它滤掉，所以「删了」和「还在」是同一条数据，
 * 撤销只是把 deletedAt 归零，不需要再拼一遍内容。
 */

/** 删完给的那条「撤销」：一句话 + 怎么把这条捡回来 */
data class UndoOffer(val text: String, val restore: () -> Unit)

/**
 * 长按一条就删，向左划一段也删。划的时候底下透出「松手删」，
 * 没划够松手就弹回去。onClick 留着给本来就点了有用的行（比如切换核对状态）。
 *
 * 划的手感刻意做钝，具体三档数值在 [Prefs.swipeFeel]：默认档前 46dp 只按 0.6 跟手
 * （先给一点阻尼，一碰不会整行跑），之后一比一跟；行要滑开 96dp 才算到位，
 * 对应手指大约要划 114dp，并且只有松手那一刻在 [detectHorizontalDragGestures] 的
 * onDragEnd 里才真删，划一半停住不会自己删。长按压根没动，还是系统默认那 500ms。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SwipeToDelete(
    key: Any,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val offset = remember(key) { Animatable(0f) }
    // 手指累计划了多远；画面上露出多少由 damped() 算，跟手指不是一比一
    var raw by remember(key) { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    // 手感三档在齿轮里调，默认档和上一版一样
    val ctx = LocalContext.current
    val feel = remember(ctx) { Prefs.swipeFeel(ctx) }
    val dampZone = with(LocalDensity.current) { feel.dampZoneDp.dp.toPx() }
    val maxDrag = with(LocalDensity.current) { 132.dp.toPx() }
    val trigger = with(LocalDensity.current) { feel.triggerDp.dp.toPx() }
    val maxRaw = with(LocalDensity.current) { 260.dp.toPx() }
    val dragging by remember(key) { derivedStateOf { offset.value < 0f } }
    val armed by remember(key) { derivedStateOf { offset.value <= -trigger } }

    // 阻尼：起手只按 feel.follow 跟手，过了 dampZone 再一比一，整体封顶 maxDrag
    fun damped(r: Float): Float =
        if (r <= dampZone) r * feel.follow
        else (dampZone * feel.follow + (r - dampZone)).coerceAtMost(maxDrag)

    Box(modifier) {
        if (dragging) {
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(T.rIn)).background(T.tint),
                contentAlignment = Alignment.CenterEnd
            ) {
                // 一颗小药丸，不抢纸条上的字
                Box(
                    Modifier.padding(end = 12.dp)
                        .clip(RoundedCornerShape(T.rChip))
                        .background(if (armed) T.ac else T.cline)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (armed) "松手删" else "再往左",
                        fontSize = Ty.note, fontWeight = FontWeight.SemiBold,
                        color = if (armed) Color.White else T.mut
                    )
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onClick?.invoke() },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDelete()
                    }
                )
                .pointerInput(key) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, drag ->
                            change.consume()
                            raw = (raw - drag).coerceIn(0f, maxRaw)
                            scope.launch { offset.snapTo(-damped(raw)) }
                        },
                        onDragEnd = {
                            // 到位了也要松手才删；松手时没到位就退回去
                            if (offset.value <= -trigger) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDelete()
                            }
                            raw = 0f
                            scope.launch { offset.animateTo(0f, tween(170)) }
                        },
                        onDragCancel = {
                            raw = 0f
                            scope.launch { offset.animateTo(0f, tween(170)) }
                        }
                    )
                }
        ) {
            content()
        }
    }
}

/**
 * 底部那条「撤销」：默认留 7.5 秒（齿轮里能改成 4 / 12 秒），到点自己消失，
 * 点一下就捡回来；连删时以最后一条为准重新计时。
 */
@Composable
fun UndoBar(
    offer: UndoOffer?,
    token: Int,
    onUndo: () -> Unit,
    onExpire: () -> Unit,
    modifier: Modifier = Modifier,
    stayMs: Long = 7500L
) {
    if (offer == null) return
    LaunchedEffect(token) {
        kotlinx.coroutines.delay(stayMs)
        onExpire()
    }
    Box(modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(T.ink)
                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(14.dp))
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${offer.text}，进了回收站",
                fontSize = Ty.bodyS, color = T.inkSub, lineHeight = 18.sp,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).pressClickable { onUndo() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("撤销", fontSize = Ty.btn, fontWeight = FontWeight.Bold, color = T.acc)
            }
        }
    }
}

/** 回收站里一条东西的来路 */
enum class BinKind(val label: String) {
    SNIP("速记"), LINE("句子"), CITE("引文"), KEEP("待读")
}

/** 回收站列表里的一行：四类条目拍平成同一种 */
data class BinEntry(
    val kind: BinKind,
    val id: String,
    val title: String,
    val sub: String,
    val at: Long,
    val seed: Boolean
)

/**
 * 四份 store 的回收站放到一起看。
 * 不改各自的文件结构，攒起来是按删除时间倒序的一张表。
 */
class TrashBin(
    private val snips: Store,
    private val lines: LineStore,
    private val cites: CiteStore,
    private val keeps: KeepStore
) {
    fun entries(): List<BinEntry> = (
        snips.trash().map {
            BinEntry(BinKind.SNIP, it.id, it.text, "速记 · ${it.tag}", it.deletedAt, Demo.isSeed(it.id))
        } + lines.trash().map {
            BinEntry(BinKind.LINE, it.id, it.text, "句子", it.deletedAt, Demo.isSeed(it.id))
        } + cites.trash().map {
            BinEntry(
                BinKind.CITE, it.id, it.text,
                if (it.source.isBlank()) "引文 · 没写出处" else "引文 · ${it.source}",
                it.deletedAt, Demo.isSeed(it.id)
            )
        } + keeps.trash().map {
            BinEntry(BinKind.KEEP, it.id, "《${it.title}》", "待读 · ${it.from}", it.deletedAt, Demo.isSeed(it.id))
        }
        ).sortedByDescending { it.at }

    fun count(): Int = snips.trashCount() + lines.trashCount() + cites.trashCount() + keeps.trashCount()

    fun restore(e: BinEntry) {
        when (e.kind) {
            BinKind.SNIP -> snips.restore(e.id)
            BinKind.LINE -> lines.restore(e.id)
            BinKind.CITE -> cites.restore(e.id)
            BinKind.KEEP -> keeps.restore(e.id)
        }
    }

    fun purge(e: BinEntry) {
        when (e.kind) {
            BinKind.SNIP -> snips.purge(e.id)
            BinKind.LINE -> lines.purge(e.id)
            BinKind.CITE -> cites.purge(e.id)
            BinKind.KEEP -> keeps.purge(e.id)
        }
    }

    fun clearAll(): Int =
        snips.purgeAll() + lines.purgeAll() + cites.purgeAll() + keeps.purgeAll()
}

/**
 * 回收站：从「我的」点开的一整页，能恢复、能彻底删、能一次清空。
 * 页末留 110dp，跟别的页一样，让底下那枚导航胶囊压得住。
 */
@Composable
fun TrashSheet(
    bin: TrashBin,
    version: Int,
    onChanged: () -> Unit,
    onClose: () -> Unit
) {
    val items = remember(version) { bin.entries() }
    var confirmWipe by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().background(T.paper)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(26.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "回收站", fontSize = Ty.ptitle, fontWeight = FontWeight.Bold,
                    fontFamily = T.serif, color = T.ink
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    if (items.isEmpty()) "空的 · 删掉的东西会先来这儿"
                    else "${items.size} 条 · 删掉的都在这里，随时能捡回来",
                    fontSize = Ty.bodyS, color = T.mut
                )
            }
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(T.card)
                    .border(1.dp, T.cline, RoundedCornerShape(12.dp))
                    .pressClickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("×", fontSize = 18.sp, color = T.ink)
            }
        }

        Spacer(Modifier.height(14.dp))

        if (items.isEmpty()) {
            PaperCard {
                Text(
                    "还没有删过东西。速记、句子、引文、待读，长按一条或者向左划一下就能删，删掉先来这儿。",
                    fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                )
            }
        }

        BinKind.values().forEach { kind ->
            val group = items.filter { it.kind == kind }
            if (group.isNotEmpty()) {
                PaperCard {
                    BlockTitle(kind.label, "${group.size} 条")
                    Spacer(Modifier.height(2.dp))
                    group.forEachIndexed { i, e ->
                        BinRow(
                            e = e,
                            last = i == group.lastIndex,
                            onRestore = {
                                bin.restore(e)
                                toast = "捡回来一条${e.kind.label}"
                                onChanged()
                            },
                            onPurge = {
                                bin.purge(e)
                                toast = "彻底删掉一条${e.kind.label}"
                                onChanged()
                            }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        if (items.isNotEmpty()) {
            PaperCard {
                BlockTitle("清空回收站")
                Spacer(Modifier.height(8.dp))
                Text(
                    "还在回收站里的东西不占正页，能一直放着；彻底删掉才真的没了。",
                    fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp
                )
                if (toast.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(toast, fontSize = Ty.bodyS, color = T.ac)
                }
                Spacer(Modifier.height(12.dp))
                if (confirmWipe) {
                    PButton("再点一次，全部彻底删掉") {
                        bin.clearAll()
                        confirmWipe = false
                        toast = "回收站清空了"
                        onChanged()
                    }
                } else {
                    GhostButton("清空回收站") { confirmWipe = true }
                }
            }
        } else if (toast.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(toast, fontSize = Ty.bodyS, color = T.ac)
        }

        Spacer(Modifier.height(110.dp))
    }
}

/** 回收站里的一行：内容 + 恢复 + 彻底删（要点两下） */
@Composable
private fun BinRow(
    e: BinEntry,
    last: Boolean,
    onRestore: () -> Unit,
    onPurge: () -> Unit
) {
    var armed by remember(e.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    e.title, fontSize = 14.sp, fontFamily = T.serif, color = T.ink,
                    lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    (if (e.seed) "示例 · " else "") + e.sub + " · " + shortDate(e.at) + " 删",
                    fontSize = Ty.note, color = T.faint
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.pressClickable { onRestore() }) { Tag("恢复", accent = true) }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.pressClickable {
                    if (armed) onPurge() else armed = true
                }
            ) {
                Tag(if (armed) "真删？" else "彻底删")
            }
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(T.rowLine))
    }
}
