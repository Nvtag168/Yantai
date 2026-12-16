package com.ren.yantai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 器物 v11.27 的公用件。
 * 规矩：卡片是同一张宣纸提亮一档，不是纯白；墨卡一页只放一张；
 * 朱红只给印章；主色只出现在圆点、按钮、药丸、进度这几种小东西上。
 */

/**
 * 宣纸卡：区块。v11.27 的光影是「外微影 + 顶部内侧一道亮线」，不是纯色块。
 * v1.4.8 起不再描边：一页只有墨卡一个落点，其余卡片靠纸色差、投影和留白分组，
 * 不靠一圈 hairline 把每块都框成同等重量。
 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    pad: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(T.rCard)
    Column(
        modifier.fillMaxWidth()
            .shadow(
                7.dp, shape, clip = false,
                ambientColor = Color(0xFF3A2C1A).copy(alpha = .16f),
                spotColor = Color(0xFF3A2C1A).copy(alpha = .26f)
            )
            .clip(shape)
            .background(T.card)
            .drawWithContent {
                drawContent()
                val h = 1.dp.toPx()
                drawLine(
                    Color.White.copy(alpha = .72f),
                    Offset(0f, h / 2f), Offset(size.width, h / 2f), strokeWidth = h
                )
            }
            .padding(pad),
        content = content
    )
}

/** 墨卡：把一页里最重的那句结论放在这里。左上留一处 12% 的主色柔光。 */
@Composable
fun InkCard(
    modifier: Modifier = Modifier,
    pad: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(T.rCard)
    Column(
        modifier.fillMaxWidth()
            .shadow(
                16.dp, shape, clip = false,
                ambientColor = Color(0xFF181210).copy(alpha = .5f),
                spotColor = Color(0xFF181210).copy(alpha = .7f)
            )
            .clip(shape)
            .background(T.inkc)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(T.acc.copy(alpha = .12f), Color.Transparent),
                        center = Offset(size.width * .08f, 0f),
                        radius = size.width * 1.15f
                    )
                )
            }
            .border(1.dp, Color(0x12FFFFFF), shape)
            .padding(pad),
        content = content
    )
}

/** 区块标题：主色圆点 + 一个字 + 一句注；注默认灰，一页只给一处 hot 上主色 */
@Composable
fun BlockTitle(title: String, note: String = "", ink: Boolean = false, hot: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(7.dp).clip(RoundedCornerShape(4.dp))
                .background(if (ink) T.acc else T.ac)
        )
        Spacer(Modifier.width(9.dp))
        Text(
            title, fontSize = Ty.h3, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = if (ink) T.inkBig else T.ink
        )
        if (note.isNotEmpty()) {
            Spacer(Modifier.width(9.dp))
            Text(
                note, fontSize = Ty.tiny, fontWeight = FontWeight.SemiBold,
                color = when {
                    ink -> T.acc
                    hot -> T.ac
                    else -> T.mut
                }
            )
        }
    }
}

/** 一行：左名右数，最后一条没有下划线 */
@Composable
fun RowLine(
    left: String,
    right: String = "",
    last: Boolean = false,
    leftColor: Color = T.ink2,
    rightColor: Color = T.ink,
    ink: Boolean = false,
    sub: String = ""
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Text(left, fontSize = Ty.body, color = if (ink) T.inkBig else leftColor, lineHeight = 20.sp)
                if (sub.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(sub, fontSize = Ty.note, color = if (ink) T.inkMute else T.faint)
                }
            }
            if (right.isNotEmpty()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    right, fontSize = Ty.body, fontWeight = FontWeight.SemiBold,
                    color = if (ink) T.inkBig else rightColor
                )
            }
        }
        if (!last) {
            Box(
                Modifier.fillMaxWidth().height(1.dp)
                    .background(if (ink) T.inkRow else T.rowLine)
            )
        }
    }
}

/** 速记的一条：左边一颗靛蓝小点，朱红只留给印章 */
@Composable
fun NoteLine(text: String, meta: String, last: Boolean = false) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
            Box(
                Modifier.padding(top = 7.dp).size(6.dp)
                    .clip(RoundedCornerShape(3.dp)).background(T.ac)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(text, fontSize = 14.5.sp, fontFamily = T.serif, color = T.ink, lineHeight = 23.sp)
                Spacer(Modifier.height(3.dp))
                Text(meta, fontSize = Ty.note, color = T.faint)
            }
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFDDD3BE)))
    }
}

