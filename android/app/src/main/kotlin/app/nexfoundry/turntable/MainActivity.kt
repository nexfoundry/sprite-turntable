package app.nexfoundry.turntable

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private lateinit var s: VState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = VState(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            AppTheme {
                val light = s.isLight && s.screen == "main"
                SideEffect {
                    val c = WindowInsetsControllerCompat(window, window.decorView)
                    c.isAppearanceLightStatusBars = light
                    c.isAppearanceLightNavigationBars = light
                }
                LaunchedEffect(Unit) {
                    snapshotFlow { s.fullscreen && s.screen == "main" }.collect { full ->
                        val c = WindowInsetsControllerCompat(window, window.decorView)
                        if (full) {
                            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            c.hide(WindowInsetsCompat.Type.systemBars())
                        } else c.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
                when (s.screen) {
                    "angles" -> { BackHandler { s.screen = "main" }; AngleEditor(s) { s.screen = "main" } }
                    "about" -> { BackHandler { s.screen = "main" }; AboutScreen { s.screen = "main" } }
                    else -> Viewer(s)
                }
            }
        }
    }
}

private fun geomOf(size: Size, d: Float, full: Boolean, bottomInset: Float): RingGeom {
    val bottomPad = bottomInset + (if (full) 26f else 104f) * d
    val rx = size.width * 0.40f
    val ry = rx * 0.28f
    return RingGeom(size.width / 2f, size.height - bottomPad - ry * 0.9f, rx, ry)
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
fun Viewer(s: VState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current.density
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density).toFloat()
    val botInset = WindowInsets.navigationBars.getBottom(density).toFloat()
    val topInsetS by rememberUpdatedState(topInset)
    val botInsetS by rememberUpdatedState(botInset)
    val light = s.isLight
    val ink = chromeInk(light)
    val flingHolder = remember { arrayOfNulls<Job>(1) }

    // (Re)load the frame source.
    LaunchedEffect(s.sourceId, s.loadTick) {
        val old = s.store
        val ns = withContext(Dispatchers.IO) {
            val useImported = s.sourceId == "imported" && Sources.imported(ctx) != null
            val src = if (useImported) Sources.imported(ctx)!! else Sources.default(ctx)
            FrameStore(src) { s.version++ }
        }
        s.store = ns
        if (ns.source.id != s.sourceId) s.useSource(ns.source.id)
        old?.close()
    }
    DisposableEffect(Unit) { onDispose { s.store?.close() } }

    // Prefetch around the current frame, in the direction of motion.
    LaunchedEffect(Unit) {
        var last = 0
        snapshotFlow { Pair(s.store, AngleMap.frameAt(s.yaw, s.map)) }.collect { (st, f) ->
            if (st != null) {
                var dd = Math.floorMod(f - last + 36, 72) - 36
                val dir = if (dd == 0) 1 else if (dd > 0) 1 else -1
                st.request(f, dir)
            }
            last = f
        }
    }

    // Auto-rotate.
    LaunchedEffect(s.auto) {
        if (s.auto) {
            var last = 0L
            while (true) {
                androidx.compose.runtime.withFrameNanos { t ->
                    if (last != 0L) s.yaw += (t - last) / 1e9f * 30f
                    last = t
                }
            }
        }
    }

    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { runImport(ctx, s) { Sources.importFolder(ctx, uri) } }
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { runImport(ctx, s) { Sources.importZip(ctx, uri) } }
    }

    val checker = remember(d) { checkerBrush((12 * d).roundToInt().coerceAtLeast(4)) }
    val hudAlpha: () -> Float = {
        if (s.portrait) { val r = ((1.70f - s.zoom) / 0.55f).coerceIn(0f, 1f); r * r * (3f - 2f * r) } else 1f
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    s.auto = false
                    flingHolder[0]?.cancel()
                    val g = geomOf(size.toSize(), d, s.fullscreen, botInsetS)
                    val onRing = Ring.hit(down.position.x, down.position.y, g, 44f * d)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var multi = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            multi = true
                            val z = ev.calculateZoom()
                            if (z != 1f) s.zoom = (s.zoom * z).coerceIn(1f, s.zMax)
                            ev.changes.forEach { it.consume() }
                            continue
                        }
                        if (multi) continue
                        val c = pressed[0]
                        if (onRing) {
                            val a = Ring.wrappedFromPoint(c.position.x, c.position.y, g)
                            val b = Ring.wrappedFromPoint(c.previousPosition.x, c.previousPosition.y, g)
                            s.yaw += wrap180(a - b)
                        } else {
                            tracker.addPosition(c.uptimeMillis, c.position)
                            s.yaw += c.positionChange().x * 300f / size.width
                        }
                        c.consume()
                    }
                    if (!onRing && !multi) {
                        val vx = tracker.calculateVelocity().x * 300f / size.width
                        if (abs(vx) > 40f) {
                            flingHolder[0] = scope.launch {
                                var prev = 0f
                                Animatable(0f).animateDecay(vx, exponentialDecay(frictionMultiplier = 1.4f)) {
                                    s.yaw += value - prev; prev = value
                                }
                            }
                        }
                    }
                }
            }
        ) {
            val g = geomOf(size, d, s.fullscreen, botInsetS)
            when (s.backdrop) {
                0 -> drawRect(Color(0xFF07060C))
                1 -> drawRect(Color(0xFFF2F1EC))
                2 -> drawRect(Color(0xFF7E7E7E))
                else -> drawRect(checker)
            }
            @Suppress("UNUSED_VARIABLE") val ver = s.version
            val wrapped = wrap180(s.yaw)
            val frame = AngleMap.frameAt(s.yaw, s.map)
            val bmp = s.store?.let { it.cached(frame) ?: it.nearest(frame) }
            clipRect(0f, 0f, size.width, g.cy) { drawRing(g, wrapped, d) }
            if (bmp != null) {
                val z = s.zoom
                val top = topInsetS + (if (s.fullscreen) 12f else 64f) * d
                val availH = (g.cy + g.ry * 0.2f) - top
                val fw = bmp.width.toFloat(); val fh = bmp.height.toFloat()
                val base = availH / fh
                val sc = base * z
                var x = (size.width - fw * sc) / 2f - (if (s.portrait) (z - 1f) * base * 35f else 0f)
                var y = top + (1f - z) * base * 105f
                if (!s.zoneFx.isNaN()) {
                    val t = ((z - 1f) / 1f).coerceIn(0f, 1f)
                    val fx = size.width / 2f - s.zoneFx * fw * sc
                    val fy = top + availH / 2f - s.zoneFy * fh * sc
                    x = lerp(x, fx, t); y = lerp(y, fy, t)
                }
                drawImage(
                    bmp.asImageBitmap(), dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                    dstSize = IntSize((fw * sc).roundToInt(), (fh * sc).roundToInt()), filterQuality = FilterQuality.High
                )
            }
            clipRect(0f, g.cy, size.width, size.height) { drawRing(g, wrapped, d) }
        }

        // Top bar
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
            if (!s.fullscreen) {
                Column(Modifier.align(Alignment.TopStart).graphicsLayer { alpha = hudAlpha() }) {
                    val front = angleLabel(s.yaw) == "Front"
                    Row(
                        Modifier.height(40.dp)
                            .background(if (light) Color(0xCCFFFFFF) else Color(0x1FFFFFFF), RoundedCornerShape(20.dp))
                            .border(1.dp, if (light) Color(0x33000000) else Color(0x24FFFFFF), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GIcon(if (front) Ic.Cube else Ic.Rotate, ink, 20.dp)
                        Text("  " + angleLabel(s.yaw), color = ink, fontSize = 15.sp)
                    }
                    val f = AngleMap.frameAt(s.yaw, s.map)
                    Text("Frame ${f + 1} / 72", color = ink.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                GlassButton(if (s.fullscreen) Ic.FullExit else Ic.Full, light) { s.fullscreen = !s.fullscreen }
            }

            if (!s.fullscreen) {
                ZoomBar(s, light, Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = hudAlpha() })

                var menu by remember { mutableStateOf(false) }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 4.dp).graphicsLayer { alpha = hudAlpha() },
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassButton(Ic.Prev, light) { stepFrame(s, -1) }
                    GlassButton(if (s.auto) Ic.Pause else Ic.Play, light, active = s.auto) { s.auto = !s.auto }
                    GlassButton(Ic.Sun, light) { s.toggleTheme() }
                    GlassButton(Ic.Export, light) { scope.launch { exportFrame(ctx, s) } }
                    Box {
                        GlassButton(Ic.More, light) { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            @Composable fun item(label: String, enabled: Boolean = true, act: () -> Unit) =
                                DropdownMenuItem(text = { Text(label) }, enabled = enabled, onClick = { menu = false; act() })
                            item("Import folder…") { treeLauncher.launch(null) }
                            item("Import ZIP…") { zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
                            item("Use built-in character", s.sourceId != "default") { s.useSource("default") }
                            item("Edit angleMap") { s.screen = "angles" }
                            item("Backdrop: " + BACKDROP_NAMES[s.backdrop] + " (tap to change)") { s.cycleBackdrop() }
                            item((if (s.portrait) "✓ " else "") + "Portrait mode (zoom to 2.6×)") { s.changePortrait(!s.portrait) }
                            item("Zoom: head") { s.zoomTo(0.5f, 0.07f) }
                            item("Zoom: ears") { s.zoomTo(0.6f, 0.12f) }
                            item("Zoom: shoulders") { s.zoomTo(0.5f, 0.25f) }
                            item("Zoom: hands") { s.zoomTo(0.5f, 0.48f) }
                            item("Zoom: heels") { s.zoomTo(0.5f, 0.94f) }
                            item("Zoom: whole") { s.zoomWhole() }
                            item("About") { s.screen = "about" }
                        }
                    }
                    GlassButton(Ic.Next, light) { stepFrame(s, +1) }
                }
            }
        }
    }
}

