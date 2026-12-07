package com.kanishk.skye

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

private class P(val a: Float, val b: Float, val c: Float, val k: Int)
private const val TAU = 6.2831855f

fun skyColors(k: Kind, day: Boolean, dusk: Boolean): Pair<Color, Color> = when {
    dusk -> Color(0xFF5B4B8A) to Color(0xFFFF9A6B)
    !day -> when (k) {
        Kind.CLEAR, Kind.PARTLY -> Color(0xFF0B1026) to Color(0xFF1F2F5E)
        Kind.STORM -> Color(0xFF12161D) to Color(0xFF2A3340)
        Kind.RAIN, Kind.DRIZZLE -> Color(0xFF161D27) to Color(0xFF2C3947)
        Kind.SNOW -> Color(0xFF26324A) to Color(0xFF4B5C7A)
        else -> Color(0xFF1A2233) to Color(0xFF34405A)
    }
    else -> when (k) {
        Kind.CLEAR -> Color(0xFF2E86DE) to Color(0xFF8EC5FC)
        Kind.PARTLY -> Color(0xFF4A90D9) to Color(0xFFA9CCEB)
        Kind.CLOUDY -> Color(0xFF5C7189) to Color(0xFF9FB1C4)
        Kind.FOG -> Color(0xFF8A97A3) to Color(0xFFC2CBD3)
        Kind.DRIZZLE, Kind.RAIN -> Color(0xFF3A4A5C) to Color(0xFF6B7F92)
        Kind.SNOW -> Color(0xFF7F95AD) to Color(0xFFC9D6E3)
        Kind.STORM -> Color(0xFF232B38) to Color(0xFF4A5568)
    }
}

private fun cloudColor(k: Kind, day: Boolean): Color = if (day) when (k) {
    Kind.PARTLY -> Color(0xFFFFFFFF); Kind.CLOUDY -> Color(0xFFE3E9EF); Kind.RAIN, Kind.DRIZZLE -> Color(0xFFAEB9C5)
    Kind.STORM -> Color(0xFF6A7482); Kind.SNOW -> Color(0xFFDCE3EB); else -> Color(0xFFD5DAE0)
} else if (k == Kind.STORM) Color(0xFF3A4252) else Color(0xFF55627F)

private fun DrawScope.drawCloud(x: Float, y: Float, cw: Float, c: Color) {
    val u = cw / 100f
    drawRoundRect(c, Offset(x, y + 30 * u), Size(100 * u, 30 * u), CornerRadius(15 * u))
    drawCircle(c, 22 * u, Offset(x + 30 * u, y + 32 * u))
    drawCircle(c, 28 * u, Offset(x + 55 * u, y + 24 * u))
    drawCircle(c, 17 * u, Offset(x + 80 * u, y + 38 * u))
}

fun DrawScope.drawMoon(c: Offset, r: Float, p: Double, glow: Boolean) {
    val dark = Color(0xFF2B3552); val lit = Color(0xFFF4F1DE)
    if (glow) drawCircle(Color.White.copy(alpha = 0.10f), r * 1.8f, c)
    drawCircle(dark, r, c)
    val rect = androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)
    val half = Path().apply { if (p < 0.5) arcTo(rect, -90f, 180f, true) else arcTo(rect, 90f, 180f, true); close() }
    drawPath(half, lit)
    val k = cos(2 * PI * p).toFloat(); val ew = r * abs(k)
    drawOval(if (k > 0) dark else lit, Offset(c.x - ew, c.y - r), Size(2 * ew, 2 * r))
}

@Composable
fun MoonView(p: Double, modifier: Modifier) { Canvas(modifier) { drawMoon(center, size.minDimension / 2f * 0.92f, p, false) } }

