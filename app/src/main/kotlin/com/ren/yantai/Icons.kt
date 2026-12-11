package com.ren.yantai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 导航用的线图标，照 v11.27 的规格：24 网格、1.8 线宽、圆头圆角。
 * 五页共用五枚：速记（钢笔）、素材（叠纸）、打磨（星）、引文（「」框）、我的（人）。
 */
private fun stroke(color: Color) = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** 速记：一支笔 */
@Composable
fun IconPen(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.width / 24f
        val p = Path().apply {
            moveTo(4f * s, 20f * s); lineTo(5f * s, 16f * s)
            lineTo(16.5f * s, 4.5f * s)
            quadraticBezierTo(17.7f * s, 3.3f * s, 18.9f * s, 4.5f * s)
            lineTo(19.5f * s, 5.1f * s)
            quadraticBezierTo(20.7f * s, 6.3f * s, 19.5f * s, 7.5f * s)
            lineTo(8f * s, 19f * s); close()
        }
        drawPath(p, color, style = stroke(color))
        drawLine(color, androidx.compose.ui.geometry.Offset(14.5f * s, 6.5f * s),
            androidx.compose.ui.geometry.Offset(17.5f * s, 9.5f * s), 1.8f, StrokeCap.Round)
    }
}

/** 素材：三层叠纸 */
@Composable
fun IconStack(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.width / 24f
        val p = Path().apply {
            moveTo(12f * s, 3.5f * s); lineTo(21f * s, 8f * s); lineTo(12f * s, 12.5f * s)
            lineTo(3f * s, 8f * s); close()
        }
        drawPath(p, color, style = stroke(color))
        drawPath(Path().apply {
            moveTo(3.5f * s, 12.5f * s); lineTo(12f * s, 16.7f * s); lineTo(20.5f * s, 12.5f * s)
        }, color, style = stroke(color))
        drawPath(Path().apply {
            moveTo(3.5f * s, 16.5f * s); lineTo(12f * s, 20.7f * s); lineTo(20.5f * s, 16.5f * s)
        }, color, style = stroke(color))
    }
}

/** 打磨：星加一道光 */
@Composable
fun IconSpark(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.width / 24f
        val p = Path().apply {
            moveTo(11f * s, 3.5f * s); lineTo(12.7f * s, 8.3f * s); lineTo(17.5f * s, 10f * s)
            lineTo(12.7f * s, 11.7f * s); lineTo(11f * s, 16.5f * s); lineTo(9.3f * s, 11.7f * s)
            lineTo(4.5f * s, 10f * s); lineTo(9.3f * s, 8.3f * s); close()
        }
        drawPath(p, color, style = stroke(color))
        drawLine(color, androidx.compose.ui.geometry.Offset(18.5f * s, 15.5f * s),
            androidx.compose.ui.geometry.Offset(18.5f * s, 19f * s), 1.8f, StrokeCap.Round)
        drawLine(color, androidx.compose.ui.geometry.Offset(16.8f * s, 17.2f * s),
            androidx.compose.ui.geometry.Offset(20.2f * s, 17.2f * s), 1.8f, StrokeCap.Round)
    }
}

/** 引文：「」引号框加两行字 */
@Composable
fun IconQuote(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.width / 24f
        val p = Path().apply {
            moveTo(9f * s, 4.5f * s); lineTo(4.5f * s, 4.5f * s); lineTo(4.5f * s, 9f * s)
            moveTo(15f * s, 19.5f * s); lineTo(19.5f * s, 19.5f * s); lineTo(19.5f * s, 15f * s)
        }
        drawPath(p, color, style = stroke(color))
        drawLine(color, androidx.compose.ui.geometry.Offset(9f * s, 10f * s),
            androidx.compose.ui.geometry.Offset(15f * s, 10f * s), 1.8f, StrokeCap.Round)
        drawLine(color, androidx.compose.ui.geometry.Offset(9f * s, 14f * s),
            androidx.compose.ui.geometry.Offset(15f * s, 14f * s), 1.8f, StrokeCap.Round)
    }
}

/** 我的：人 */
@Composable
fun IconPerson(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.width / 24f
        drawCircle(color, radius = 3.6f * s, center = androidx.compose.ui.geometry.Offset(12f * s, 8f * s),
            style = stroke(color))
        val p = Path().apply {
            moveTo(5f * s, 20f * s)
            cubicTo(6.2f * s, 16.6f * s, 8.8f * s, 15f * s, 12f * s, 15f * s)
            cubicTo(15.2f * s, 15f * s, 17.8f * s, 16.6f * s, 19f * s, 20f * s)
        }
        drawPath(p, color, style = stroke(color))
    }
}

/** 齿轮：8 齿闭合轮廓 + 中心圆 */
@Composable
fun GearIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val cx = size.width / 2
        val cy = size.height / 2
        val outer = size.minDimension * 0.42f
        val inner = size.minDimension * 0.32f
        val teeth = 8
        val path = Path()
        for (i in 0 until teeth * 2) {
            val a = i * Math.PI.toFloat() / teeth - Math.PI.toFloat() / 2
            val r = if (i % 2 == 0) outer else inner
            val x = cx + kotlin.math.cos(a) * r
            val y = cy + kotlin.math.sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color, style = Stroke(1.7f))
        drawCircle(color, radius = size.minDimension * 0.12f,
            center = androidx.compose.ui.geometry.Offset(cx, cy), style = Stroke(1.7f))
    }
}
