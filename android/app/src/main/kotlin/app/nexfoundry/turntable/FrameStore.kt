package app.nexfoundry.turntable

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.util.zip.ZipFile

/**
 * Loads orbit_000..071.png on demand from a zip, full quality (ARGB_8888, no downscale).
 * One frame is 640x1920x4 = 4.92 MB, so 14 frames is about 69 MB.
 */
class FrameStore(private val zip: File, maxFrames: Int = 14) {
    private val cache = object : LruCache<Int, Bitmap>(maxFrames) {}
    private val zipFile = ZipFile(zip)

    fun cached(i: Int): Bitmap? = cache.get(i)

    /** Closest frame already in memory (circular distance), or null. */
    fun nearestCached(i: Int): Bitmap? {
        for (d in 0..36) {
            cache.get((i + d) % 72)?.let { return it }
            cache.get(((i - d) % 72 + 72) % 72)?.let { return it }
        }
        return null
    }

    /** Blocking decode; call off the main thread. */
    fun load(i: Int): Bitmap {
        cache.get(i)?.let { return it }
        val name = "orbit_%03d.png".format(i)
        val entry = zipFile.getEntry(name) ?: error("missing $name")
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = zipFile.getInputStream(entry).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("cannot decode $name")
        cache.put(i, bmp)
        return bmp
    }

    companion object {
        /** Copies the bundled asset once into app storage so ZipFile can random-access it. */
        fun fromAssets(ctx: Context): FrameStore {
            val out = File(ctx.filesDir, "default_frames.zip")
            if (!out.exists() || out.length() == 0L) {
                val tmp = File(ctx.filesDir, "default_frames.zip.tmp")
                ctx.assets.open("bunny-orbit-72-frames.zip").use { i -> tmp.outputStream().use { i.copyTo(it) } }
                tmp.renameTo(out)
            }
            return FrameStore(out)
        }
    }
}
