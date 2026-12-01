package com.mas.store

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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the process alive while downloads run, so they continue after the user leaves the app,
 * and shows one notification with the store logo and live progress.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        val n = build(this)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, n)
        }
        if (loop == null) {
            loop = scope.launch {
                var idle = 0
                while (true) {
                    delay(500)
                    val active = Downloads.states.values.any { it is Dl.Prog }
                    if (active) {
                        idle = 0
                        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, build(this@DownloadService))
                    } else if (++idle >= 3) {
                        break
                    }
                }
                finish(this@DownloadService)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        loop?.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "mas_downloads"
        const val NOTIF_ID = 4101
        const val DONE_ID = 4102

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
        }

        fun begin(ctx: Context) {
            ContextCompat.startForegroundService(ctx.applicationContext, Intent(ctx.applicationContext, DownloadService::class.java))
        }

        private fun openIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun build(ctx: Context): Notification {
            val prog = Downloads.states.filterValues { it is Dl.Prog }
            var done = 0L
            var total = 0L
            prog.values.forEach { (it as Dl.Prog).let { p -> done += p.done; total += p.total } }
            val names = prog.keys.mapNotNull { Downloads.names[it] }
            val title = if (names.size == 1) names[0] else "MAS STORE"
            val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
            val text = if (names.size > 1) "${names.size} downloads · $pct%" else if (names.size == 1) "Downloading · $pct%" else "Downloading"
            val b = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(openIntent(ctx))
            if (total > 0) b.setProgress(100, pct, false) else b.setProgress(0, 0, true)
            return b.build()
        }

        private fun finish(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val ready = Downloads.states.filterValues { it is Dl.Ready }.keys.mapNotNull { Downloads.names[it] }
            val failed = Downloads.states.filterValues { it is Dl.Err }.keys.mapNotNull { Downloads.names[it] }
            if (ready.isEmpty() && failed.isEmpty()) return
            val ok = failed.isEmpty()
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(if (ok) ready.joinToString(", ") else failed.joinToString(", "))
                .setContentText(if (ok) "Download finished, tap to install" else "Download failed, tap to retry")
                .setAutoCancel(true)
                .setContentIntent(openIntent(ctx))
                .build()
            nm.notify(DONE_ID, n)
        }
    }
}
