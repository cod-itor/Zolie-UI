package com.zolie.app.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Sun = Color(0xFFFFB938)
private val SunLight = Color(0xFFFFDE7A)
private val MoonLight = Color(0xFFF4EBC9)
private val CloudTop = Color(0xFFFFFFFF)
private val CloudBottom = Color(0xFFC9D4EA)
private val StormTop = Color(0xFFB9C3DA)
private val StormBottom = Color(0xFF8291B4)
private val Drop = Color(0xFF6CB8FF)
private val Bolt = Color(0xFFFFC53D)

/** Small drawn weather pictures; decorative, so the text beside them carries the meaning. */
@Composable
fun WeatherIcon(look: WeatherLook, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        when (look.kind) {
            WeatherKind.CLEAR -> skyBody(look.night, Offset(0.5f, 0.5f), 0.25f)
            WeatherKind.FAIR -> {
                skyBody(look.night, Offset(0.45f, 0.42f), 0.23f)
                cloud(Offset(0.42f, 0.52f), 0.5f, CloudTop, CloudBottom)
            }
            WeatherKind.PARTLY_CLOUDY -> {
                skyBody(look.night, Offset(0.36f, 0.34f), 0.19f)
                cloud(Offset(0.2f, 0.36f), 0.74f, CloudTop, CloudBottom)
            }
            WeatherKind.CLOUDY -> {
                cloud(Offset(0.32f, 0.16f), 0.6f, StormTop, StormBottom)
                cloud(Offset(0.08f, 0.32f), 0.8f, CloudTop, CloudBottom)
            }
            WeatherKind.FOG -> {
                cloud(Offset(0.12f, 0.08f), 0.76f, CloudTop, CloudBottom)
                repeat(3) { row ->
                    val y = 0.66f + row * 0.12f
                    line(Offset(0.16f + row * 0.05f, y), Offset(0.84f - row * 0.05f, y), CloudBottom, 0.055f)
                }
            }
            WeatherKind.LIGHT_RAIN -> rain(drops = 2, dark = false)
            WeatherKind.RAIN -> rain(drops = 3, dark = false)
            WeatherKind.HEAVY_RAIN -> rain(drops = 4, dark = true)
            WeatherKind.THUNDER -> {
                rain(drops = 2, dark = true, spread = 0.46f)
                val bolt = Path().apply {
                    moveTo(0.55f, 0.52f); lineTo(0.4f, 0.76f); lineTo(0.51f, 0.76f)
                    lineTo(0.45f, 0.97f); lineTo(0.65f, 0.68f); lineTo(0.53f, 0.68f); lineTo(0.62f, 0.52f); close()
                }.scaled(this.size)
                drawPath(bolt, Bolt)
            }
            WeatherKind.SNOW -> {
                cloud(Offset(0.1f, 0.1f), 0.8f, CloudTop, CloudBottom)
                listOf(0.28f, 0.5f, 0.72f).forEachIndexed { index, x ->
                    drawCircle(CloudBottom, 0.045f * side, at(x, if (index == 1) 0.9f else 0.78f))
                }
            }
        }
    }
}

private val DrawScope.side: Float get() = size.minDimension
private fun DrawScope.at(x: Float, y: Float) = Offset(x * side, y * side)

private fun Path.scaled(size: Size): Path {
    val matrix = androidx.compose.ui.graphics.Matrix().apply { scale(size.minDimension, size.minDimension) }
    transform(matrix)
    return this
}

private fun DrawScope.line(from: Offset, to: Offset, color: Color, width: Float) =
    drawLine(color, at(from.x, from.y), at(to.x, to.y), width * side, StrokeCap.Round)

private fun DrawScope.skyBody(night: Boolean, center: Offset, radius: Float) {
    val middle = at(center.x, center.y)
    if (night) {
        val r = radius * side * 1.15f
        val full = Path().apply { addOval(androidx.compose.ui.geometry.Rect(middle, r)) }
        val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(middle + Offset(r * 0.5f, -r * 0.35f), r * 0.86f)) }
        drawPath(Path.combine(PathOperation.Difference, full, bite), MoonLight)
        return
    }
    repeat(8) { ray ->
        val angle = ray * PI.toFloat() / 4f
        val direction = Offset(cos(angle), sin(angle))
        drawLine(
            Sun,
            middle + direction * (radius * 1.35f * side),
            middle + direction * (radius * 1.75f * side),
            0.05f * side,
            StrokeCap.Round
        )
    }
    drawCircle(Brush.verticalGradient(listOf(SunLight, Sun), middle.y - radius * side, middle.y + radius * side), radius * side, middle)
}

/** A cloud whose box starts at [origin] and is [width] wide, in fractions of the icon. */
private fun DrawScope.cloud(origin: Offset, width: Float, top: Color, bottom: Color) {
    val height = width * 0.62f
    fun x(value: Float) = (origin.x + value * width) * side
    fun y(value: Float) = (origin.y + value * height) * side
    val path = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(x(0f), y(0.42f), x(0.36f), y(1f)))
        addOval(androidx.compose.ui.geometry.Rect(x(0.18f), y(0f), x(0.7f), y(0.84f)))
        addOval(androidx.compose.ui.geometry.Rect(x(0.56f), y(0.28f), x(1f), y(1f)))
        addRect(androidx.compose.ui.geometry.Rect(x(0.18f), y(0.55f), x(0.78f), y(1f)))
    }
    drawPath(path, Brush.verticalGradient(listOf(top, bottom), y(0f), y(1f)))
}

private fun DrawScope.rain(drops: Int, dark: Boolean, spread: Float = 0.42f) {
    cloud(Offset(0.1f, 0.1f), 0.8f, if (dark) StormTop else CloudTop, if (dark) StormBottom else CloudBottom)
    repeat(drops) { index ->
        val x = if (drops == 1) 0.5f else 0.5f - spread / 2 + spread * index / (drops - 1) + 0.03f
        val y = if (index % 2 == 0) 0.7f else 0.76f
        line(Offset(x, y), Offset(x - 0.05f, y + 0.13f), Drop, 0.055f)
    }
}

/** The moon as it looks on a lunar day: dark at ០, full at ១៥កើត. */
@Composable
fun MoonPhase(dayIndex: Int, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val radius = side / 2
        drawCircle(Color(0xFF2B2647), radius)
        val age = ((dayIndex + 1) / 29.53f).coerceIn(0f, 1f)
        val light = cos(age * 2 * PI.toFloat())
        val waxing = age <= 0.5f
        val bounds = androidx.compose.ui.geometry.Rect(center, radius)
        // Half a disc on the lit side, plus or minus the ellipse between light and shade.
        val half = Path().apply { addArc(bounds, if (waxing) -90f else 90f, 180f) }
        val width = abs(light) * radius
        val ellipse = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(center.x - width, 0f, center.x + width, side))
        }
        val lit = Path.combine(if (light > 0) PathOperation.Difference else PathOperation.Union, half, ellipse)
        drawPath(lit, Brush.linearGradient(listOf(Color(0xFFFFF6D8), Color(0xFFF2D98E))))
    }
}
