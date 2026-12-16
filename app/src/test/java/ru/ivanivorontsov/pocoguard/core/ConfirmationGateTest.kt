package ru.ivanivorontsov.pocoguard.core

import org.junit.Assert.*
import org.junit.Test
import ru.ivanivorontsov.pocoguard.core.ConfirmationGate.Result

class ConfirmationGateTest {
    @Test fun fiveSlowTapsComplete() {
        val g = ConfirmationGate(5, 400, 20_000)
        val results = (0 until 5).map { g.tap(1000L + it * 1000L) }
        assertEquals(listOf(Result.STEP, Result.STEP, Result.STEP, Result.STEP, Result.COMPLETED), results)
        assertTrue(g.isComplete)
        assertEquals(Result.ALREADY_DONE, g.tap(10_000))
        assertEquals(5, g.count)
    }

    @Test fun progressLabelShowsSteps() {
        val g = ConfirmationGate(5)
        assertEquals("нажато 0 из 5", g.progressLabel())
        g.tap(0); g.tap(1000)
        assertEquals("нажато 2 из 5", g.progressLabel())
    }

    @Test fun doubleTapCountsOnce() {
        val g = ConfirmationGate(5, 400, 20_000)
        assertEquals(Result.STEP, g.tap(1000))
        assertEquals(Result.TOO_FAST, g.tap(1100))
        assertEquals(Result.TOO_FAST, g.tap(1399))
        assertEquals(1, g.count)
        assertEquals(Result.STEP, g.tap(1400))
        assertEquals(2, g.count)
    }

    @Test fun rapidTappingCannotFinish() {
        val g = ConfirmationGate(5, 400, 20_000)
        for (i in 0 until 20) g.tap(1000L + i * 50L) // 20 тапов за секунду
        assertFalse(g.isComplete)
        assertEquals(3, g.count)
    }

    @Test fun longPauseResetsProgress() {
        val g = ConfirmationGate(5, 400, 20_000)
        g.tap(0); g.tap(1000); g.tap(2000)
        assertEquals(3, g.count)
        assertEquals(Result.STEP, g.tap(2000 + 20_001))
        assertEquals(1, g.count)
    }

    @Test fun expireIfIdle() {
        val g = ConfirmationGate(5, 400, 20_000)
        assertFalse(g.expireIfIdle(100_000))
        g.tap(0); g.tap(1000)
        assertFalse(g.expireIfIdle(5000))
        assertTrue(g.expireIfIdle(1000 + 20_001))
        assertEquals(0, g.count)
    }

    @Test fun resetOnLeave() {
        val g = ConfirmationGate(5)
        g.tap(0); g.tap(1000); g.tap(2000); g.tap(3000)
        g.reset()
        assertEquals(0, g.count)
        assertEquals(Result.STEP, g.tap(3100)) // после сброса нет защиты от «быстрого» тапа
    }
}
