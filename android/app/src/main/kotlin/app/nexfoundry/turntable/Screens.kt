package app.nexfoundry.turntable

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ScreenInk = Color(0xFF0B0914)
private val Dim = Color(0xFFB9B2CC)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = ScreenInk, surface = Color(0xFF17132A), onSurface = Color(0xFFEDE8FA))) {
        content()
    }
}

private class Row3(val a: String, val f: String)

@Composable
fun AngleEditor(s: VState, onClose: () -> Unit) {
    val rows = remember {
        mutableStateListOf<Row3>().also { l ->
            for (p in s.map) l.add(Row3(fmt(p.first), fmt(p.second)))
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var applied by remember { mutableStateOf(false) }

    fun parsed(): List<Pair<Float, Float>>? {
        val out = ArrayList<Pair<Float, Float>>()
        for ((i, r) in rows.withIndex()) {
            val a = r.a.toFloatOrNull(); val f = r.f.toFloatOrNull()
            if (a == null || f == null) { error = "Row ${i + 1} is not a number"; return null }
            out.add(a to f)
        }
        return out
    }

    Column(Modifier.fillMaxSize().background(ScreenInk).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
        Text("angleMap", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(
            "Each row maps a viewing angle (degrees, 0 to 360) to a frame number (0 to 72). The viewer blends nothing: it rounds to the nearest frame between two rows. " +
                "The first row (0 to 0) and the last row (360 to 72) are fixed.",
            color = Dim, fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("Angle", color = Dim, modifier = Modifier.weight(1f))
            Text("Frame", color = Dim, modifier = Modifier.weight(1f))
            Spacer(Modifier.padding(end = 56.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            for (i in rows.indices) {
                val fixed = i == 0 || i == rows.lastIndex
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = rows[i].a, onValueChange = { rows[i] = Row3(it, rows[i].f); applied = false }, enabled = !fixed, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    OutlinedTextField(
                        value = rows[i].f, onValueChange = { rows[i] = Row3(rows[i].a, it); applied = false }, enabled = !fixed, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    if (fixed) Spacer(Modifier.padding(end = 48.dp))
                    else TextButton(onClick = { rows.removeAt(i); applied = false }) { Text("Del") }
                }
            }
        }
        if (error != null) Text(error!!, color = Color(0xFFFF8A8A), modifier = Modifier.padding(vertical = 6.dp))
        if (applied) Text("Applied and saved for this character", color = Color(0xFF9BE59B), modifier = Modifier.padding(vertical = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val at = rows.size - 1
                rows.add(at, Row3("", "")); applied = false
            }) { Text("Add point") }
            OutlinedButton(onClick = {
                rows.clear(); for (p in s.defaultMapFor(s.sourceId)) rows.add(Row3(fmt(p.first), fmt(p.second)))
                error = null; applied = false
            }) { Text("Reset") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                error = null
                val m = parsed()
                if (m != null) {
                    val why = AngleMap.validate(m)
                    if (why != null) error = why else { s.saveMap(m); applied = true }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = PurpleDeep)) { Text("Apply") }
            TextButton(onClick = onClose) { Text("Back") }
        }
    }
}

private fun fmt(f: Float): String = if (f == f.toInt().toFloat()) f.toInt().toString() else f.toString()

@Composable
fun AboutScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val license = remember { readAsset(ctx, "LICENSE-sprite-turntable.txt") }
    val ver = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Exception) { "" } }
    Column(Modifier.fillMaxSize().background(ScreenInk).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Sprite Turntable", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text("Version $ver", color = Dim, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            Text(
                "A native Android viewer (Kotlin and Jetpack Compose) that follows the logic of the web page edge-matte/showcase.html: " +
                    "it shows the nearest of 72 frames for the angle, with no blending, and works fully offline. The app has no internet permission.",
                color = Color(0xFFEDE8FA)
            )
            Spacer(Modifier.height(14.dp))
            Text("Original project", fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                "sprite-turntable by Arekejoker (github.com/Arekejoker/sprite-turntable). The license names the copyright holder as \"bunny-showcase contributors\". " +
                    "The built-in character frames come from bunny-orbit-72-frames.zip in release v1.0.0 of that project.",
                color = Color(0xFFEDE8FA)
            )
            Spacer(Modifier.height(14.dp))
            Text("MIT License", fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(license, color = Dim, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        TextButton(onClick = onClose) { Text("Back") }
    }
}

private fun readAsset(ctx: Context, name: String): String =
    try { ctx.assets.open(name).bufferedReader().use { it.readText() } } catch (_: Exception) { "License text missing." }
