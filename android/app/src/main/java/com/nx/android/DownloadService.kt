package com.nx.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.nx.android.app.nav.Route
import com.nx.android.core.common.StayAwake
import com.nx.android.data.AppLocale
import com.nx.android.data.discover.GameDownloads
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The foreground service that keeps the Discover page's downloads alive while the app is in the
 * background or the screen is off - the same job PortService does for a port: a game dump is
 * gigabytes, and Android stops an idle background process long before it has arrived.
 *
 * It carries no state ([GameDownloads] is the one copy): it keeps the process alive, mirrors the
 * progress into its notification every couple of seconds, and stops itself when nothing is left.
 */
@AndroidEntryPoint
class DownloadService : Service() {

    companion object {
        const val CHANNEL = "nx2a_download"

        /** PortService's notification is 1: the two can be up at once. */
        private const val NOTIFICATION_ID = 2
        private const val REFRESH_MS = 2000L

        /** Tells the service the downloads changed: it starts, updates or stops accordingly. */
        fun sync(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) }
        }
    }

    @Inject lateinit var downloads: GameDownloads
    @Inject lateinit var locale: AppLocale

    private lateinit var nm: NotificationManager
    private val awake by lazy { StayAwake(this, "download", 60_000) }
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (downloads.keys.isEmpty()) {
                stopNow()
            } else {
                nm.notify(NOTIFICATION_ID, notification())
                awake.on()
                handler.postDelayed(this, REFRESH_MS)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, locale.str(R.string.discover_notification_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A started foreground service has to show its notification even when it is about to stop
        startForeground(NOTIFICATION_ID, notification())
        handler.removeCallbacks(tick)
        if (downloads.keys.isEmpty()) stopNow() else {
            awake.on()
            handler.postDelayed(tick, REFRESH_MS)
        }
        return START_NOT_STICKY
    }

    private fun stopNow() {
        handler.removeCallbacks(tick)
        awake.off()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        awake.off()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** The notification: what is downloading and how far along it is; a tap opens the Discover page. */
    private fun notification(): Notification {
        val tap = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, Route.PORTS_NUMBER)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val active = downloads.now()
        val first = downloads.names.values.firstOrNull().orEmpty()
        val totals = active.filter { it.total > 0 }
        val percent = if (totals.isEmpty()) -1
        else ((totals.sumOf { it.done } * 100) / totals.sumOf { it.total }.coerceAtLeast(1)).toInt().coerceIn(0, 100)
        val text = when {
            active.isEmpty() -> locale.str(R.string.discover_notification_idle)
            active.all { it.unpacking } -> locale.str(R.string.discover_notification_unpacking, active.size)
            else -> locale.str(R.string.discover_notification_running, active.size)
        }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_marquee)
            .setContentTitle(first.ifEmpty { locale.str(R.string.app_name) })
            .setContentText(if (percent >= 0) "$text · $percent%" else text)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0 && active.isNotEmpty())
            .setOngoing(active.isNotEmpty())
            .setOnlyAlertOnce(true)
            .setContentIntent(tap)
            .build()
    }
}