/** 主按钮：整页至多一个 */
@Composable
fun PButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(T.rBtn))
            .background(if (enabled) T.ac else T.cline)
            .pressClickable { if (enabled) onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = Ty.btn, fontWeight = FontWeight.Bold,
            color = if (enabled) Color.White else T.faint
        )
    }
}

/** 次按钮 */
@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(T.rBtn))
            .background(if (enabled) T.tint else Color(0x12221E18))
            .pressClickable { if (enabled) onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = Ty.btn, fontWeight = FontWeight.Bold,
            color = if (enabled) T.ac else T.faint
        )
    }
}

/** 文字链：无底、蓝字，三级里最轻的一档，别再给它加底色 */
@Composable
fun LinkButton(
    text: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier.fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(T.rBtn))
            .pressClickable { if (enabled) onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = Ty.btn, fontWeight = FontWeight.SemiBold,
            color = if (enabled) T.ac else T.faint
        )
    }
}

/** 分段切换：选中的那半给浅底，另一半只留灰字，和按钮三级同一套主次 */
@Composable
fun SegButton(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(T.rBtn))
            .background(if (on) T.tint else Color.Transparent)
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = Ty.btn,
            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
            color = if (on) T.ac else T.mut
        )
    }
}

/** 墨卡里的按钮：主色实心，靠内亮边和顶部高光从墨里抬起来 */
@Composable
fun InkButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(T.rBtn))
            .background(T.ac)
            .border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(T.rBtn))
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = Ty.btn, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** 墨卡里的次按钮：26% 主色底 + 62% 主色描边 */
@Composable
fun InkGhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(T.rBtn))
            .background(Color(0x422F4B9E))
            .border(1.dp, Color(0x9E2F4B9E), RoundedCornerShape(T.rBtn))
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = Ty.btn, fontWeight = FontWeight.Bold, color = T.inkBig)
    }
}

/** 小药丸 */
@Composable
fun Tag(text: String, accent: Boolean = false, ink: Boolean = false, square: Boolean = false) {
    val shape = if (square) RoundedCornerShape(3.dp) else RoundedCornerShape(T.rChip)
    Box(
        Modifier
            .then(if (square) Modifier.border(1.dp, T.cline, shape) else Modifier)
            .clip(shape)
            .background(
                when {
                    accent && ink -> T.acc
                    accent -> T.ac
                    ink -> Color(0x1AFFFFFF)
                    else -> Color(0xFFF1EEE6)
                }
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text, fontSize = Ty.note, fontWeight = FontWeight.SemiBold,
            color = when {
                accent && ink -> Color(0xFF231D16)
                accent -> Color.White
                ink -> Color(0xFFE6DAC6)
                else -> Color(0xFF5B564C)
            }
        )
    }
}

/** 朱印：全屏唯一的一点朱红 */
@Composable
fun Seal(text: String, size: Dp = 56.dp, color: Color = T.seal, deg: Float = -3f) {
    Box(
        Modifier.size(size).rotate(deg)
            .clip(RoundedCornerShape(4.dp))
            .background(color)
            .border(1.dp, color.copy(0.9f), RoundedCornerShape(4.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = T.sealText,
            textAlign = TextAlign.Center, lineHeight = (size.value * 0.44f).sp
        )
    }
}

/** 名字印：主色底白字 */
@Composable
fun NameSeal(text: String, color: Color = T.ac) {
    Box(
        Modifier.size(56.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = 21.sp, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = Color.White,
            textAlign = TextAlign.Center, lineHeight = 26.sp
        )
    }
}

/** 纸条：宣纸 + 胶带 + 微倾，句子错落拼成一首 */
@Composable
fun Strip(text: String, from: String, deg: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        // 胶带
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-9).dp)
                .width(66.dp).height(17.dp).rotate(-1f)
                .background(T.tape)
        )
        Column(
            Modifier.fillMaxWidth().rotate(deg)
                .clip(RoundedCornerShape(2.dp))
                .background(T.stripBg)
                .border(1.dp, T.stripLine, RoundedCornerShape(2.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp)
        ) {
            Text(text, fontSize = 15.5.sp, fontFamily = T.serif, color = T.ink, lineHeight = 28.sp)
            if (from.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(from, fontSize = Ty.note, color = T.mut)
            }
        }
    }
}

