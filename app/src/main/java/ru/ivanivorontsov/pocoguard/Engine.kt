package ru.ivanivorontsov.pocoguard

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import ru.ivanivorontsov.pocoguard.core.ActiveTimeFromEvents
import ru.ivanivorontsov.pocoguard.core.OverlayAction
import ru.ivanivorontsov.pocoguard.core.OverlayPolicy
import ru.ivanivorontsov.pocoguard.core.ScreenTime
import java.time.LocalDate
import java.time.ZoneId

/** Центральная логика: учёт времени и решение, показывать ли чёрный экран. */
object Engine {
    @Volatile var foregroundPkg: String? = null
    @Volatile var hiddenForAllowed = false
    @Volatile var testMode = false
    private var lastTickElapsed = 0L

    fun today(): String = LocalDate.now().toString()

    fun isLocked(ctx: Context): Boolean {
        val st = Store(ctx)
        val s = st.settings
        return ScreenTime.isLimitReached(s.enabled, s.dailyLimitMin, ScreenTime.rollover(st.usage, today()))
    }

    fun resetTickBase() { lastTickElapsed = 0L }

    fun tick(ctx: Context) {
        val app = ctx.applicationContext
        val st = Store(app)
        val now = SystemClock.elapsedRealtime()
        val delta = if (lastTickElapsed == 0L) 0L else now - lastTickElapsed
        lastTickElapsed = now
        val pm = app.getSystemService(PowerManager::class.java)
        val km = app.getSystemService(KeyguardManager::class.java)
        val active = pm.isInteractive && !km.isKeyguardLocked
        val u = st.usage
        st.usage = if (active) ScreenTime.addActive(u, today(), delta) else ScreenTime.rollover(u, today())
        if (GuardAccessibilityService.instance == null && Perms.usage(app)) pollForeground(app)
        evaluate(app)
        OverlayController.updateDynamic(app)
    }

    fun onForeground(ctx: Context, pkg: String) {
        foregroundPkg = pkg
        evaluate(ctx)
    }

    fun onScreenOff() {
        // Без службы спец. возможностей нельзя узнать, что пользователь ушёл из разрешённого приложения,
        // поэтому сеанс разрешённого приложения заканчивается при выключении экрана.
        if (GuardAccessibilityService.instance == null) {
            foregroundPkg = null
            hiddenForAllowed = false
        }
    }

    fun evaluate(ctx: Context) {
        if (testMode) return
        val app = ctx.applicationContext
        val s = Store(app).settings
        val locked = isLocked(app)
        val action = OverlayPolicy.decide(
            locked, foregroundPkg, hiddenForAllowed,
            Apps.effectiveAllowed(app, s.allowed), Apps.alwaysAllowed(app), Apps.neutral(app),
        )
        when (action) {
            OverlayAction.SHOW -> { hiddenForAllowed = false; OverlayController.show(app) }
            OverlayAction.HIDE -> { hiddenForAllowed = locked; OverlayController.hide() }
            OverlayAction.KEEP -> {}
        }
    }

    /** Пользователь открыл разрешённое приложение с чёрного экрана. */
    fun enterAllowed(pkg: String) {
        foregroundPkg = pkg
        hiddenForAllowed = true
        testMode = false
    }

    /** 5 раз «Да, я согласен» — передышка. */
    fun grantBreak(ctx: Context) {
        val app = ctx.applicationContext
        if (testMode) {
            testMode = false
            OverlayController.hide()
            evaluate(app)
            return
        }
        val st = Store(app)
        val s = st.settings
        st.usage = ScreenTime.grantBonus(ScreenTime.rollover(st.usage, today()), s.dailyLimitMin, s.bonusMin)
        hiddenForAllowed = false
        OverlayController.hide()
        evaluate(app)
    }

    fun showTest(ctx: Context) {
        testMode = true
        OverlayController.show(ctx.applicationContext)
    }

    private fun pollForeground(ctx: Context) {
        try {
            val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 8_000L, now)
            val e = UsageEvents.Event()
            var last: String? = null
            @Suppress("DEPRECATION")
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) last = e.packageName
            }
            if (last != null) foregroundPkg = last
        } catch (_: Exception) {}
    }

    /** Сверка с системной статистикой (если есть доступ): догоняет время, пока сервис был остановлен. */
    fun reconcileWithStats(ctx: Context) {
        if (Build.VERSION.SDK_INT < 28 || !Perms.usage(ctx)) return
        try {
            val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return
            val now = System.currentTimeMillis()
            val dayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val it = usm.queryEvents(dayStart, now)
            val e = UsageEvents.Event()
            val list = ArrayList<ActiveTimeFromEvents.Ev>()
            while (it.hasNextEvent()) {
                it.getNextEvent(e)
                if (e.eventType in 15..18) list += ActiveTimeFromEvents.Ev(e.eventType, e.timeStamp)
            }
            if (list.isEmpty()) return
            val ms = ActiveTimeFromEvents.activeMs(list, dayStart, now)
            val st = Store(ctx)
            st.usage = ScreenTime.reconcile(st.usage, today(), ms)
        } catch (_: Exception) {}
    }
}
