package app.nexfoundry.turntable

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

val BACKDROP_NAMES = listOf("Dark", "Light", "Grey", "Checkerboard")

class VState(app: Context) {
    private val prefs = app.getSharedPreferences("turntable", Context.MODE_PRIVATE)

    var yaw by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
    var auto by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var screen by mutableStateOf("main") // main, angles, about
    var version by mutableIntStateOf(0)  // bumped whenever a frame finishes loading
    var store by mutableStateOf<FrameStore?>(null)
    var zoneFx by mutableFloatStateOf(Float.NaN)
    var zoneFy by mutableFloatStateOf(Float.NaN)
    var loadTick by mutableIntStateOf(0)

    var backdrop by mutableIntStateOf(prefs.getInt("backdrop", 0))
    var portrait by mutableStateOf(prefs.getBoolean("portrait", false))
    var sourceId by mutableStateOf(prefs.getString("source", "default") ?: "default")
    var map by mutableStateOf(mapFor(sourceId))

    val zMax: Float get() = if (portrait) 2.6f else 2.0f
    val isLight: Boolean get() = backdrop == 1 || backdrop == 3

    fun mapFor(id: String): List<Pair<Float, Float>> =
        AngleMap.decode(prefs.getString("map_$id", null)) ?: if (id == "imported") AngleMap.IDENTITY else AngleMap.DEFAULT

    fun defaultMapFor(id: String) = if (id == "imported") AngleMap.IDENTITY else AngleMap.DEFAULT

    fun saveMap(m: List<Pair<Float, Float>>) {
        map = m
        prefs.edit().putString("map_$sourceId", AngleMap.encode(m)).apply()
    }

    fun useSource(id: String) {
        sourceId = id
        map = mapFor(id)
        prefs.edit().putString("source", id).apply()
    }

    /** Fixed-crop approximation of the QA page's zoom zones: centre on (fx, fy) of the frame at 2x. */
    fun zoomTo(fx: Float, fy: Float) { zoneFx = fx; zoneFy = fy; zoom = 2f }
    fun zoomWhole() { zoneFx = Float.NaN; zoneFy = Float.NaN; zoom = 1f }

    fun cycleBackdrop() { setBackdropTo((backdrop + 1) % BACKDROP_NAMES.size) }
    fun toggleTheme() { setBackdropTo(if (backdrop == 0) 1 else 0) }
    private fun setBackdropTo(b: Int) { backdrop = b; prefs.edit().putInt("backdrop", b).apply() }

    fun changePortrait(on: Boolean) {
        portrait = on
        prefs.edit().putBoolean("portrait", on).apply()
        zoom = zoom.coerceIn(1f, zMax)
    }
}
