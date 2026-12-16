package ru.ivanivorontsov.pocoguard.core

import org.junit.Assert.*
import org.junit.Test

class ChangePolicyTest {
    private val base = GuardSettings(true, 60, 15, setOf("phone", "sms"))

    @Test fun phraseIsExact() {
        assertEquals("Я осознанно подтверждаю изменение и понимаю последствия", ChangePolicy.PHRASE)
    }

    @Test fun increasingLimitRequiresConfirmation() {
        val n = base.copy(dailyLimitMin = 90)
        assertTrue(ChangePolicy.requiresConfirmation(base, n))
        assertEquals(listOf("Увеличение дневного лимита: 60 → 90 мин"), ChangePolicy.weakeningReasons(base, n))
    }

    @Test fun decreasingLimitIsImmediate() {
        assertFalse(ChangePolicy.requiresConfirmation(base, base.copy(dailyLimitMin = 30)))
    }

    @Test fun addingAllowedAppRequiresConfirmation() {
        val n = base.copy(allowed = base.allowed + "youtube")
        val r = ChangePolicy.weakeningReasons(base, n) { if (it == "youtube") "YouTube" else it }
        assertEquals(listOf("Новые разрешённые приложения: YouTube"), r)
    }

    @Test fun removingAllowedAppIsImmediate() {
        assertFalse(ChangePolicy.requiresConfirmation(base, base.copy(allowed = setOf("phone"))))
    }

    @Test fun swappingAppsStillRequiresConfirmation() {
        assertTrue(ChangePolicy.requiresConfirmation(base, base.copy(allowed = setOf("phone", "game"))))
    }

    @Test fun disablingRequiresConfirmationEnablingDoesNot() {
        assertTrue(ChangePolicy.requiresConfirmation(base, base.copy(enabled = false)))
        val off = base.copy(enabled = false)
        assertFalse(ChangePolicy.requiresConfirmation(off, base))
    }

    @Test fun biggerBonusRequiresConfirmationSmallerDoesNot() {
        assertTrue(ChangePolicy.requiresConfirmation(base, base.copy(bonusMin = 30)))
        assertFalse(ChangePolicy.requiresConfirmation(base, base.copy(bonusMin = 5)))
    }

    @Test fun multipleReasonsListed() {
        val n = base.copy(enabled = false, dailyLimitMin = 120, allowed = base.allowed + "x")
        assertEquals(3, ChangePolicy.weakeningReasons(base, n).size)
    }

    @Test fun noChangeNoConfirmation() {
        assertFalse(ChangePolicy.requiresConfirmation(base, base.copy()))
    }

    @Test fun clamps() {
        assertEquals(5, ChangePolicy.clampLimit(0))
        assertEquals(1440, ChangePolicy.clampLimit(5000))
        assertEquals(5, ChangePolicy.clampBonus(-5))
        assertEquals(60, ChangePolicy.clampBonus(90))
    }
}