@Composable
private fun ZoomBar(s: VState, light: Boolean, modifier: Modifier) {
    val ink = chromeInk(light)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%.2f×".format(s.zoom), color = ink, fontSize = 12.sp)
        Canvas(
            Modifier.width(44.dp).height(220.dp).pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun set(y: Float) {
                        val f = 1f - (y / size.height).coerceIn(0f, 1f)
                        s.zoom = 1f + f * (s.zMax - 1f)
                    }
                    set(down.position.y)
                    down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.pressed } ?: break
                        set(c.position.y)
                        c.consume()
                    }
                }
            }
        ) {
            val cx = size.width / 2f
            val f = (s.zoom - 1f) / (s.zMax - 1f)
            val ty = size.height * (1f - f)
            drawLine(ink.copy(alpha = 0.25f), Offset(cx, 0f), Offset(cx, size.height), 3.dp.toPx(), StrokeCap.Round)
            drawLine(Purple.copy(alpha = 0.3f), Offset(cx, ty), Offset(cx, size.height), 9.dp.toPx(), StrokeCap.Round)
            drawLine(Purple, Offset(cx, ty), Offset(cx, size.height), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(Brush.radialGradient(listOf(Purple.copy(alpha = 0.7f), Color.Transparent), Offset(cx, ty), 18.dp.toPx()), 18.dp.toPx(), Offset(cx, ty))
            drawCircle(Color.White, 6.dp.toPx(), Offset(cx, ty))
        }
    }
}

