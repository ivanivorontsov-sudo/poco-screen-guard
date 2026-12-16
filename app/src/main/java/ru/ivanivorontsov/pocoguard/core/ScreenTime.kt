package ru.ivanivorontsov.pocoguard.core

/** Учёт экранного времени за один день. Все значения в миллисекундах. */
data class DayUsage(val day: String, val usedMs: Long = 0L, val bonusMs: Long = 0L)

object ScreenTime {
    const val MINUTE = 60_000L
    /** Защита от скачков: один тик не может добавить больше минуты (сон, перевод часов). */
    const val MAX_TICK_MS = 60_000L

    fun rollover(u: DayUsage, today: String): DayUsage = if (u.day == today) u else DayUsage(today)

    fun addActive(u: DayUsage, today: String, deltaMs: Long): DayUsage {
        val base = rollover(u, today)
        val d = deltaMs.coerceIn(0L, MAX_TICK_MS)
        return base.copy(usedMs = base.usedMs + d)
    }

    fun allowanceMs(limitMin: Int, u: DayUsage): Long = limitMin * MINUTE + u.bonusMs

    fun remainingMs(limitMin: Int, u: DayUsage): Long =
        (allowanceMs(limitMin, u) - u.usedMs).coerceAtLeast(0L)

    fun isLimitReached(enabled: Boolean, limitMin: Int, u: DayUsage): Boolean =
        enabled && u.usedMs >= allowanceMs(limitMin, u)

    /** Передышка: после неё остаётся ровно bonusMin минут, даже если лимит уже перерасходован. */
    fun grantBonus(u: DayUsage, limitMin: Int, bonusMin: Int): DayUsage {
        val over = (u.usedMs - limitMin * MINUTE).coerceAtLeast(0L)
        return u.copy(bonusMs = maxOf(u.bonusMs, over) + bonusMin * MINUTE)
    }

    /** Сверка с системной статистикой: берём большее, чтобы время не «терялось», если сервис был убит. */
    fun reconcile(u: DayUsage, today: String, statsMs: Long): DayUsage {
        val base = rollover(u, today)
        return base.copy(usedMs = maxOf(base.usedMs, statsMs))
    }
}

/** Подсчёт активного времени (экран включён и разблокирован) по событиям UsageStatsManager. */
object ActiveTimeFromEvents {
    const val SCREEN_INTERACTIVE = 15
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_SHOWN = 17
    const val KEYGUARD_HIDDEN = 18

    data class Ev(val type: Int, val time: Long)

    fun activeMs(events: List<Ev>, dayStart: Long, now: Long): Long {
        val sorted = events.filter { it.type in SCREEN_INTERACTIVE..KEYGUARD_HIDDEN }.sortedBy { it.time }
        var interactive = sorted.firstOrNull { it.type == SCREEN_INTERACTIVE || it.type == SCREEN_NON_INTERACTIVE }
            ?.type == SCREEN_NON_INTERACTIVE
        var keyguard = sorted.firstOrNull { it.type == KEYGUARD_SHOWN || it.type == KEYGUARD_HIDDEN }
            ?.type == KEYGUARD_HIDDEN
        var last = dayStart
        var total = 0L
        for (e in sorted) {
            val t = e.time.coerceIn(dayStart, now)
            if (interactive && !keyguard) total += t - last
            last = t
            when (e.type) {
                SCREEN_INTERACTIVE -> interactive = true
                SCREEN_NON_INTERACTIVE -> interactive = false
                KEYGUARD_SHOWN -> keyguard = true
                KEYGUARD_HIDDEN -> keyguard = false
            }
        }
        if (interactive && !keyguard && now > last) total += now - last
        return total
    }
}