@Composable
fun SkyScene(kind: Kind, isDay: Boolean, dusk: Boolean, moon: Double, modifier: Modifier) {
    val inf = rememberInfiniteTransition(label = "sky")
    val fast by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "f")
    val mid by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "m")
    val slow by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(90000, easing = LinearEasing)), label = "s")
    val ps = remember { val r = Random(42); List(100) { P(r.nextFloat(), r.nextFloat(), r.nextFloat(), 2 + r.nextInt(2)) } }
    val (c1, c2) = skyColors(kind, isDay, dusk)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(c1, c2)))
        val clearish = kind == Kind.CLEAR || kind == Kind.PARTLY
        if (!isDay && clearish) for (i in 0 until 45) {
            val p = ps[i]
            val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(TAU * (fast * p.k + p.a)))
            drawCircle(Color.White.copy(alpha = a), (0.6f + 1.2f * p.c).dp.toPx(), Offset(p.a * w, p.b * h * 0.55f))
        }
        if (isDay && clearish && !dusk) {
            val c = Offset(w * 0.75f, h * 0.2f); val r = w * 0.075f
            val pulse = 1f + 0.06f * sin(TAU * fast)
            drawCircle(Brush.radialGradient(listOf(Color(0x66FFE082), Color.Transparent), center = c, radius = r * 4.2f * pulse), r * 4.2f * pulse, c)
            rotate(slow * 360f, c) {
                for (i in 0 until 12) {
                    val ang = Math.toRadians(i * 30.0); val dx = cos(ang).toFloat(); val dy = sin(ang).toFloat()
                    val len = if (i % 2 == 0) r * 0.9f else r * 0.55f
                    drawLine(Color(0xFFFFE082), Offset(c.x + dx * r * 1.35f, c.y + dy * r * 1.35f), Offset(c.x + dx * (r * 1.35f + len), c.y + dy * (r * 1.35f + len)), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            drawCircle(Color(0xFFFFD54F), r, c)
        }
        if (!isDay && clearish) drawMoon(Offset(w * 0.75f, h * 0.2f), w * 0.06f, moon, true)
        val n = when (kind) { Kind.CLEAR -> 0; Kind.PARTLY -> 3; Kind.FOG -> 2; Kind.DRIZZLE, Kind.SNOW -> 5; else -> 6 }
        val cc = cloudColor(kind, isDay)
        for (i in 0 until n) {
            val p = ps[i + 50]; val cw = w * (0.5f + 0.4f * p.c)
            drawCloud(((slow * 2 + p.a) % 1f) * (w + cw) - cw, h * (0.04f + 0.38f * p.b), cw, cc)
        }
        if (kind == Kind.FOG) for (i in 0 until 4) {
            val x = sin(TAU * (slow * 3 + i * 0.25f)) * w * 0.1f
            drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(x - w * 0.1f, h * (0.3f + 0.13f * i)), Size(w * 1.2f, h * 0.09f), CornerRadius(h * 0.05f))
        }
        if (kind == Kind.RAIN || kind == Kind.DRIZZLE || kind == Kind.STORM) {
            val cnt = when (kind) { Kind.STORM -> 90; Kind.RAIN -> 65; else -> 30 }
            for (i in 0 until cnt) {
                val p = ps[i]; val y = ((fast * p.k + p.b) % 1f) * h
                val x = p.a * (w + 0.12f * h) - 0.12f * h + y * 0.12f
                drawLine(Color.White.copy(alpha = 0.3f + 0.3f * p.c), Offset(x, y), Offset(x - 3.dp.toPx(), y + (10 + 10 * p.c).dp.toPx()), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        if (kind == Kind.SNOW) for (i in 0 until 55) {
            val p = ps[i]; val y = ((mid + p.b) % 1f) * h
            val x = p.a * w + sin(TAU * (mid * p.k + p.c)) * 16.dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.85f), (1.5f + 2.5f * p.c).dp.toPx(), Offset(x, y))
        }
        if (kind == Kind.STORM) {
            val a = if (fast in 0.80f..0.84f) 0.45f else if (fast in 0.88f..0.90f) 0.25f else 0f
            if (a > 0f) {
                drawRect(Color.White.copy(alpha = a))
                val bolt = Path().apply { moveTo(w * 0.62f, 0f); lineTo(w * 0.55f, h * 0.22f); lineTo(w * 0.62f, h * 0.22f); lineTo(w * 0.5f, h * 0.5f) }
                drawPath(bolt, Color(0xFFFFF59D), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
fun Mascot(kind: Kind, tempC: Double, aqi: Int?, isDay: Boolean, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "mascot")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t")
    val rain = kind == Kind.RAIN || kind == Kind.DRIZZLE || kind == Kind.STORM
    val cold = tempC < 14 || kind == Kind.SNOW
    val hot = tempC >= 32 && isDay && !rain
    val mask = (aqi ?: 0) > 150
    val coat = if (rain) Color(0xFFFFC107) else if (cold) Color(0xFF3F7CD6) else if (hot) Color(0xFFFF8A3D) else Color(0xFF26A69A)
    Canvas(modifier) {
        val sc = minOf(size.width / 110f, size.height / 160f)
        val ox = (size.width - 110f * sc) / 2f
        val bob = sin(TAU * t) * 2f
        fun o(x: Float, y: Float) = Offset(ox + x * sc, (y + bob) * sc)
        fun sz(w: Float, h: Float) = Size(w * sc, h * sc)
        val skin = Color(0xFFF2C29B); val dark = Color(0xFF2D2A32); val red = Color(0xFFE53935)
        drawRoundRect(Color(0xFF3B4252), o(31f, 116f), sz(10f, 36f), CornerRadius(4f * sc))
        drawRoundRect(Color(0xFF3B4252), o(49f, 116f), sz(10f, 36f), CornerRadius(4f * sc))
        drawOval(dark, o(28f, 148f), sz(16f, 8f)); drawOval(dark, o(48f, 148f), sz(16f, 8f))
        drawRoundRect(coat, o(14f, 72f), sz(11f, 38f), CornerRadius(5f * sc))
        drawCircle(skin, 5f * sc, o(19.5f, 112f))
        drawRoundRect(coat, o(25f, 68f), sz(40f, 52f), CornerRadius(12f * sc))
        drawLine(coat, o(63f, 78f), o(73f, 70f), strokeWidth = 9f * sc, cap = StrokeCap.Round)
        drawCircle(skin, 4.5f * sc, o(73f, 68f))
        if (rain) {
            drawLine(dark, o(73f, 34f), o(73f, 68f), strokeWidth = 2.5f * sc)
            drawArc(Color(0xFFE91E63), 180f, 180f, true, o(43f, 4f), sz(60f, 60f))
        }
        drawCircle(skin, 17f * sc, o(45f, 52f))
        drawArc(Color(0xFF4E342E), 180f, 180f, true, o(28f, 35f), sz(34f, 34f))
        if (cold && tempC < 12) { drawArc(red, 180f, 180f, true, o(27f, 31f), sz(36f, 36f)); drawCircle(Color.White, 5f * sc, o(45f, 31f)) }
        if (hot) {
            drawArc(red, 180f, 180f, true, o(27f, 33f), sz(36f, 36f))
            drawRoundRect(Color(0xFFB71C1C), o(40f, 48f), sz(28f, 4f), CornerRadius(2f * sc))
            drawRoundRect(dark, o(34f, 52f), sz(10f, 7f), CornerRadius(2f * sc)); drawRoundRect(dark, o(46f, 52f), sz(10f, 7f), CornerRadius(2f * sc))
        } else {
            drawCircle(dark, 2f * sc, o(39f, 53f)); drawCircle(dark, 2f * sc, o(51f, 53f))
        }
        if (mask) drawRoundRect(Color(0xFFE3F2FD), o(34f, 56f), sz(22f, 11f), CornerRadius(4f * sc))
        else drawArc(dark, 20f, 140f, false, o(39f, 55f), sz(12f, 8f), style = Stroke(1.8f * sc, cap = StrokeCap.Round))
        if (cold || kind == Kind.FOG) {
            drawRoundRect(red, o(30f, 66f), sz(30f, 8f), CornerRadius(4f * sc))
            drawRoundRect(red, o(50f, 70f), sz(7f, 18f), CornerRadius(3f * sc))
        }
    }
}
