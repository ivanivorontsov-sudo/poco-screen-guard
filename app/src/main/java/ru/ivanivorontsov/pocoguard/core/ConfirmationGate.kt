package ru.ivanivorontsov.pocoguard.core

/**
 * N-кратное подтверждение. Перед каждым нажатием нужно выждать waitMs (по монотонным часам,
 * elapsedRealtime). Слишком быстрые нажатия не засчитываются, долгая пауза сбрасывает прогресс.
 */
class ConfirmationGate(
    val required: Int = 5,
    val minIntervalMs: Long = 400L,
    val idleResetMs: Long = 20_000L,
    val waitMs: Long = 0L,
) {
    enum class Result { STEP, TOO_FAST, WAITING, COMPLETED, ALREADY_DONE }

    var count: Int = 0
        private set
    private var lastTap: Long? = null
    /** Момент, с которого разрешено следующее нажатие (null — ожидание ещё не запущено). */
    private var readyAt: Long? = null

    val isComplete: Boolean get() = count >= required

    /** Запускает ожидание перед первым нажатием. */
    fun arm(now: Long) { if (waitMs > 0 && readyAt == null) readyAt = now + waitMs }

    /** Сколько ещё ждать до следующего нажатия, мс. */
    fun remainingMs(now: Long): Long {
        if (isComplete || waitMs <= 0) return 0
        val r = readyAt ?: return waitMs
        return (r - now).coerceIn(0, waitMs)
    }

    fun tap(now: Long): Result {
        if (isComplete) return Result.ALREADY_DONE
        if (waitMs > 0) {
            val r = readyAt
            if (r == null) { arm(now); return Result.WAITING }
            if (now < r) return Result.WAITING
        }
        val last = lastTap
        if (last != null) {
            val dt = now - last
            if (dt in 0 until minIntervalMs) return Result.TOO_FAST
            if (dt > idleResetMs + waitMs) count = 0
        }
        lastTap = now
        count++
        if (waitMs > 0) readyAt = if (isComplete) null else now + waitMs
        return if (isComplete) Result.COMPLETED else Result.STEP
    }

    /** Сбрасывает прогресс, если пользователь слишком долго не нажимал. Возвращает true, если сброс был. */
    fun expireIfIdle(now: Long): Boolean {
        val last = lastTap ?: return false
        if (count in 1 until required && now - last > idleResetMs + waitMs) {
            reset(); arm(now); return true
        }
        return false
    }

    fun reset() {
        count = 0
        lastTap = null
        readyAt = null
    }

    fun progressLabel(): String = "нажато $count из $required"
}
