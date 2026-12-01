package app.nexfoundry.turntable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Purple = Color(0xFFA56BFF)
val PurpleDeep = Color(0xFF6E46EB)

enum class Ic { Play, Pause, Sun, Export, More, Full, FullExit, Cube, Rotate, Prev, Next }

fun chromeInk(light: Boolean) = if (light) Color(0xFF2A2340) else Color(0xFFE6E0F5)

@Composable
fun GIcon(ic: Ic, tint: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) { drawIc(ic, tint) }
}

@Composable
fun GlassButton(ic: Ic, light: Boolean, active: Boolean = false, onClick: () -> Unit) {
    val bg = if (active) Purple.copy(alpha = 0.35f) else if (light) Color(0xCCFFFFFF) else Color(0x1FFFFFFF)
    val br = if (active) Purple else if (light) Color(0x33000000) else Color(0x24FFFFFF)
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(bg).border(1.dp, br, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { GIcon(ic, chromeInk(light)) }
}

private fun DrawScope.poly(c: Color, u: Float, close: Boolean, vararg p: Float) {
    val path = Path()
    var i = 0
    while (i < p.size) {
        if (i == 0) path.moveTo(p[i] * u, p[i + 1] * u) else path.lineTo(p[i] * u, p[i + 1] * u)
        i += 2
    }
    if (close) path.close()
    drawPath(path, c, style = Stroke(width = 2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun DrawScope.drawIc(ic: Ic, c: Color) {
    val u = size.minDimension / 24f
    val ctr = Offset(12f * u, 12f * u)
    when (ic) {
        Ic.Play -> {
            val p = Path(); p.moveTo(8f * u, 5f * u); p.lineTo(19f * u, 12f * u); p.lineTo(8f * u, 19f * u); p.close()
            drawPath(p, c)
        }
        Ic.Pause -> {
            drawRoundRect(c, Offset(6f * u, 5f * u), Size(4f * u, 14f * u), CornerRadius(u))
            drawRoundRect(c, Offset(14f * u, 5f * u), Size(4f * u, 14f * u), CornerRadius(u))
        }
        Ic.Sun -> {
            drawCircle(c, 4f * u, ctr, style = Stroke(width = 2f * u))
            for (k in 0 until 8) {
                val a = k * PI / 4
                val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
                drawLine(c, Offset(ctr.x + 7f * u * ca, ctr.y + 7f * u * sa), Offset(ctr.x + 10f * u * ca, ctr.y + 10f * u * sa), 2f * u, StrokeCap.Round)
            }
        }
        Ic.Export -> {
            poly(c, u, false, 12f, 15f, 12f, 4f)
            poly(c, u, false, 8f, 8f, 12f, 4f, 16f, 8f)
            poly(c, u, false, 5f, 13f, 5f, 19f, 19f, 19f, 19f, 13f)
        }
        Ic.More -> for (y in listOf(5f, 12f, 19f)) drawCircle(c, 1.9f * u, Offset(12f * u, y * u))
        Ic.Full -> {
            poly(c, u, false, 4f, 9f, 4f, 4f, 9f, 4f)
            poly(c, u, false, 15f, 4f, 20f, 4f, 20f, 9f)
            poly(c, u, false, 20f, 15f, 20f, 20f, 15f, 20f)
            poly(c, u, false, 9f, 20f, 4f, 20f, 4f, 15f)
        }
        Ic.FullExit -> {
            poly(c, u, false, 9f, 4f, 9f, 9f, 4f, 9f)
            poly(c, u, false, 15f, 4f, 15f, 9f, 20f, 9f)
            poly(c, u, false, 20f, 15f, 15f, 15f, 15f, 20f)
            poly(c, u, false, 4f, 15f, 9f, 15f, 9f, 20f)
        }
        Ic.Cube -> {
            poly(c, u, true, 12f, 3f, 20f, 7.5f, 20f, 16.5f, 12f, 21f, 4f, 16.5f, 4f, 7.5f)
            poly(c, u, false, 4f, 7.5f, 12f, 12f, 20f, 7.5f)
            poly(c, u, false, 12f, 12f, 12f, 21f)
        }
        Ic.Rotate -> {
            drawArc(c, -60f, 270f, false, Offset(4f * u, 4f * u), Size(16f * u, 16f * u), style = Stroke(width = 2f * u, cap = StrokeCap.Round))
            poly(c, u, false, 4.5f, 3.5f, 4.8f, 8.2f, 9.5f, 8f)
        }
        Ic.Prev -> poly(c, u, false, 15f, 5f, 8f, 12f, 15f, 19f)
        Ic.Next -> poly(c, u, false, 9f, 5f, 16f, 12f, 9f, 19f)
    }
}
