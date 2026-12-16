package ru.ivanivorontsov.pocoguard.core

import org.junit.Assert.*
import org.junit.Test

class StopwatchTest {
    @Test fun startPauseResumeReset() {
        var s = Stopwatch()
        assertEquals(0L, s.elapsed(1000))
        s = s.start(1000)
        assertEquals(5000L, s.elapsed(6000))
        s = s.pause(6000)
        assertFalse(s.running)
        assertEquals(5000L, s.elapsed(100_000))
        s = s.start(200_000)
        assertEquals(8000L, s.elapsed(203_000))
        s = s.reset()
        assertEquals(Stopwatch(), s)
        assertEquals(0L, s.elapsed(999_999))
    }

    @Test fun doubleStartAndPauseAreIdempotent() {
        val s = Stopwatch().start(1000)
        assertSame(s, s.start(5000))
        val p = s.pause(3000)
        assertSame(p, p.pause(9000))
        assertEquals(2000L, p.elapsed(9000))
    }

    @Test fun toggle() {
        val s = Stopwatch().toggle(0)
        assertTrue(s.running)
        assertFalse(s.toggle(1000).running)
        assertEquals(1000L, s.toggle(1000).elapsed(50_000))
    }

    @Test fun clockGoingBackwardDoesNotGoNegative() {
        val s = Stopwatch().start(10_000)
        assertEquals(0L, s.elapsed(5000))
    }

    @Test fun restoreAfterReboot() {
        // До перезагрузки накоплено 60 с и запущено 2 мин назад по настенным часам
        val s = Stopwatch.restoreAfterReboot(60_000, startWall = 1_000_000, wallNow = 1_120_000, elapsedNow = 30_000)
        assertTrue(s.running)
        assertEquals(180_000L, s.elapsed(30_000))
        assertEquals(190_000L, s.elapsed(40_000))
    }

    @Test fun formatHms() {
        assertEquals("00:00:00", TimeFmt.hms(0))
        assertEquals("00:00:59", TimeFmt.hms(59_999))
        assertEquals("00:01:05", TimeFmt.hms(65_000))
        assertEquals("01:02:03", TimeFmt.hms(3_723_000))
        assertEquals("25:00:00", TimeFmt.hms(90_000_000))
        assertEquals("00:00:00", TimeFmt.hms(-5))
    }

    @Test fun formatHuman() {
        assertEquals("0 мин", TimeFmt.human(0))
        assertEquals("45 мин", TimeFmt.human(45 * 60_000L))
        assertEquals("1 ч 05 мин", TimeFmt.human(65 * 60_000L))
        assertEquals("2 ч 00 мин", TimeFmt.human(120 * 60_000L))
    }
}
