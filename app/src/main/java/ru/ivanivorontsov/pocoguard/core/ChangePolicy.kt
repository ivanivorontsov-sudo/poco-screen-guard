package ru.ivanivorontsov.pocoguard.core

data class GuardSettings(
    val enabled: Boolean = true,
    val dailyLimitMin: Int = 60,
    val bonusMin: Int = 15,
    val allowed: Set<String> = emptySet(),
)

/** Что считается ослаблением ограничений и требует 5-кратного подтверждения. */
object ChangePolicy {
    const val PHRASE = "Я осознанно подтверждаю изменение и понимаю последствия"
    const val MIN_LIMIT = 5
    const val MAX_LIMIT = 24 * 60
    const val MIN_BONUS = 5
    const val MAX_BONUS = 60

    fun clampLimit(min: Int) = min.coerceIn(MIN_LIMIT, MAX_LIMIT)
    fun clampBonus(min: Int) = min.coerceIn(MIN_BONUS, MAX_BONUS)

    fun weakeningReasons(
        old: GuardSettings,
        new: GuardSettings,
        labelOf: (String) -> String = { it },
    ): List<String> {
        val r = mutableListOf<String>()
        if (old.enabled && !new.enabled) r += "Выключение ограничителя"
        if (new.dailyLimitMin > old.dailyLimitMin)
            r += "Увеличение дневного лимита: ${old.dailyLimitMin} → ${new.dailyLimitMin} мин"
        if (new.bonusMin > old.bonusMin)
            r += "Увеличение передышки: ${old.bonusMin} → ${new.bonusMin} мин"
        val added = new.allowed - old.allowed
        if (added.isNotEmpty())
            r += "Новые разрешённые приложения: " + added.map(labelOf).sorted().joinToString(", ")
        return r
    }

    const val WAIT_MS = 10_000L
    const val WAIT_TIME_INCREASE_MS = 15_000L

    /** Ожидание перед каждым из 5 подтверждений: 15 с при увеличении времени, иначе 10 с. */
    fun confirmWaitMs(old: GuardSettings, new: GuardSettings): Long =
        if (new.dailyLimitMin > old.dailyLimitMin || new.bonusMin > old.bonusMin) WAIT_TIME_INCREASE_MS else WAIT_MS

    fun requiresConfirmation(old: GuardSettings, new: GuardSettings): Boolean =
        weakeningReasons(old, new).isNotEmpty()
}
