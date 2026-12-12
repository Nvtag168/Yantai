package com.ren.yantai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * 动效工具。手法是从白驹那套里学来的，源码照搬，只改延迟参数：
 * 入场只动位移不动透明度（透明度相乘会让白卡在浅底上闪一下白），
 * 一次性的动画用 Animatable + LaunchedEffect，不用 animateFloatAsState。
 */

private val DropEasing = CubicBezierEasing(0.22f, 0.9f, 0.28f, 1f)

/** 逐块落下：按 index 延迟 22ms，从下方 22dp 落到位，460ms */
fun Modifier.fallingIn(index: Int): Modifier = composed {
    val y = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        delay((min(index, 8) * 16).toLong())
        y.animateTo(0f, tween(durationMillis = 340, easing = DropEasing))
    }
    graphicsLayer {
        scaleX = 1f - y.value * 0.02f
        scaleY = 1f - y.value * 0.02f
        alpha = 1f - y.value * 0.15f
    }
}

/** 按压缩放反馈 */
fun Modifier.pressClickable(
    targetScale: Float = 0.955f,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) targetScale else 1f,
        spring(stiffness = 500f, dampingRatio = 0.6f),
        label = "pressScale"
    )
    clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .graphicsLayer(scaleX = scale, scaleY = scale)
}

/** 数字从 0 滚到 target */
@Composable
fun countUp(target: Int): Int {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (target == 0) {
            anim.snapTo(0f)
            return@LaunchedEffect
        }
        anim.snapTo(0f)
        delay(60)
        anim.animateTo(
            target.toFloat(),
            tween(480, easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f))
        )
    }
    return anim.value.toInt()
}

/** 淡入（只给会反复出现的小提示用，整块内容用 fallingIn） */
fun Modifier.softIn(index: Int = 0): Modifier = composed {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 40L)
        on = true
    }
    val a by animateFloatAsState(if (on) 1f else 0f, tween(320, easing = FastOutSlowInEasing), label = "softA")
    graphicsLayer { alpha = a }
}

private suspend fun delay(ms: Long) = kotlinx.coroutines.delay(ms)
