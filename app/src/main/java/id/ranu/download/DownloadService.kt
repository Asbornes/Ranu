package id.ranu.download

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.yausername.youtubedl_android.YoutubeDL
import kotlin.concurrent.thread
import java.util.UUID

internal fun friendlyError(e: Throwable): String {
    val message = e.message.orEmpty()
    return when {
        listOf("login required", "rate-limit", "login page", "sign in").any { message.contains(it,true) } ->
            "Situs meminta login atau membatasi akses. Coba tautan publik lain atau ulangi nanti."
        message.contains("Unsupported URL",true) -> "Tautan ini belum didukung. Tempel tautan langsung ke video."
        listOf("timed out", "resolve host", "resolve '", "network is unreachable").any { message.contains(it,true) } ->
            "Koneksi gagal. Periksa internet lalu coba lagi."
        else -> message.substringAfterLast("ERROR:").trim().take(240).ifBlank { "Terjadi kesalahan. Coba lagi." }
    }
}

internal class Transfer(val video: Video, val type: String, val size: Size?, val caption: Caption?,
                        val sub: String, val bitrate: String) {
    val id = UUID.randomUUID().toString()
    @Volatile var cancelled = false
    @Volatile var saving = false
}

class DownloadService : Service() {
    companion object {
        @Volatile internal var active: Transfer? = null
        internal var status = ""
        internal var changed: (() -> Unit)? = null
        internal fun cancel(job: Transfer) {
            synchronized(job) {
                if (active !== job || job.saving || job.cancelled) return
                job.cancelled = true
            }
            status = "Membatalkan unduhan…"
            changed?.invoke()
            thread {
                while (active === job && !YoutubeDL.getInstance().destroyProcessById(job.id)) {
                    Thread.sleep(150)
                }
            }
        }
    }
    private val main = Handler(Looper.getMainLooper())
    private val manager get() = getSystemService(NotificationManager::class.java)
    private var lostWifi = false
    private val networks get() = getSystemService(android.net.ConnectivityManager::class.java)
    private val monitor = object : android.net.ConnectivityManager.NetworkCallback() {
        override fun onLost(network: android.net.Network) = wifiChanged()
        override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) = wifiChanged()
    }
    private fun wifiChanged() {
        main.post {
            val job = active ?: return@post
            if (!job.saving && settings.getBoolean("wifi",false) && !onWifi()) {
                lostWifi = true
                cancel(job)
            }
        }
    }
    private var monitoring = false
    override fun onDestroy() {
        if (monitoring) networks.unregisterNetworkCallback(monitor)
        super.onDestroy()
    }
    private var running = false
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val job = active
        if (job == null) { stopSelf(); return START_NOT_STICKY }
        if (intent?.action == "cancel") {
            if (intent.getStringExtra("id") == job.id) cancel(job)
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        running = true
        manager.createNotificationChannel(NotificationChannel("downloads","Unduhan",NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel("results","Hasil unduhan",NotificationManager.IMPORTANCE_DEFAULT))
        startForeground(1, notification(job,status,true))
        if (!monitoring) { networks.registerDefaultNetworkCallback(monitor); monitoring = true }
        lostWifi = false
        thread {
            val outcome = runCatching {
                check(!job.cancelled)
                check(!settings.getBoolean("wifi",false) || onWifi()) { "Sambungkan ke Wi-Fi untuk mengunduh." }
                val files = Engine.download(applicationContext,job.video,job.type,job.size,job.caption,job.sub,job.bitrate,job.id,{
                    synchronized(job) { check(!job.cancelled); job.saving = true }
                }) { message ->
                    main.post {
                        if (active === job && !job.cancelled) {
                            status = message
                            manager.notify(1,notification(job,message,true))
                            changed?.invoke()
                        }
                    }
                }
                Library.add(this,files.first().copy(source = android.net.Uri.parse(job.video.url).host.orEmpty()))
            }
            main.post {
                status = when {
                    lostWifi && job.cancelled -> "Unduhan dihentikan karena Wi-Fi terputus."
                    job.cancelled -> "Unduhan dibatalkan."
                    outcome.isSuccess -> "Unduhan selesai. Berkas sudah tersimpan."
                    else -> "Unduhan gagal. " + friendlyError(outcome.exceptionOrNull()!!)
                }
                active = null
                running = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                manager.notify(job.id.hashCode() or 2,notification(job,status,false))
                stopSelf()
                changed?.invoke()
            }
        }
        return START_NOT_STICKY
    }
    private fun notification(job: Transfer, message: String, ongoing: Boolean): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val builder = Notification.Builder(this,if (ongoing) "downloads" else "results")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(job.video.title).setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setContentIntent(PendingIntent.getActivity(this,0,open,immutable))
            .setOnlyAlertOnce(ongoing).setOngoing(ongoing).setAutoCancel(!ongoing)
        if (ongoing) {
            val percent = Regex("(\\d+)%").find(message)?.groupValues?.get(1)?.toIntOrNull()
            builder.setProgress(100,percent ?: 0,percent == null)
            if (!job.saving && !job.cancelled) {
                val cancel = Intent(this,DownloadService::class.java).setAction("cancel").putExtra("id",job.id)
                builder.addAction(Notification.Action.Builder(null,"Batalkan",PendingIntent.getService(this,job.id.hashCode(),cancel,immutable)).build())
            }
        }
        return builder.build()
    }
}
