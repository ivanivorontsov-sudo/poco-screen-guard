package ru.ivanivorontsov.pocoguard

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import ru.ivanivorontsov.pocoguard.core.DayUsage
import ru.ivanivorontsov.pocoguard.core.GuardSettings
import ru.ivanivorontsov.pocoguard.core.Stopwatch

class Store(ctx: Context) {
    private val app = ctx.applicationContext
    private val p = app.getSharedPreferences("guard", Context.MODE_PRIVATE)

    var initialized: Boolean
        get() = p.getBoolean("initialized", false)
        set(v) { p.edit().putBoolean("initialized", v).apply() }

    var settings: GuardSettings
        get() = GuardSettings(
            enabled = p.getBoolean("enabled", true),
            dailyLimitMin = p.getInt("limit", 60),
            bonusMin = p.getInt("bonus", 15),
            allowed = p.getStringSet("allowed", emptySet())?.toSet() ?: emptySet(),
        )
        set(v) {
            p.edit().putBoolean("enabled", v.enabled).putInt("limit", v.dailyLimitMin)
                .putInt("bonus", v.bonusMin).putStringSet("allowed", HashSet(v.allowed)).apply()
        }

    var usage: DayUsage
        get() = DayUsage(p.getString("day", "") ?: "", p.getLong("used", 0L), p.getLong("bonusMs", 0L))
        set(v) {
            p.edit().putString("day", v.day).putLong("used", v.usedMs).putLong("bonusMs", v.bonusMs).apply()
        }

    private fun bootCount(): Int =
        try { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1) } catch (_: Exception) { -1 }

    fun loadStopwatch(): Stopwatch {
        val sw = Stopwatch(p.getBoolean("sw_running", false), p.getLong("sw_start", 0L), p.getLong("sw_acc", 0L))
        if (sw.running && p.getInt("sw_boot", -2) != bootCount()) {
            val restored = Stopwatch.restoreAfterReboot(
                sw.accumulatedMs, p.getLong("sw_wall", System.currentTimeMillis()),
                System.currentTimeMillis(), SystemClock.elapsedRealtime(),
            )
            saveStopwatch(restored)
            return restored
        }
        return sw
    }

    fun saveStopwatch(sw: Stopwatch) {
        val wallStart = if (sw.running)
            System.currentTimeMillis() - (SystemClock.elapsedRealtime() - sw.startedAt) else 0L
        p.edit().putBoolean("sw_running", sw.running).putLong("sw_start", sw.startedAt)
            .putLong("sw_acc", sw.accumulatedMs).putLong("sw_wall", wallStart).putInt("sw_boot", bootCount()).apply()
    }
}

object BreakTimer {
    fun now() = SystemClock.elapsedRealtime()
    fun get(ctx: Context) = Store(ctx).loadStopwatch()
    fun toggle(ctx: Context) { val s = Store(ctx); s.saveStopwatch(s.loadStopwatch().toggle(now())) }
    fun reset(ctx: Context) { Store(ctx).saveStopwatch(Stopwatch()) }
}
