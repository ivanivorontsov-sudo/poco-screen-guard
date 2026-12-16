package ru.ivanivorontsov.pocoguard.core

/**
 * N-кратное подтверждение. Слишком быстрые повторные нажатия (двойной тап) не засчитываются,
 * долгая пауза сбрасывает прогресс.
 */
class ConfirmationGate(
    val required: Int = 5,
    val minIntervalMs: Long = 400L,
    val idleResetMs: Long = 20_000L,
) {
    enum class Result { STEP, TOO_FAST, COMPLETED, ALREADY_DONE }

    var count: Int = 0
        private set
    private var lastTap: Long? = null

    val isComplete: Boolean get() = count >= required

    fun tap(now: Long): Result {
        if (isComplete) return Result.ALREADY_DONE
        val last = lastTap
        if (last != null) {
            val dt = now - last
            if (dt in 0 until minIntervalMs) return Result.TOO_FAST
            if (dt > idleResetMs) count = 0
        }
        lastTap = now
        count++
        return if (isComplete) Result.COMPLETED else Result.STEP
    }

    /** Сбрасывает прогресс, если пользователь слишком долго не нажимал. Возвращает true, если сброс был. */
    fun expireIfIdle(now: Long): Boolean {
        val last = lastTap ?: return false
        if (count in 1 until required && now - last > idleResetMs) {
            reset(); return true
        }
        return false
    }

    fun reset() {
        count = 0
        lastTap = null
    }

    fun progressLabel(): String = "нажато $count из $required"
}
