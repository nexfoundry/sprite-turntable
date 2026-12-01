package app.nexfoundry.turntable

/** Port of viewAtYaw() from edge-matte/showcase.html. Pairs are (sourceAngleDegrees, frameIndex). */
object AngleMap {
    val DEFAULT: List<Pair<Float, Float>> = listOf(
        0f to 0f, 65f to 16f, 90f to 19f, 180f to 36f, 270f to 48f, 290f to 51f, 360f to 72f
    )

    fun frameAt(yaw: Float, map: List<Pair<Float, Float>> = DEFAULT): Int {
        val src = (((-yaw) % 360f) + 360f) % 360f
        for (i in 1 until map.size) {
            val (a, u) = map[i - 1]
            val (b, v) = map[i]
            if (src <= b) return Math.round(u + (v - u) * (src - a) / (b - a)) % 72
        }
        return 0
    }
}
