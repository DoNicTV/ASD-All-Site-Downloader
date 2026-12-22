package ph.donic.kuhavideo

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Hindi nakikitang screen: tinatanggap ang Share, idinadagdag sa pila, tapos sarado agad. */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = if (intent?.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val urls = Regex("""https?://\S+""").findAll(text ?: "").map { it.value.trimEnd('.', ',', ')', ']', '"', '\'') }.distinct().toList()
        if (urls.isEmpty()) {
            Toast.makeText(this, "ASD: no link found", Toast.LENGTH_SHORT).show()
        } else {
            val prefs = getSharedPreferences("kuha", MODE_PRIVATE)
            DLQueue.restore(this)
            val audio = prefs.getBoolean("lastAudio", false)
            val q = 1080
            val n = DLQueue.add(this, urls, audio, q, prefs.getBoolean("playlist", false), prefs.getInt("abr", 320))
            try { DownloadService.kick(this) } catch (_: Exception) { }
            val left = DLQueue.pendingCount()
            Toast.makeText(
                this,
                if (n > 0) "ASD: added (${if (audio) "Audio · MP3" else "Video · 1080p"}) · $left in queue" else "ASD: already in the queue",
                Toast.LENGTH_SHORT
            ).show()
        }
        finish()
    }
}
