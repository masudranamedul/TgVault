package com.masud.tgvault

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** আপলোড/ডাউনলোডের সিরিয়াল কিউ. ফোরগ্রাউন্ড সার্ভিস প্রসেস জীবিত রাখে, নোটিফিকেশনে প্রগ্রেস দেখায়. */
object TransferManager {
    const val NOTIF_ID = 1001
    private const val CHANNEL = "transfers"

    enum class State { QUEUED, RUNNING, DONE, FAILED }
    enum class Kind { UP, DOWN, OPEN }

    class Task(val id: Long, val kind: Kind, val name: String, val action: (Task) -> Unit) {
        var state by mutableStateOf(State.QUEUED)
        var progress by mutableStateOf(0f)
        var error by mutableStateOf("")

        fun report(p: Float) {
            progress = p.coerceIn(0f, 1f)
            TransferManager.notifyProgress(this)
        }
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val tasks = mutableStateListOf<Task>()

    private val lock = Any()
    private var running = false
    private var nextId = 1L
    private var lastNotify = 0L
    private lateinit var app: Context
    private lateinit var settings: AppSettings

    fun init(ctx: Context, s: AppSettings) {
        settings = s
        if (!::app.isInitialized) {
            app = ctx.applicationContext
            val nm = app.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "TG Vault transfers", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    fun enqueue(kind: Kind, name: String, action: (Task) -> Unit): Task {
        val t = synchronized(lock) {
            val x = Task(nextId++, kind, name, action)
            tasks.add(x)
            x
        }
        ensureWorker()
        return t
    }

    fun retry(t: Task) {
        var ok = false
        synchronized(lock) {
            if (t.state == State.FAILED) {
                t.state = State.QUEUED
                t.error = ""
                t.progress = 0f
                ok = true
            }
        }
        if (ok) ensureWorker()
    }

    fun clearFinished() {
        synchronized(lock) {
            tasks.removeAll { it.state == State.DONE || it.state == State.FAILED }
        }
    }

    private fun serviceIntent() = Intent(app, TransferService::class.java)

    private fun ensureWorker() {
        var start = false
        synchronized(lock) {
            if (!running) {
                running = true
                start = true
                try { ContextCompat.startForegroundService(app, serviceIntent()) } catch (e: Exception) { }
            }
        }
        if (!start) return
        scope.launch {
            while (true) {
                var next: Task? = null
                synchronized(lock) {
                    next = tasks.firstOrNull { it.state == State.QUEUED }
                    if (next == null) {
                        running = false
                        try { app.stopService(serviceIntent()) } catch (e: Exception) { }
                    }
                }
                val t = next ?: break
                runTask(t)
            }
            postSummary()
        }
    }

    private fun onWifi(): Boolean {
        return try {
            val cm = app.getSystemService(ConnectivityManager::class.java)
            val n = cm.activeNetwork ?: return false
            val c = cm.getNetworkCapabilities(n) ?: return false
            c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (e: Exception) {
            true
        }
    }

    private fun runTask(t: Task) {
        t.state = State.RUNNING
        t.progress = 0f
        updateNotification(t)
        val wifiOnly = (t.kind == Kind.UP && settings.wifiUp.value) ||
            (t.kind != Kind.UP && settings.wifiDown.value)
        if (wifiOnly && !onWifi()) {
            t.error = Strs.get(R.string.err_wifi)
            t.state = State.FAILED
            updateNotification(null)
            return
        }
        val attempts = 1 + settings.retry.value
        var attempt = 0
        while (true) {
            attempt++
            try {
                t.action(t)
                t.progress = 1f
                t.state = State.DONE
                break
            } catch (e: Throwable) {
                if (attempt >= attempts) {
                    t.error = e.message ?: Strs.get(R.string.err_unknown)
                    t.state = State.FAILED
                    break
                }
                t.progress = 0f
                try { Thread.sleep(2000L * attempt) } catch (ie: InterruptedException) { }
            }
        }
        updateNotification(null)
    }

    fun notifyProgress(t: Task) {
        val now = System.currentTimeMillis()
        if (now - lastNotify < 700) return
        lastNotify = now
        updateNotification(t)
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        app, 0,
        Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun buildNotification(current: Task? = null): Notification {
        val cur = current ?: tasks.firstOrNull { it.state == State.RUNNING }
        val queued = tasks.count { it.state == State.QUEUED }
        val b = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(Strs.get(R.string.notif_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent())
        if (cur != null) {
            val pct = (cur.progress * 100).toInt()
            val label = if (settings.hideNames.value) Strs.get(R.string.notif_hidden_name) else cur.name
            val more = if (queued > 0) " " + Strs.get(R.string.notif_more, queued) else ""
            b.setContentText("$label • $pct%$more")
            b.setProgress(100, pct, false)
        } else {
            b.setContentText(Strs.get(R.string.notif_preparing))
        }
        return b.build()
    }

    private fun updateNotification(t: Task?) {
        try {
            NotificationManagerCompat.from(app).notify(NOTIF_ID, buildNotification(t))
        } catch (e: Exception) { }
    }

    private fun postSummary() {
        if (!settings.notif.value) return
        val done = tasks.count { it.state == State.DONE }
        val failed = tasks.count { it.state == State.FAILED }
        if (done + failed == 0) return
        val text = Strs.get(R.string.notif_done, done) + if (failed > 0) Strs.get(R.string.notif_failed, failed) else ""
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(Strs.get(R.string.notif_title))
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(contentIntent())
            .build()
        try {
            NotificationManagerCompat.from(app).notify(NOTIF_ID + 1, n)
        } catch (e: Exception) { }
    }
}

class TransferService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this, TransferManager.NOTIF_ID, TransferManager.buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        return START_NOT_STICKY
    }
}
