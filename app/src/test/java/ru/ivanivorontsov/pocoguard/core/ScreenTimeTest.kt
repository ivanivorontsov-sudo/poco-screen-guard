package ru.ivanivorontsov.pocoguard.core

import org.junit.Assert.*
import org.junit.Test

class ScreenTimeTest {
    private val M = ScreenTime.MINUTE

    @Test fun accumulatesActiveTime() {
        var u = DayUsage("2026-12-17")
        repeat(120) { u = ScreenTime.addActive(u, "2026-12-17", 1000L) }
        assertEquals(2 * M, u.usedMs)
    }

    @Test fun clampsHugeAndNegativeTicks() {
        val u = DayUsage("d")
        assertEquals(ScreenTime.MAX_TICK_MS, ScreenTime.addActive(u, "d", 10 * M).usedMs)
        assertEquals(0L, ScreenTime.addActive(u, "d", -5000L).usedMs)
    }

    @Test fun rolloverResetsUsageAndBonusOnNewDay() {
        val u = DayUsage("2026-12-16", 50 * M, 15 * M)
        val n = ScreenTime.addActive(u, "2026-12-17", 1000L)
        assertEquals("2026-12-17", n.day)
        assertEquals(1000L, n.usedMs)
        assertEquals(0L, n.bonusMs)
        assertSame(u, ScreenTime.rollover(u, "2026-12-16"))
    }

    @Test fun limitTriggersExactlyAtLimit() {
        val limit = 60
        assertFalse(ScreenTime.isLimitReached(true, limit, DayUsage("d", 60 * M - 1)))
        assertTrue(ScreenTime.isLimitReached(true, limit, DayUsage("d", 60 * M)))
        assertTrue(ScreenTime.isLimitReached(true, limit, DayUsage("d", 61 * M)))
    }

    @Test fun disabledNeverLocks() {
        assertFalse(ScreenTime.isLimitReached(false, 1, DayUsage("d", 999 * M)))
    }

    @Test fun tickingUpToLimitLocks() {
        var u = DayUsage("d")
        var lockedAt = -1
        for (s in 1..(31 * 60)) {
            u = ScreenTime.addActive(u, "d", 1000L)
            if (lockedAt < 0 && ScreenTime.isLimitReached(true, 30, u)) lockedAt = s
        }
        assertEquals(30 * 60, lockedAt)
    }

    @Test fun remainingNeverNegative() {
        assertEquals(10 * M, ScreenTime.remainingMs(60, DayUsage("d", 50 * M)))
        assertEquals(0L, ScreenTime.remainingMs(60, DayUsage("d", 70 * M)))
    }

    @Test fun bonusGivesExactlyBonusMinutesEvenWhenOverLimit() {
        val u = DayUsage("d", 70 * M) // перерасход 10 мин
        val b = ScreenTime.grantBonus(u, 60, 15)
        assertEquals(15 * M, ScreenTime.remainingMs(60, b))
        assertFalse(ScreenTime.isLimitReached(true, 60, b))
        val later = DayUsage("d", b.usedMs + 15 * M, b.bonusMs)
        assertTrue(ScreenTime.isLimitReached(true, 60, later))
        val b2 = ScreenTime.grantBonus(later, 60, 15)
        assertEquals(15 * M, ScreenTime.remainingMs(60, b2))
    }

    @Test fun reconcileTakesMaximum() {
        val u = DayUsage("d", 10 * M)
        assertEquals(20 * M, ScreenTime.reconcile(u, "d", 20 * M).usedMs)
        assertEquals(10 * M, ScreenTime.reconcile(u, "d", 5 * M).usedMs)
        assertEquals(5 * M, ScreenTime.reconcile(u, "next", 5 * M).usedMs)
    }
}

class ActiveTimeFromEventsTest {
    private val E = ActiveTimeFromEvents
    private fun ev(t: Int, ms: Long) = ActiveTimeFromEvents.Ev(t, ms)

    @Test fun simpleOnOff() {
        val evs = listOf(ev(E.SCREEN_INTERACTIVE, 100), ev(E.KEYGUARD_HIDDEN, 100), ev(E.SCREEN_NON_INTERACTIVE, 600))
        assertEquals(500L, E.activeMs(evs, 0, 1000))
    }

    @Test fun excludesLockScreenTime() {
        val evs = listOf(
            ev(E.SCREEN_INTERACTIVE, 100), ev(E.KEYGUARD_SHOWN, 100),
            ev(E.KEYGUARD_HIDDEN, 300), ev(E.SCREEN_NON_INTERACTIVE, 500),
        )
        assertEquals(200L, E.activeMs(evs, 0, 1000))
    }

    @Test fun screenOnSinceMidnightAndStillOn() {
        val evs = listOf(ev(E.SCREEN_NON_INTERACTIVE, 200), ev(E.SCREEN_INTERACTIVE, 700))
        assertEquals(200L + 300L, E.activeMs(evs, 0, 1000))
    }

    @Test fun noEventsGivesZero() {
        assertEquals(0L, E.activeMs(emptyList(), 0, 1000))
    }

    @Test fun unsortedAndIrrelevantEventsAreHandled() {
        val evs = listOf(ev(1, 50), ev(E.SCREEN_NON_INTERACTIVE, 400), ev(E.SCREEN_INTERACTIVE, 100), ev(2, 300))
        assertEquals(300L, E.activeMs(evs, 0, 1000))
    }
}
