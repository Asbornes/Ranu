package id.ranu.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class Size(val w: Int, val h: Int) {
    override fun toString() = "$w × $h"
}
data class Caption(val code: String, val name: String, val auto: Boolean) {
    override fun toString() = "$name ($code) · " + if (auto) "Otomatis" else "Manual"
}
data class Video(val url: String, val title: String, val author: String, val sizes: List<Size>,
                 val captions: List<Caption>, val hasAudio: Boolean, val hasVideo: Boolean,
                 val thumbnail: String, val duration: Long, val estimates: Map<Size, Long>)
data class Saved(val name: String, val uri: Uri, val mime: String, val source: String = "")

object Engine {
    val videoTypes = listOf("MP4", "MKV", "WebM")
    val audioTypes = listOf("MP3", "M4A", "Opus", "Vorbis", "FLAC", "WAV", "AAC")
    private fun start(ctx: Context) {
        YoutubeDL.getInstance().init(ctx)
        FFmpeg.getInstance().init(ctx)
    }
    private fun request(url: String) = YoutubeDLRequest(url).apply {
        addOption("--no-playlist")
        addOption("--socket-timeout", "25")
        addOption("--no-cache-dir")
    }
    fun update(ctx: Context) {
        start(ctx)
        YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel.STABLE)
    }
    fun inspect(ctx: Context, url: String): Video {
        start(ctx)
        val req = request(url).apply { addOption("--dump-single-json"); addOption("--skip-download") }
        val json = JSONObject(YoutubeDL.getInstance().execute(req).out)
        require(!json.has("entries")) { "Tempel tautan satu video, bukan halaman profil atau koleksi." }
        require(!json.optBoolean("is_live")) { "Pilih tayangan yang sudah selesai." }
        val sizes = mutableSetOf<Size>()
        val estimates = mutableMapOf<Size, Long>()
        var audioBytes = 0L
        val duration = json.optLong("duration")
        var audio = false
        var video = false
        val formats = json.optJSONArray("formats")
        fun inspectFormat(f: JSONObject) {
            if (f.optBoolean("has_drm") || f.optString("ext") == "mhtml") return
            if (f.optString("acodec") != "none") audio = true
            val bytes = f.optLong("filesize").takeIf { it > 0 }
                ?: f.optLong("filesize_approx").takeIf { it > 0 }
                ?: (f.optDouble("tbr", 0.0) * 125 * duration).toLong()
            if (f.optString("vcodec") == "none") {
                if (bytes > 0) audioBytes = bytes
                return
            }
            video = true
            val w = f.optInt("width")
            val h = f.optInt("height")
            if (w > 0 && h > 0) {
                val size = Size(w,h)
                sizes.add(size)
                if (bytes > 0) estimates[size] = if (f.optString("acodec") == "none") -bytes else bytes
            }
        }
        if (formats == null) inspectFormat(json)
        else for (i in 0 until formats.length()) formats.optJSONObject(i)?.let(::inspectFormat)
        require(audio || video) { "Tidak ada format media yang dapat diunduh." }
        val captions = mutableListOf<Caption>()
        for ((field, auto) in listOf("subtitles" to false, "automatic_captions" to true)) {
            val langs = json.optJSONObject(field) ?: continue
            for (code in langs.keys()) {
                val tracks = langs.optJSONArray(code) ?: continue
                if (code == "live_chat" || tracks.length() == 0 || !code.matches(Regex("[A-Za-z0-9_.-]+"))) continue
                val name = tracks.optJSONObject(0)?.optString("name").orEmpty()
                captions.add(Caption(code, name.ifBlank { code }, auto))
            }
        }
        return Video(url, json.optString("title", "Media"), json.optString("uploader"), sizes.sortedByDescending { it.w.toLong()*it.h },
            captions.sortedWith(compareBy({ it.auto }, { it.name })), audio, video,
            json.optString("thumbnail"), duration, estimates.mapValues { (_, n) -> if (n < 0) -n + audioBytes else n })
    }

    fun download(ctx: Context, v: Video, type: String, size: Size?, caption: Caption?, subFormat: String,
                 bitrate: String, processId: String, beforeSave: () -> Unit, progress: (String) -> Unit): List<Saved> {
        val dir = File(ctx.cacheDir,"ranu-$processId").also { check(it.mkdir()) }
        try {
            val ext = type.lowercase(Locale.ROOT)
            val req = request(v.url).apply {
                addOption("--no-simulate")
                addOption("-o", File(dir, "%(title).70B [%(id).32B].%(ext)s").path)
                if (type in audioTypes) {
                    addOption("-f", "ba/b")
                    addOption("-x")
                    addOption("--audio-format", ext)
                    if (type !in listOf("FLAC","WAV")) addOption("--audio-quality", bitrate + "K")
                } else {
                    val filter = size?.let { "[width=${it.w}][height=${it.h}]" }.orEmpty()
                    addOption("-f", "bv${filter}+ba/b${filter}/bv${filter}")
                    addOption("--merge-output-format", "mkv")
                    addOption("--recode-video", ext)
                }
                if (caption != null) {
                    addOption(if (caption.auto) "--write-auto-subs" else "--write-subs")
                    addOption("--sub-langs", caption.code.replace(".", "\\."))
                    addOption("--sub-format", "vtt/srt/ttml/best")
                    addOption("--convert-subs", subFormat.lowercase(Locale.ROOT))
                }
            }
            var last = ""
            YoutubeDL.getInstance().execute(req, processId) { percent, _, _ ->
                val msg = if (percent < 0 || percent >= 100) "Memproses berkas…" else "Mengunduh · ${percent.toInt()}%"
                if (last != msg) { last = msg; progress(msg) }
            }
            val mediaExt = if (type == "Vorbis") "ogg" else ext
            val files = dir.listFiles().orEmpty().filter { it.isFile && it.length() > 0 }
            val media = files.singleOrNull { it.extension.equals(mediaExt, true) }
                ?: error("Konversi ke $type belum menghasilkan berkas.")
            val outputs = mutableListOf(media)
            if (caption != null) outputs.add(files.firstOrNull { it.extension.equals(subFormat,true) }
                ?: error("Subtitle pilihan tidak dapat diambil. Coba bahasa lain atau pilih tanpa subtitle."))
            beforeSave()
            progress("Menyimpan berkas…")
            return publish(ctx, outputs)
        } finally { dir.deleteRecursively() }
    }

    private fun publish(ctx: Context, files: List<File>): List<Saved> {
        val result = mutableListOf<Saved>()
        val resolver = ctx.contentResolver
        val tree = ctx.settings.getString("folder",null)?.let(Uri::parse)
        try {
            for (file in files) {
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension)
                    ?: when (file.extension) { "srt" -> "application/x-subrip"; "vtt" -> "text/vtt"; else -> "application/octet-stream" }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Ranu")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = if (tree == null) resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                else {
                    val docs = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,
                        android.provider.DocumentsContract.getTreeDocumentId(tree))
                    android.provider.DocumentsContract.createDocument(resolver,docs,mime,file.name)
                }
                    ?: error("Folder Download tidak dapat ditulis.")
                requireNotNull(uri) { "Folder pilihan tidak bisa ditulis. Pilih ulang folder di Pengaturan." }
                result.add(Saved(file.name,uri,mime))
                checkNotNull(resolver.openOutputStream(uri)).use { dest -> file.inputStream().use { it.copyTo(dest) } }
            }
            if (tree == null) for (item in result) check(resolver.update(item.uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null) == 1)
            return result
        } catch (e: Exception) {
            result.forEach { runCatching { ctx.deleteOutput(it.uri) } }
            throw e
        }
    }
}
