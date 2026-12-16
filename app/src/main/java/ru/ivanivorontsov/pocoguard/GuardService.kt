package ru.ivanivorontsov.pocoguard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import ru.ivanivorontsov.pocoguard.core.ScreenTime
import ru.ivanivorontsov.pocoguard.core.TimeFmt

/** Foreground-сервис: считает экранное время раз в секунду, пока экран включён. */
class GuardService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var ticks = 0
    private val loop = object : Runnable {
        override fun run() {
            Engine.tick(this@GuardService)
            if (ticks++ % 15 == 0) notifyStatus()
            handler.postDelayed(this, 1000L)
        }
    }
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    Engine.tick(c); Engine.resetTickBase(); Engine.onScreenOff()
                    handler.removeCallbacks(loop)
                    notifyStatus()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    Engine.resetTickBase()
                    handler.removeCallbacks(loop)
                    handler.post(loop)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        createChannel()
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screen, filter)
        Engine.reconcileWithStats(this)
        Engine.resetTickBase()
        handler.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(loop)
        try { unregisterReceiver(screen) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Учёт экранного времени", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            })
    }

    private fun buildNotification(): Notification {
        val st = Store(this)
        val s = st.settings
        val u = ScreenTime.rollover(st.usage, Engine.today())
        val text = if (!s.enabled) "Ограничитель выключен"
            else "Использовано " + TimeFmt.human(u.usedMs) + " · осталось " + TimeFmt.human(ScreenTime.remainingMs(s.dailyLimitMin, u))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Экранный страж")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    private fun notifyStatus() {
        try { getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification()) } catch (_: Exception) {}
    }

    companion object {
        const val CHANNEL = "guard"
        const val NOTIF_ID = 1
        @Volatile var running = false

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, GuardService::class.java))
            } catch (_: Exception) {
                // Запуск из фона может быть запрещён; служба спец. возможностей и BOOT_COMPLETED повторят попытку.
            }
        }
    }
}
