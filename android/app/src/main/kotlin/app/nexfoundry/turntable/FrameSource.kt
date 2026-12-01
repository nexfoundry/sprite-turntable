package app.nexfoundry.turntable

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/** Where the 72 PNGs come from. */
interface FrameSource {
    val id: String
    fun open(i: Int): InputStream
    fun close() {}
}

class ZipSource(file: File, override val id: String) : FrameSource {
    private val zip = ZipFile(file)
    override fun open(i: Int): InputStream {
        val e = zip.getEntry(frameName(i)) ?: error("missing ${frameName(i)}")
        return zip.getInputStream(e)
    }
    override fun close() = zip.close()
}

class DirSource(private val dir: File, override val id: String) : FrameSource {
    override fun open(i: Int): InputStream = File(dir, frameName(i)).inputStream()
}

class ImportResult(val ok: Boolean, val message: String)

object Sources {
    private const val DEFAULT_ASSET = "bunny-orbit-72-frames.zip"

    /** Copies the bundled zip into app storage once so ZipFile can seek in it. */
    fun default(ctx: Context): FrameSource {
        val out = File(ctx.filesDir, "default_frames.zip")
        if (!out.exists() || out.length() == 0L) {
            val tmp = File(ctx.filesDir, "default_frames.zip.tmp")
            ctx.assets.open(DEFAULT_ASSET).use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(out)
        }
        return ZipSource(out, "default")
    }

    fun importedDir(ctx: Context): File = File(ctx.filesDir, "imported")

    fun imported(ctx: Context): FrameSource? {
        val d = importedDir(ctx)
        return if (d.isDirectory && (0 until 72).all { File(d, frameName(it)).isFile }) DirSource(d, "imported") else null
    }

    private val NAME = Regex("""orbit_(\d{3})\.png""")
    private const val MAX_FILE = 60L * 1024 * 1024

    fun importFolder(ctx: Context, tree: Uri): ImportResult {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: return ImportResult(false, "Cannot open that folder")
        val tmp = freshTmp(ctx)
        try {
            for (f in root.listFiles()) {
                val m = NAME.matchEntire(f.name ?: continue) ?: continue
                if (!f.isFile) continue
                val idx = m.groupValues[1].toInt()
                if (idx > 71) continue
                ctx.contentResolver.openInputStream(f.uri)?.use { copyCapped(it, File(tmp, frameName(idx))) }
            }
        } catch (e: Exception) { return ImportResult(false, "Import failed: ${e.message}") }
        return finish(ctx, tmp)
    }

    fun importZip(ctx: Context, uri: Uri): ImportResult {
        val tmp = freshTmp(ctx)
        try {
            val raw = ctx.contentResolver.openInputStream(uri) ?: return ImportResult(false, "Cannot open that file")
            ZipInputStream(BufferedInputStream(raw)).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (e.isDirectory) continue
                    val m = NAME.matchEntire(e.name.substringAfterLast('/')) ?: continue
                    val idx = m.groupValues[1].toInt()
                    if (idx > 71) continue
                    // Only the number from the name is used, never the path inside the zip.
                    copyCapped(zin, File(tmp, frameName(idx)))
                }
            }
        } catch (e: Exception) { return ImportResult(false, "Import failed: ${e.message}") }
        return finish(ctx, tmp)
    }

    private fun freshTmp(ctx: Context): File {
        val t = File(ctx.filesDir, "imported_tmp"); t.deleteRecursively(); t.mkdirs(); return t
    }

    private fun copyCapped(i: InputStream, to: File) {
        to.outputStream().use { o ->
            val buf = ByteArray(64 * 1024); var total = 0L
            while (true) {
                val n = i.read(buf); if (n < 0) break
                total += n; if (total > MAX_FILE) error("${to.name} is too large")
                o.write(buf, 0, n)
            }
        }
    }

    private fun finish(ctx: Context, tmp: File): ImportResult {
        val missing = (0 until 72).filter { !File(tmp, frameName(it)).isFile }
        if (missing.isNotEmpty()) {
            tmp.deleteRecursively()
            val first = frameName(missing.first())
            return ImportResult(false, "Need orbit_000.png to orbit_071.png. Found ${72 - missing.size} of 72, first missing: $first")
        }
        var w = -1; var h = -1
        for (i in 0 until 72) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(File(tmp, frameName(i)).path, o)
            if (o.outWidth <= 0 || o.outMimeType != "image/png") { tmp.deleteRecursively(); return ImportResult(false, "${frameName(i)} is not a valid PNG") }
            if (w < 0) { w = o.outWidth; h = o.outHeight }
            else if (o.outWidth != w || o.outHeight != h) { tmp.deleteRecursively(); return ImportResult(false, "${frameName(i)} is ${o.outWidth}x${o.outHeight}, expected ${w}x$h like the others") }
        }
        val dest = importedDir(ctx); dest.deleteRecursively()
        if (!tmp.renameTo(dest)) return ImportResult(false, "Could not save the imported frames")
        return ImportResult(true, "Imported 72 frames (${w}x$h)")
    }
}
