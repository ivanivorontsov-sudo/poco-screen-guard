package ru.ivanivorontsov.pocoguard.core

/** Секундомер перерыва. now — монотонное время (SystemClock.elapsedRealtime). */
data class Stopwatch(
    val running: Boolean = false,
    val startedAt: Long = 0L,
    val accumulatedMs: Long = 0L,
) {
    fun elapsed(now: Long): Long = accumulatedMs + if (running) (now - startedAt).coerceAtLeast(0L) else 0L
    fun start(now: Long): Stopwatch = if (running) this else copy(running = true, startedAt = now)
    fun pause(now: Long): Stopwatch = if (!running) this else Stopwatch(false, 0L, elapsed(now))
    fun toggle(now: Long): Stopwatch = if (running) pause(now) else start(now)
    fun reset(): Stopwatch = Stopwatch()

    companion object {
        /** После перезагрузки elapsedRealtime обнуляется: восстанавливаем по настенным часам. */
        fun restoreAfterReboot(accumulatedMs: Long, startWall: Long, wallNow: Long, elapsedNow: Long): Stopwatch {
            val runFor = (wallNow - startWall).coerceAtLeast(0L)
            return Stopwatch(true, elapsedNow - runFor, accumulatedMs)
        }
    }
}

object TimeFmt {
    private fun two(v: Long) = if (v < 10) "0$v" else v.toString()

    fun hms(ms: Long): String {
        val s = (ms.coerceAtLeast(0L)) / 1000
        return two(s / 3600) + ":" + two((s / 60) % 60) + ":" + two(s % 60)
    }

    fun human(ms: Long): String {
        val m = ms.coerceAtLeast(0L) / 60_000
        val h = m / 60
        val mm = m % 60
        return if (h > 0) "$h ч " + two(mm) + " мин" else "$mm мин"
    }
}
