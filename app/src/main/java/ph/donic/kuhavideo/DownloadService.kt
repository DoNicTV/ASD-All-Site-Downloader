package ph.donic.kuhavideo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Engine {
    @Volatile var ready = false
    @Volatile var error: String? = null
    @Synchronized fun init(ctx: Context): Boolean {
        if (ready) return true
        return try {
            YoutubeDL.getInstance().init(ctx.applicationContext)
            FFmpeg.getInstance().init(ctx.applicationContext)
            ready = true; error = null; true
        } catch (e: Exception) { error = e.message; false }
    }
}

/** Tumatakbo sa background: isa-isang dina-download ang laman ng pila. */
class DownloadService : Service() {
    companion object {
        private const val CH = "downloads"
        private const val NOTIF = 11
        private const val NOTIF_DONE = 12
        private val lock = Any()
        @Volatile var running = false
        fun kick(ctx: Context) {
            val i = Intent(ctx, DownloadService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
    }

    private var wake: PowerManager.WakeLock? = null
    private var lastNotif = 0L
    private var doneCount = 0
    private var errCount = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startFg("Getting ready...", 0, true)
        synchronized(lock) {
            if (!running) {
                running = true
                doneCount = 0; errCount = 0
                Thread(::work, "dl-worker").start()
            }
        }
        return START_NOT_STICKY
    }

    private fun builder(): Notification.Builder {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "Downloads", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else Notification.Builder(this)
        return b.setSmallIcon(android.R.drawable.stat_sys_download).setContentIntent(open)
    }

    private fun startFg(text: String, pct: Int, indeterminate: Boolean) {
        val n = builder().setContentTitle("ASD · downloading (${DLQueue.pendingCount()} in queue)")
            .setContentText(text).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, pct, indeterminate).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIF, n)
    }

    private fun updateNotif(text: String, pct: Int, indeterminate: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastNotif < 900) return
        lastNotif = now
        try { startFg(text, pct, indeterminate) } catch (_: Exception) { }
    }

    private fun work() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "asd:dl").apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
        try {
            if (!Engine.init(this)) {
                DLQueue.jobs.filter { it.status == DLQueue.Status.WAITING }.forEach { it.status = DLQueue.Status.ERROR; it.detail = "Downloader setup failed: ${Engine.error}" }
                return
            }
            while (true) {
                val job = synchronized(lock) {
                    val j = DLQueue.next()
                    if (j == null) running = false
                    j
                } ?: break
                runJob(job)
                DLQueue.save(this)
            }
        } finally {
            try { wake?.release() } catch (_: Exception) { }
            finish()
        }
    }

    private fun finish() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        if (doneCount + errCount > 0) {
            val t = "Done: $doneCount" + (if (errCount > 0) " · Failed: $errCount" else "")
            try {
                (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(
                    NOTIF_DONE, builder().setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle("ASD · downloads finished").setContentText(t).setAutoCancel(true).build()
                )
            } catch (_: Exception) { }
        }
        synchronized(lock) { if (!running) stopSelf() }
    }

    private val itemRe = Regex("""Downloading item (\d+) of (\d+)""")
    private val destRe = Regex("""Destination: (.+)$""")

    private fun runJob(job: DLQueue.Job) {
        job.status = DLQueue.Status.RUNNING
        job.progress = 0f
        job.detail = "Looking up the link..."
        val tmp = File(cacheDir, "dl/${job.id}").apply { deleteRecursively(); mkdirs() }
        var part = ""
        try {
            val req = buildRequest(job, job.url, tmp, null)
            val cb: (Float, Long, String) -> Unit = { progress, eta, line ->
                itemRe.find(line)?.let {
                    part = "Item ${it.groupValues[1]}/${it.groupValues[2]} · "
                    flush(tmp, job)   // i-save agad ang mga natapos na sa playlist
                }
                destRe.find(line)?.let { m ->
                    val n = File(m.groupValues[1].trim()).nameWithoutExtension.replace(Regex("""\.f\d+$"""), "")
                    job.title = n.replace(Regex("""\s*\[[^\]]+\]$"""), "")
                }
                if (progress > 0f) {
                    job.progress = progress
                    job.detail = part + "${progress.toInt()}%" + (if (eta > 0) " · ~${eta}s" else "")
                    updateNotif((job.title.ifEmpty { job.url }).take(60), progress.toInt(), false)
                } else if (line.contains("Merger") || line.contains("ExtractAudio")) {
                    job.detail = part + "Processing..."
                }
            }
            try {
                YoutubeDL.getInstance().execute(req, job.procId, cb)
            } catch (e: YoutubeDL.CanceledException) { throw e
            } catch (e: Exception) {
                flush(tmp, job)
                if (job.status == DLQueue.Status.CANCELED) throw e
                // Hindi kilala ng yt-dlp ang link: hanapin ang audio/video sa mismong pahina
                val found = if (job.savedCount == 0 && !job.playlist) findMedia(job.url, job.audio) else null
                if (found == null) {
                    if (job.savedCount > 0) { job.detail = "Saved (with a warning)" } else throw e
                } else {
                    job.detail = "Found a file on the page..."
                    if (found.second.isNotBlank()) job.title = found.second
                    try { YoutubeDL.getInstance().execute(buildRequest(job, found.first, tmp, found.second), job.procId, cb) }
                    catch (e2: YoutubeDL.CanceledException) { throw e2 }
                    catch (e2: Exception) { flush(tmp, job); if (job.savedCount == 0) throw e }
                }
            }
            flush(tmp, job)
            if (job.savedCount == 0) throw Exception("No file was downloaded")
            job.status = DLQueue.Status.DONE
            job.progress = 100f
            job.detail = if (job.savedCount > 1) "Done (${job.savedCount} files)" else "Done"
            doneCount++
        } catch (e: YoutubeDL.CanceledException) {
            flush(tmp, job)
            job.status = DLQueue.Status.CANCELED; job.detail = "Stopped" + (if (job.savedCount > 0) " (${job.savedCount} saved)" else "")
        } catch (e: Exception) {
            if (job.status == DLQueue.Status.CANCELED) { flush(tmp, job); job.detail = "Stopped"; return }
            flush(tmp, job)
            job.status = DLQueue.Status.ERROR
            job.raw = (e.message ?: e.toString()).lines().filter { it.isNotBlank() }.takeLast(12).joinToString("\n")
            job.detail = friendlyError(e.message ?: e.toString()) + " Tap for details."
            errCount++
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun buildRequest(job: DLQueue.Job, url: String, tmp: File, title: String?): YoutubeDLRequest {
        val req = YoutubeDLRequest(url)
        if (!job.playlist) req.addOption("--no-playlist") else req.addOption("--yes-playlist")
        req.addOption("--no-mtime")
        val safe = title?.replace(Regex("[\\\\/:*?\"<>|%]"), "_")?.take(80)
        req.addOption("-o", tmp.absolutePath + "/" + (if (safe.isNullOrBlank()) "%(title).80B [%(id)s]" else safe) + ".%(ext)s")
        if (job.audio) {
            req.addOption("-x"); req.addOption("--audio-format", "mp3"); req.addOption("--audio-quality", "${job.abr}K")
            req.addOption("--embed-metadata")
            req.addOption("--embed-thumbnail"); req.addOption("--convert-thumbnails", "jpg")
        } else {
            val q = 1080
            req.addOption("-f", "bv*[height<=$q][ext=mp4]+ba[ext=m4a]/bv*[height<=$q]+ba/b[height<=$q]/bv*+ba/b")
            req.addOption("--merge-output-format", "mp4")
            req.addOption("--embed-metadata")
        }
        return req
    }

    /** Backup: hanapin sa HTML ng pahina ang direktang link ng audio o video. Ibinabalik ang (url, title). */
    private fun findMedia(pageUrl: String, wantAudio: Boolean): Pair<String, String>? {
        return try {
            val c = URL(pageUrl).openConnection() as HttpURLConnection
            c.connectTimeout = 12000; c.readTimeout = 15000; c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
            if (c.responseCode !in 200..299) return null
            val html = c.inputStream.bufferedReader().use { r ->
                val sb = StringBuilder(); val buf = CharArray(8192)
                while (sb.length < 2_000_000) { val n = r.read(buf); if (n < 0) break; sb.append(buf, 0, n) }
                sb.toString()
            }
            c.disconnect()
            fun meta(prop: String): String? {
                val i = html.indexOf(prop, ignoreCase = true); if (i < 0) return null
                val tagStart = html.lastIndexOf('<', i); val tagEnd = html.indexOf('>', i)
                if (tagStart < 0 || tagEnd < 0) return null
                val tag = html.substring(tagStart, tagEnd)
                val k = tag.indexOf("content=", ignoreCase = true); if (k < 0) return null
                val q = tag.getOrNull(k + 8) ?: return null
                val e = tag.indexOf(q, k + 9); if (e < 0) return null
                return tag.substring(k + 9, e).replace("&amp;", "&")
            }
            val title = (meta("og:title") ?: "").trim()
            val audioExt = listOf(".mp3", ".m4a", ".aac", ".wav", ".ogg", ".opus", ".flac")
            val videoExt = listOf(".mp4", ".webm", ".m3u8")
            val candidates = mutableListOf<String>()
            listOf("og:audio:secure_url", "og:audio:url", "og:audio", "og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream")
                .mapNotNull { meta(it) }.forEach { candidates += it }
            // lahat ng absolute na link na nagtatapos sa audio/video extension
            var i = 0
            while (true) {
                val h = html.indexOf("http", i); if (h < 0) break
                var e = h
                while (e < html.length && html[e] !in "\"' <>()\\") e++
                val u = html.substring(h, e).replace("\\u002F", "/").replace("\\/", "/").replace("&amp;", "&")
                val low = u.lowercase().substringBefore('?')
                if ((audioExt + videoExt).any { low.endsWith(it) }) candidates += u
                i = e + 1
                if (candidates.size > 40) break
            }
            fun isAudio(u: String) = audioExt.any { u.lowercase().substringBefore('?').endsWith(it) }
            val pick = (if (wantAudio) candidates.firstOrNull { isAudio(it) } else null)
                ?: candidates.firstOrNull { it.startsWith("https://") }
            pick?.let { it to title }
        } catch (_: Throwable) { null }
    }

    /** I-save ang mga buong file (hindi pa tapos o pansamantala ay nilalaktawan). */
    @Synchronized
    private fun flush(tmp: File, job: DLQueue.Job) {
        val files = tmp.listFiles() ?: return
        for (f in files) {
            if (!f.isFile || f.length() == 0L) continue
            val n = f.name
            if (n.endsWith(".part") || n.endsWith(".ytdl") || n.contains(".temp.") || Regex("""\.f\d+\.\w+$""").containsMatchIn(n)) continue
            if (n.lowercase().let { it.endsWith(".jpg") || it.endsWith(".webp") || it.endsWith(".png") || it.endsWith(".json") || it.endsWith(".vtt") }) continue
            try { Saver.save(this, f); job.savedCount++; f.delete() } catch (_: Exception) { }
        }
    }

    private fun friendlyError(m: String): String {
        val low = m.lowercase()
        return when {
            "private" in low || "login" in low || "cookies" in low || "sign in" in low ->
                "This video needs a login (private or restricted). Only public videos work."
            "unsupported url" in low -> "This link is not supported."
            "unable to resolve" in low || "network" in low || "timed out" in low -> "No internet or weak signal."
            "http error 403" in low -> "The site refused the download (403)."
            "unable to extract" in low || "signature" in low ->
                "The site changed. Update the downloader in Settings, then retry."
            else -> m.takeLast(220)
        }
    }
}