/** 引文纸条：比截句的纸条更方，胶带贴角 */
@Composable
fun Cite(text: String, from: String, deg: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-8).dp)
                .width(58.dp).height(16.dp).rotate(-1f)
                .background(Color(0xEBEFE8D2))
        )
        Column(
            Modifier.fillMaxWidth().rotate(deg)
                .clip(RoundedCornerShape(2.dp))
                .background(T.stripBg)
                .border(1.dp, T.stripLine, RoundedCornerShape(2.dp))
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 13.dp)
        ) {
            Text(text, fontSize = 15.sp, fontFamily = T.serif, color = T.ink, lineHeight = 29.sp)
            Spacer(Modifier.height(6.dp))
            Text(from, fontSize = Ty.note, color = T.faint)
        }
    }
}

/** 竖排文字：整词一个字一个字往下排（Compose 没有 writing-mode） */
@Composable
fun VerticalText(
    text: String,
    size: androidx.compose.ui.unit.TextUnit,
    color: Color,
    weight: FontWeight = FontWeight.SemiBold,
    gap: Dp = 0.dp,
    lineHeight: Float = 1f
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        text.forEach { ch ->
            Text(
                ch.toString(),
                fontSize = size,
                fontWeight = weight,
                fontFamily = T.serif,
                color = color,
                lineHeight = size * lineHeight,
                maxLines = 1
            )
        }
    }
}

/** 进度条 */
@Composable
fun Prog(pct: Float, ink: Boolean = false, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (ink) Color(0x21FFFFFF) else Color(0x14221E18))
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(pct.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(4.dp))
                .background(if (ink) T.acc else T.ac)
        )
    }
}

/** 开关 */
@Composable
fun Switch(on: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier.width(46.dp).height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (on) T.ac else Color(0xFFE2DCCE))
            .clickable(
                interactionSource = androidx.compose.runtime.remember { MutableInteractionSource() },
                indication = null
            ) { onToggle() },
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(horizontal = 3.dp).size(22.dp)
                .clip(RoundedCornerShape(11.dp)).background(Color.White)
        )
    }
}

/** 页面标题：衬线大字 + 一句注 */
@Composable
fun PageTitle(title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(
            title, fontSize = Ty.ptitle, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = T.ink
        )
        Spacer(Modifier.height(5.dp))
        Text(sub, fontSize = Ty.bodyS, color = T.mut, lineHeight = 21.sp)
    }
}

/** 齿轮按钮 */
@Composable
fun GearButton(onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(T.card)
            .border(1.dp, T.cline, RoundedCornerShape(12.dp))
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        GearIcon(Color(0xFF6F6A5E))
    }
}

/** 输入框：宣纸底，一行 */
@Composable
fun PaperField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 0.dp
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth()
            .then(if (minHeight > 0.dp) Modifier.heightIn(min = minHeight) else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .background(T.cardSolid)
            .border(1.dp, T.cline, RoundedCornerShape(12.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        singleLine = singleLine,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = T.ink),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(T.ac),
        decorationBox = { inner ->
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, fontSize = 14.sp, color = T.faint)
            }
            inner()
        }
    )
}

/** 墨卡里的大数字 */
@Composable
fun HNum(text: String, unit: String = "", ink: Boolean = true) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text, fontSize = Ty.hnum, fontWeight = FontWeight.Bold,
            fontFamily = T.serif, color = if (ink) T.inkBig else T.ac, lineHeight = 52.sp
        )
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(2.dp))
            Text(unit, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = if (ink) T.inkSub else T.ink)
        }
    }
}

/**
 * 底部导航胶囊的尺寸，导航本身和每页的底部留白共用这一组数，改一处两边一起动。
 * 页面留白 = 胶囊 60 + 离屏 16 + 投影外散 18 + 呼吸 16 = 110dp，再叠系统导航条。
 */
object NavSpace {
    val capsule = 60.dp
    val gap = 16.dp
    val shadow = 18.dp
    val breath = 16.dp
    val content = capsule + gap + shadow + breath
}

/**
 * 页面底部留白：任何页滚到底，最后一张卡都停在导航胶囊投影之上，
 * 系统的手势条 / 三个键（navigationBars）也算进去，edge-to-edge 下不会被压。
 */
@Composable
fun PageBottomSpace(extra: Dp = 0.dp) {
    val sys = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Spacer(Modifier.height(NavSpace.content + sys + extra))
}