private fun DrawScope.drawRing(g: RingGeom, w: Float, d: Float) {
    val accent = Purple
    drawOval(accent.copy(alpha = 0.22f), Offset(g.cx - g.rx, g.cy - g.ry), Size(2 * g.rx, 2 * g.ry), style = Stroke(1.5f * d))
    val sweep = 180f + w
    if (sweep > 0.5f) {
        val path = Path()
        val n = (sweep / 3f).toInt().coerceAtLeast(2)
        for (i in 0..n) {
            val ww = -180f + sweep * i / n
            val p = Ring.pointFor(ww, g)
            if (i == 0) path.moveTo(p.first, p.second) else path.lineTo(p.first, p.second)
        }
        drawPath(path, accent.copy(alpha = 0.10f), style = Stroke(16f * d, cap = StrokeCap.Round))
        drawPath(path, accent.copy(alpha = 0.22f), style = Stroke(10f * d, cap = StrokeCap.Round))
        drawPath(path, accent.copy(alpha = 0.95f), style = Stroke(4.5f * d, cap = StrokeCap.Round))
    }
    val t = Ring.pointFor(w, g)
    val c = Offset(t.first, t.second)
    drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.75f), Color.Transparent), c, 24f * d), 24f * d, c)
    drawCircle(accent, 9f * d, c)
    drawCircle(Color.White, 5.5f * d, c)
}

private fun checkerBrush(cell: Int): ShaderBrush {
    val bmp = Bitmap.createBitmap(cell * 2, cell * 2, Bitmap.Config.ARGB_8888)
    val cv = AndroidCanvas(bmp)
    val p1 = android.graphics.Paint().apply { color = 0xFFD9D9D9.toInt() }
    val p2 = android.graphics.Paint().apply { color = 0xFFB5B5B5.toInt() }
    cv.drawRect(0f, 0f, cell.toFloat(), cell.toFloat(), p1)
    cv.drawRect(cell.toFloat(), cell.toFloat(), cell * 2f, cell * 2f, p1)
    cv.drawRect(cell.toFloat(), 0f, cell * 2f, cell.toFloat(), p2)
    cv.drawRect(0f, cell.toFloat(), cell.toFloat(), cell * 2f, p2)
    return ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

private fun stepFrame(s: VState, delta: Int) {
    s.auto = false
    val cur = AngleMap.frameAt(s.yaw, s.map)
    val target = Math.floorMod(cur + delta, 72)
    var best = Float.NaN; var bestDist = Int.MAX_VALUE
    var y = -180f
    while (y <= 180f) {
        val f = AngleMap.frameAt(y, s.map)
        val dist = minOf(Math.floorMod(f - target, 72), Math.floorMod(target - f, 72))
        if (dist < bestDist) { bestDist = dist; best = y; if (dist == 0) break }
        y += 0.25f
    }
    if (!best.isNaN() && bestDist == 0) {
        // Land in the middle of the range of angles that shows this frame.
        s.yaw = AngleMap.yawForFrame(target, s.map)
    }
}

private suspend fun runImport(ctx: Context, s: VState, block: () -> ImportResult) {
    val r = withContext(Dispatchers.IO) { block() }
    Toast.makeText(ctx, r.message, Toast.LENGTH_LONG).show()
    if (r.ok) {
        s.auto = false
        s.zoomWhole()
        s.yaw = 0f
        s.useSource("imported")
        s.loadTick++
    }
}

private suspend fun exportFrame(ctx: Context, s: VState) {
    val st = s.store ?: return
    val frame = AngleMap.frameAt(s.yaw, s.map)
    try {
        val uri: Uri = withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "exports"); dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val f = File(dir, frameName(frame))
            f.writeBytes(st.readRaw(frame)) // the original PNG bytes: full size, transparent
            FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        }
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Share frame").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
