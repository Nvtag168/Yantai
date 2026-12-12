package com.ren.yantai

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 砚台 · 设计令牌（照 器物 v11.27）
 *
 * 三色规矩：一枚主色（靛蓝）+ 一层墨 + 一张米纸。除此之外不出现第四种颜色，
 * 朱红只给印章。卡片不是纯白，是同一张宣纸提亮一档，所以像两张同款纸叠在一起。
 */
object T {
    // 宣纸：屏底与卡只差明度，不差材质
    val paper = Color(0xFFE3D9BF)
    val paperTop = Color(0xFFEBE3CC)
    val card = Color(0xFFF5EEDB)      // rgba(253,249,238,.78)
    val cardSolid = Color(0xFFFDF9EE)
    val cline = Color(0xFFCEC0A0)
    val navbg = Color(0xFFF4EDD9)

    // 墨与字
    val ink = Color(0xFF1C1915)
    val ink2 = Color(0xFF3E3B35)
    val mut = Color(0xFF6B655B)
    val faint = Color(0xFF8A8274)
    val line = Color(0xFFE4DFD3)
    val rowLine = Color(0x17221E18)   // rgba(34,30,24,.09)

    // 主色：靛蓝
    val ac = Color(0xFF2F4B9E)
    val tint = Color(0xFFE4E8F4)

    // 朱印：全屏唯一的一点朱红
    val seal = Color(0xFFB3342B)
    val sealText = Color(0xFFF6EEE0)

    // 墨卡：蓝墨（纸偏冷），字分三层
    val inkc = Color(0xFF232630)
    val inkBig = Color(0xFFF8F2E3)
    val inkSub = Color(0xFFC4B7A2)
    val inkMute = Color(0xFFA2947F)
    val acc = Color(0xFFB3C3E4)       // 墨卡里的小东西才用主色淡版
    val inkRow = Color(0x21F3E8D6)

    // 纸条
    val stripBg = Color(0xFFFFFDF6)
    val stripLine = Color(0xFFE9E2D0)
    val tape = Color(0x57CEB58C)

    val rCard = 20.dp
    val rIn = 16.dp
    val rBtn = 14.dp
    val rChip = 999.dp

    val serif = FontFamily.Serif
    val sans = FontFamily.Default
}

object Ty {
    val ptitle = 27.sp
    val h3 = 16.5.sp
    val hnum = 52.sp
    val body = 13.sp
    val bodyS = 12.5.sp
    val note = 11.sp
    val tiny = 10.5.sp
    val btn = 14.5.sp
}
