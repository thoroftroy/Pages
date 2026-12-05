package dev.wonderdesk.pages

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

/**
 * Keeps Pages awake while it reads aloud with the screen off or from another app. Without it Android freezes
 * Pages a few seconds after you leave, and reading stops at the end of the page.
 */
class ReadAloudService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { onStop?.invoke(); stopSelf(); return START_NOT_STICKY }
        if (onStop == null) { stopSelf(); return START_NOT_STICKY }
        val n = build(this)
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, n) }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "pages-read-aloud"
        private const val ID = 0x7A6E
        private const val ACTION_STOP = "dev.wonderdesk.pages.STOP_READING"
        /** What Stop in the notification does; set while reading. */
        @Volatile var onStop: (() -> Unit)? = null
        @Volatile private var title = ""
        @Volatile private var line = ""

        fun start(c: Context, name: String, stop: () -> Unit) {
            onStop = stop; title = name; line = ""
            runCatching { c.startService(Intent(c, ReadAloudService::class.java)) } // not startForegroundService: that one crashes the app if the main thread stalls before promotion
        }
        fun page(c: Context, page: Int, pages: Int) {
            line = "Page ${page + 1} of $pages"
            if (onStop != null) runCatching { c.getSystemService(NotificationManager::class.java).notify(ID, build(c)) }
        }
        fun stop(c: Context) { onStop = null; runCatching { c.stopService(Intent(c, ReadAloudService::class.java)) } }

        private fun build(c: Context): Notification {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reading aloud", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows while Pages reads a document aloud"; setSound(null, null) })
            val open = c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
                PendingIntent.getActivity(c, 0, it.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
            val stop = PendingIntent.getService(c, 1, Intent(c, ReadAloudService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle("Reading aloud: $title")
                .setContentText(line.ifEmpty { "Starting" })
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .apply { if (open != null) setContentIntent(open) }
                .addAction(Notification.Action.Builder(null, "Stop", stop).build())
                .build()
        }
    }
}
