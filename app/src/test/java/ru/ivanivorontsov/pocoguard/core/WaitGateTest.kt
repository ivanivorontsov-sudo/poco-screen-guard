package ru.ivanivorontsov.pocoguard.core

import org.junit.Assert.*
import org.junit.Test
import ru.ivanivorontsov.pocoguard.core.ConfirmationGate.Result

class WaitGateTest {
    private fun gate(w: Long) = ConfirmationGate(5, 450, 60_000, w).also { it.arm(0) }

    @Test fun tapsBeforeCountdownRejected() {
        val g = gate(10_000)
        assertEquals(10_000, g.remainingMs(0))
        assertEquals(Result.WAITING, g.tap(9_999))
        assertEquals(0, g.count)
        assertEquals(Result.STEP, g.tap(10_000))
        assertEquals(10_000, g.remainingMs(10_000))
        assertEquals(Result.WAITING, g.tap(15_000))
    }

    @Test fun fiveWaitsRequired() {
        val g = gate(10_000)
        var t = 0L
        repeat(4) { t += 10_000; assertEquals(Result.STEP, g.tap(t)) }
        t += 10_000
        assertEquals(Result.COMPLETED, g.tap(t))
        assertEquals(50_000L, t)
    }

    @Test fun spamCannotFinishEarly() {
        val g = gate(15_000)
        var t = 0L
        while (t < 74_000) { g.tap(t); t += 100 }
        assertFalse(g.isComplete)
        assertEquals(4, g.count)
    }

    @Test fun resetRestartsCountdown() {
        val g = gate(10_000)
        g.tap(10_000); g.tap(20_000)
        g.reset(); g.arm(21_000)
        assertEquals(0, g.count)
        assertEquals(Result.WAITING, g.tap(25_000))
        assertEquals(Result.STEP, g.tap(31_000))
    }

    @Test fun unarmedTapArmsInsteadOfCounting() {
        val g = ConfirmationGate(5, 450, 60_000, 10_000)
        assertEquals(Result.WAITING, g.tap(100))
        assertEquals(Result.STEP, g.tap(10_100))
    }

    @Test fun waitDependsOnChange() {
        val o = GuardSettings()
        assertEquals(15_000, ChangePolicy.confirmWaitMs(o, o.copy(dailyLimitMin = 90)))
        assertEquals(15_000, ChangePolicy.confirmWaitMs(o, o.copy(bonusMin = 30)))
        assertEquals(10_000, ChangePolicy.confirmWaitMs(o, o.copy(dailyLimitMin = 30)))
        assertEquals(10_000, ChangePolicy.confirmWaitMs(o, o.copy(enabled = false)))
    }
}
