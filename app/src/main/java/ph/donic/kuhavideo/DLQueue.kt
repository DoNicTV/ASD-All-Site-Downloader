package ph.donic.kuhavideo

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

data class Item(val name: String, val uri: String, val mime: String, val size: Long = 0)

/** Ang pila ng mga ida-download. Isa-isang pinoproseso ng DownloadService. */
object DLQueue {
    enum class Status { WAITING, RUNNING, DONE, ERROR, CANCELED }

    class Job(val id: Long, val url: String, val audio: Boolean, val quality: Int, val playlist: Boolean, val abr: Int = 320) {
        @Volatile var status = Status.WAITING
        @Volatile var progress = 0f
        @Volatile var detail = ""
        @Volatile var title = ""
        @Volatile var savedCount = 0
        @Volatile var raw = ""
        val procId get() = "job-$id"
    }

    private val ids = AtomicLong(System.currentTimeMillis())
    val jobs = CopyOnWriteArrayList<Job>()
    @Volatile var historyVersion = 0

    fun add(ctx: Context, urls: List<String>, audio: Boolean, quality: Int, playlist: Boolean, abr: Int = 320): Int {
        var n = 0
        for (u in urls) {
            if (jobs.any { it.url == u && it.audio == audio && (it.status == Status.WAITING || it.status == Status.RUNNING) }) continue
            jobs += Job(ids.incrementAndGet(), u, audio, quality, playlist, abr); n++
        }
        save(ctx)
        return n
    }

    fun remove(ctx: Context, j: Job) {
        if (j.status == Status.RUNNING) cancel(j)
        jobs.remove(j); save(ctx)
    }

    fun cancel(j: Job) {
        if (j.status == Status.WAITING) { j.status = Status.CANCELED; return }
        if (j.status == Status.RUNNING) {
            j.status = Status.CANCELED
            try { com.yausername.youtubedl_android.YoutubeDL.getInstance().destroyProcessById(j.procId) } catch (_: Exception) { }
        }
    }

    fun retry(ctx: Context, j: Job) {
        j.status = Status.WAITING; j.progress = 0f; j.detail = ""
        save(ctx)
    }

    fun clearFinished(ctx: Context) {
        jobs.removeAll { it.status == Status.DONE || it.status == Status.CANCELED || it.status == Status.ERROR }
        save(ctx)
    }

    fun next(): Job? = jobs.firstOrNull { it.status == Status.WAITING }
    fun pendingCount() = jobs.count { it.status == Status.WAITING || it.status == Status.RUNNING }

    // Itinatabi ang mga naghihintay para hindi mawala kapag isinara ang app
    fun save(ctx: Context) {
        val lines = jobs.filter { it.status == Status.WAITING || it.status == Status.RUNNING }
            .joinToString("\n") { "${it.url}\t${it.audio}\t${it.quality}\t${it.playlist}\t${it.abr}" }
        ctx.getSharedPreferences("kuha", Context.MODE_PRIVATE).edit().putString("queue", lines).apply()
    }

    fun restore(ctx: Context) {
        if (jobs.isNotEmpty()) return
        val raw = ctx.getSharedPreferences("kuha", Context.MODE_PRIVATE).getString("queue", "") ?: ""
        raw.lines().filter { it.isNotBlank() }.forEach {
            val p = it.split("\t")
            if (p.size >= 4) jobs += Job(ids.incrementAndGet(), p[0], p[1].toBoolean(), p[2].toIntOrNull() ?: 720, p[3].toBoolean(), p.getOrNull(4)?.toIntOrNull() ?: 320)
        }
    }
}

/** Saves a file to Download/All Site Download and to history. */
/** Pag-save ng file sa Download/All Site Download at sa listahan ng history. */
object Saver {
    private fun mimeOf(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"

    fun save(ctx: Context, f: File): Item {
        val mime = mimeOf(f)
        val name = f.name.replace(Regex("""[\\/:*?"<>|]"""), "_")
        val item = if (Build.VERSION.SDK_INT >= 29) {
            val cr = ctx.contentResolver
            val cv = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/All Site Download")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw Exception("Could not save the file")
            cr.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
            cv.clear(); cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
            cr.update(uri, cv, null, null)
            Item(name, uri.toString(), mime, f.length())
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "All Site Download").apply { mkdirs() }
            val dest = File(dir, name)
            f.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(ctx, arrayOf(dest.absolutePath), arrayOf(mime), null)
            Item(name, Uri.fromFile(dest).toString(), mime, f.length())
        }
        addHistory(ctx, item)
        return item
    }

    @Synchronized
    private fun addHistory(ctx: Context, it: Item) {
        val prefs = ctx.getSharedPreferences("kuha", Context.MODE_PRIVATE)
        val raw = prefs.getString("hist", "") ?: ""
        val lines = (listOf("${it.name}\t${it.uri}\t${it.mime}\t${it.size}") + raw.lines().filter { l -> l.isNotBlank() }).take(200)
        prefs.edit().putString("hist", lines.joinToString("\n")).apply()
        DLQueue.historyVersion++
    }
}

object History {
    fun load(ctx: Context): List<Item> {
        val raw = ctx.getSharedPreferences("kuha", Context.MODE_PRIVATE).getString("hist", "") ?: ""
        return raw.lines().filter { it.isNotBlank() }.mapNotNull {
            val p = it.split("\t")
            if (p.size >= 3) Item(p[0], p[1], p[2], p.getOrNull(3)?.toLongOrNull() ?: 0) else null
        }
    }
    fun remove(ctx: Context, item: Item) {
        val sp = ctx.getSharedPreferences("kuha", Context.MODE_PRIVATE)
        val left = load(ctx).filter { it.uri != item.uri }
        sp.edit().putString("hist", left.joinToString("\n") { "${it.name}\t${it.uri}\t${it.mime}\t${it.size}" }).apply()
        DLQueue.historyVersion++
    }
}
