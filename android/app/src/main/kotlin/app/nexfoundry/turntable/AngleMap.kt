package app.nexfoundry.turntable

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

fun frameName(i: Int) = "orbit_%03d.png".format(i)

fun wrap180(y: Float): Float = ((y + 180f) % 360f + 360f) % 360f - 180f

/** Port of viewAtYaw() from edge-matte/showcase.html. Pairs are (sourceAngleDegrees, frameIndex). */
object AngleMap {
    val DEFAULT: List<Pair<Float, Float>> = listOf(
        0f to 0f, 65f to 16f, 90f to 19f, 180f to 36f, 270f to 48f, 290f to 51f, 360f to 72f
    )
    /** For a character that turns at a constant speed (README: [[0,0],[360,72]]). */
    val IDENTITY: List<Pair<Float, Float>> = listOf(0f to 0f, 360f to 72f)

    fun frameAt(yaw: Float, map: List<Pair<Float, Float>> = DEFAULT): Int {
        val src = (((-yaw) % 360f) + 360f) % 360f
        for (i in 1 until map.size) {
            val (a, u) = map[i - 1]
            val (b, v) = map[i]
            if (src <= b) return Math.round(u + (v - u) * (src - a) / (b - a)).mod(72)
        }
        return 0
    }

    /** Returns null when the map is usable, otherwise a short reason. */
    fun validate(map: List<Pair<Float, Float>>): String? {
        if (map.size < 2) return "Need at least 2 points"
        if (map.first().first != 0f || map.first().second != 0f) return "First point must be 0 -> 0"
        if (map.last().first != 360f || map.last().second != 72f) return "Last point must be 360 -> 72"
        for (i in 1 until map.size) {
            if (map[i].first <= map[i - 1].first) return "Angles must increase (point ${i + 1})"
            if (map[i].second < map[i - 1].second) return "Frames must not go back (point ${i + 1})"
            if (map[i].second > 72f || map[i].second < 0f) return "Frame must be 0 to 72 (point ${i + 1})"
        }
        return null
    }

    fun encode(map: List<Pair<Float, Float>>): String = map.joinToString(",") { "${it.first}:${it.second}" }

    fun decode(s: String?): List<Pair<Float, Float>>? {
        if (s.isNullOrBlank()) return null
        return try {
            val m = s.split(",").map { p -> val (a, b) = p.split(":"); a.toFloat() to b.toFloat() }
            if (validate(m) == null) m else null
        } catch (_: Exception) { null }
    }

    /** A yaw (-180..180) that shows the given frame, in the middle of the range that selects it. */
    fun yawForFrame(frame: Int, map: List<Pair<Float, Float>>): Float {
        val hits = ArrayList<Float>()
        var y = -180f
        while (y <= 180f) { if (frameAt(y, map) == frame) hits.add(y); y += 0.25f }
        return if (hits.isEmpty()) 0f else hits[hits.size / 2]
    }
}

/** Geometry of the ring (ellipse) drawn around the platform. */
class RingGeom(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

object Ring {
    /** Angle on the ring (degrees, screen coordinates, 0 = right, 90 = bottom) for a wrapped yaw. Front is at the bottom. */
    fun phiFor(wrapped: Float): Float = 90f - wrapped

    fun wrappedFromPoint(px: Float, py: Float, g: RingGeom): Float {
        val phi = Math.toDegrees(atan2(((py - g.cy) / g.ry).toDouble(), ((px - g.cx) / g.rx).toDouble())).toFloat()
        return wrap180(90f - phi)
    }

    fun pointFor(wrapped: Float, g: RingGeom): Pair<Float, Float> {
        val r = Math.toRadians(phiFor(wrapped).toDouble())
        return (g.cx + g.rx * Math.cos(r)).toFloat() to (g.cy + g.ry * Math.sin(r)).toFloat()
    }

    /** True if a touch is within [tol] pixels of the ring line. */
    fun hit(px: Float, py: Float, g: RingGeom, tol: Float): Boolean {
        val w = wrappedFromPoint(px, py, g)
        val (x, y) = pointFor(w, g)
        val dx = px - x; val dy = py - y
        return dx * dx + dy * dy <= tol * tol
    }
}

/** Label for the pill: snapped to 5 degrees like the web page, Front and Back by name. */
fun angleLabel(yaw: Float): String {
    val s = ((wrap180(yaw) / 5f).roundToInt() * 5)
    return when {
        s == 0 -> "Front"
        abs(s) >= 180 -> "Back"
        else -> "%+d°".format(s)
    }
}
