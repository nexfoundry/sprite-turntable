package app.nexfoundry.turntable

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Decodes frames on two background threads, full quality (ARGB_8888, no downscale), and keeps the
 * last [capacity] in memory. One 640x1920 frame is 4.92 MB, so 16 frames is about 79 MB.
 * Prefetches ahead of the direction of motion so a drag finds the next frames ready.
 */
class FrameStore(val source: FrameSource, val capacity: Int = 16, private val onLoaded: () -> Unit) {
    private val cache = LruCache<Int, Bitmap>(capacity)
    private val inFlight = ConcurrentHashMap.newKeySet<Int>()
    private val pool = Executors.newFixedThreadPool(2)
    private val scope = CoroutineScope(SupervisorJob() + pool.asCoroutineDispatcher())
    @Volatile private var center = 0

    fun cached(i: Int): Bitmap? = cache.get(i)

    /** Closest frame already in memory (circular distance), or null. */
    fun nearest(i: Int): Bitmap? {
        for (d in 0..36) {
            cache.get(Math.floorMod(i + d, 72))?.let { return it }
            cache.get(Math.floorMod(i - d, 72))?.let { return it }
        }
        return null
    }

    /** [dir] is +1 or -1, the direction the frame index is moving. */
    fun request(frame: Int, dir: Int) {
        center = frame
        ensure(frame)
        for (k in 1..6) ensure(Math.floorMod(frame + dir * k, 72))
        for (k in 1..2) ensure(Math.floorMod(frame - dir * k, 72))
    }

    private fun circ(a: Int, b: Int): Int { val d = Math.abs(a - b) % 72; return minOf(d, 72 - d) }

    private fun ensure(i: Int) {
        if (cache.get(i) != null || !inFlight.add(i)) return
        scope.launch {
            try {
                // Skip frames the user has already moved away from.
                if (circ(i, center) > 9) return@launch
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                val bmp = source.open(i).use { BitmapFactory.decodeStream(it, null, opts) }
                if (bmp != null) { cache.put(i, bmp); onLoaded() }
            } catch (_: Throwable) {
            } finally { inFlight.remove(i) }
        }
    }

    /** The untouched PNG bytes of a frame, used for export. */
    fun readRaw(i: Int): ByteArray = source.open(i).use { it.readBytes() }

    fun close() { scope.cancel(); pool.shutdownNow(); source.close() }
}
