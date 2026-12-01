package app.nexfoundry.turntable

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Purple = Color(0xFFA56BFF)
private val PurpleDeep = Color(0xFF6E46EB)
private val Ink = Color(0xFF0B0914)
private val Light = Color(0xFFEEEEFA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Viewer() }
    }
}

@Composable
fun Viewer() {
    val ctx = LocalContext.current
    var store by remember { mutableStateOf<FrameStore?>(null) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf<Bitmap?>(null) }
    var fullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { store = withContext(Dispatchers.IO) { FrameStore.fromAssets(ctx) } }
    val frame = AngleMap.frameAt(yaw)
    // Show the nearest loaded frame at once, then swap in the exact one when it has decoded.
    LaunchedEffect(store, frame) {
        val s = store ?: return@LaunchedEffect
        s.nearestCached(frame)?.let { shown = it }
        shown = withContext(Dispatchers.IO) {
            val b = s.load(frame)
            s.load((frame + 1) % 72); s.load((frame + 71) % 72)
            b
        }
    }
    val wrapped = ((yaw + 180f) % 360f + 360f) % 360f - 180f
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxSize().background(Ink).systemBarsPadding().padding(16.dp)) {
        Box(
            Modifier.fillMaxSize()
                .drawBehind { glow(shape = 28.dp.toPx()) }
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0x42B9A0FF), Color(0x1AA58CFF), Color(0x14A58CFF))))
                .border(1.5.dp, Purple, shape)
        ) {
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                detectHorizontalDragGestures { _, dx -> yaw += dx * 300f / size.width }
            }) {
                val ey = size.height - (if (fullscreen) 60.dp.toPx() else 185.dp.toPx())
                platform(ey)
                shown?.let { bmp ->
                    val top = 70.dp.toPx()
                    val h = (ey + 38.dp.toPx() - top).toInt()
                    val w = (bmp.width.toFloat() / bmp.height * h).toInt()
                    drawImage(bmp.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2).toInt(), top.toInt()), dstSize = IntSize(w, h))
                }
            }
            if (!fullscreen) {
                Pill(front = wrapped.toInt() == 0, label = if (wrapped.toInt() == 0) "Front" else "%+d°".format(wrapped.toInt()),
                    modifier = Modifier.align(Alignment.TopStart).padding(22.dp))
                GlassPanel(Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(100.dp)) {
                    GlowSlider((wrapped + 180f) / 360f) { yaw = it * 360f - 180f }
                }
            }
            GlassButton(Modifier.align(Alignment.TopEnd).padding(22.dp).size(54.dp).clickable { fullscreen = !fullscreen }) {
                Canvas(Modifier.fillMaxSize()) {
                    val a = 13.dp.toPx(); val t = 7.dp.toPx(); val c = size.center; val sw = 2.dp.toPx()
                    for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
                        val corner = Offset(c.x + sx * a, c.y + sy * a)
                        drawLine(Light, corner, Offset(corner.x, corner.y - sy * t), sw, StrokeCap.Round)
                        drawLine(Light, corner, Offset(corner.x - sx * t, corner.y), sw, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

/** Soft purple glow outside the card edge, built from fading strokes (works on every Android version). */
private fun DrawScope.glow(shape: Float) {
    for (i in 1..8) {
        drawRoundRect(Purple.copy(alpha = 0.16f / i), cornerRadius = CornerRadius(shape + i * 2f),
            topLeft = Offset(-i * 2.5f, -i * 2.5f), size = Size(size.width + i * 5f, size.height + i * 5f),
            style = Stroke(width = (2 + i * 3).toFloat()))
    }
}

private fun DrawScope.platform(cy: Float) {
    val rx = 190.dp.toPx(); val ry = 30.dp.toPx(); val cx = size.width / 2
    drawOval(Brush.radialGradient(listOf(Purple.copy(alpha = 0.32f), Color.Transparent), Offset(cx, cy), rx),
        Offset(cx - rx * 1.15f, cy - ry * 1.5f), Size(rx * 2.3f, ry * 3f))
    for (i in 1..4) drawOval(Purple.copy(alpha = 0.22f / i), Offset(cx - rx - i * 2f, cy - ry - i * 2f),
        Size(rx * 2 + i * 4f, ry * 2 + i * 4f), style = Stroke((2 + i * 2).toFloat()))
    drawOval(Color(0xFFCDA6FF), Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), style = Stroke(1.5.dp.toPx()))
}

@Composable
private fun GlassButton(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val s = RoundedCornerShape(14.dp)
    Box(modifier.clip(s).background(Brush.verticalGradient(listOf(Color(0x40C8B4FF), Color(0x1EC8B4FF))))
        .border(1.dp, Color(0x6EC8AAFF), s), content = content)
}

@Composable
private fun GlassPanel(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val s = RoundedCornerShape(24.dp)
    Box(modifier.clip(s).background(Brush.verticalGradient(listOf(Color(0x29BEA0FF), Color(0x14BEA0FF))))
        .border(1.dp, Color(0x46BE96FF), s), contentAlignment = Alignment.Center, content = content)
}

@Composable
private fun Pill(front: Boolean, label: String, modifier: Modifier) {
    val s = RoundedCornerShape(27.dp)
    Row(modifier.height(54.dp).clip(s).background(Brush.verticalGradient(listOf(Color(0x40C8B4FF), Color(0x1EC8B4FF))))
        .border(1.dp, Color(0x6EC8AAFF), s).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(28.dp)) {
            val c = size.center; val r = 12.dp.toPx(); val sw = 2.dp.toPx()
            if (front) { // cube outline
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x, c.y - r); lineTo(c.x + r, c.y - r * .45f); lineTo(c.x + r, c.y + r * .6f)
                    lineTo(c.x, c.y + r * 1.15f); lineTo(c.x - r, c.y + r * .6f); lineTo(c.x - r, c.y - r * .45f); close()
                }
                drawPath(p, Light, style = Stroke(sw))
                drawLine(Light, c, Offset(c.x, c.y + r * 1.15f), sw); drawLine(Light, c, Offset(c.x - r, c.y - r * .45f), sw)
                drawLine(Light, c, Offset(c.x + r, c.y - r * .45f), sw)
            } else {
                drawArc(Light, 40f, 290f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(label, color = Light, fontSize = 20.sp)
    }
}

/** Dim track, purple gradient fill, glowing thumb. value is 0..1. */
@Composable
private fun GlowSlider(value: Float, onChange: (Float) -> Unit) {
    Canvas(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 22.dp).pointerInput(Unit) {
        detectDragGestures(onDragStart = { onChange((it.x / size.width).coerceIn(0f, 1f)) }) { ch, _ ->
            onChange((ch.position.x / size.width).coerceIn(0f, 1f))
        }
    }) {
        val cy = size.height / 2; val tx = size.width * value.coerceIn(0f, 1f); val th = 10.dp.toPx()
        drawRoundRect(Color(0xFF463E5C), Offset(0f, cy - th / 2), Size(size.width, th), CornerRadius(th / 2))
        drawRoundRect(Brush.horizontalGradient(listOf(PurpleDeep, Purple), 0f, maxOf(tx, 1f)), Offset(0f, cy - th / 2),
            Size(tx, th), CornerRadius(th / 2))
        drawCircle(Brush.radialGradient(listOf(Purple.copy(alpha = 0.65f), Color.Transparent), Offset(tx, cy), 24.dp.toPx()), 24.dp.toPx(), Offset(tx, cy))
        drawCircle(Color(0xFFF5F0FF), 15.dp.toPx(), Offset(tx, cy))
        drawCircle(Purple, 15.dp.toPx(), Offset(tx, cy), style = Stroke(3.dp.toPx()))
    }
}
