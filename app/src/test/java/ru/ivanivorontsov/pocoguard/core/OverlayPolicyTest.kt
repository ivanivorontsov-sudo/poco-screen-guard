package ru.ivanivorontsov.pocoguard.core

import org.junit.Assert.*
import org.junit.Test

class OverlayPolicyTest {
    private val allowed = setOf("ru.yandex.yandexmaps", "com.whatsapp")
    private val always = setOf("com.android.incallui", "com.miui.dialer")
    private val neutral = setOf("ru.ivanivorontsov.pocoguard", "com.android.systemui", "com.google.android.inputmethod.latin")

    private fun d(locked: Boolean, fg: String?, hidden: Boolean = false) =
        OverlayPolicy.decide(locked, fg, hidden, allowed, always, neutral)

    @Test fun notLockedAlwaysHides() {
        assertEquals(OverlayAction.HIDE, d(false, "com.miui.home"))
        assertEquals(OverlayAction.HIDE, d(false, null))
    }

    @Test fun lockedLauncherShows() {
        assertEquals(OverlayAction.SHOW, d(true, "com.miui.home"))
        assertEquals(OverlayAction.SHOW, d(true, "com.miui.home", hidden = true))
    }

    @Test fun lockedUnknownForegroundShows() {
        assertEquals(OverlayAction.SHOW, d(true, null))
    }

    @Test fun lockedForbiddenAppShows() {
        assertEquals(OverlayAction.SHOW, d(true, "com.google.android.youtube", hidden = true))
        assertEquals(OverlayAction.SHOW, d(true, "com.android.settings"))
    }

    @Test fun allowedAndAlwaysAllowedHide() {
        assertEquals(OverlayAction.HIDE, d(true, "com.whatsapp"))
        assertEquals(OverlayAction.HIDE, d(true, "com.android.incallui"))
    }

    @Test fun neutralKeepsAllowedSessionButShowsOtherwise() {
        // клавиатура или шторка внутри разрешённого приложения — не мигаем
        assertEquals(OverlayAction.KEEP, d(true, "com.google.android.inputmethod.latin", hidden = true))
        // лимит только что закончился, пока была открыта шторка — показываем
        assertEquals(OverlayAction.SHOW, d(true, "com.android.systemui", hidden = false))
    }

    @Test fun allowedSessionFlowReturnsToBlackOnExit() {
        var hidden = false
        fun step(fg: String): OverlayAction {
            val a = OverlayPolicy.decide(true, fg, hidden, allowed, always, neutral)
            if (a == OverlayAction.SHOW) hidden = false
            if (a == OverlayAction.HIDE) hidden = true
            return a
        }
        assertEquals(OverlayAction.SHOW, step("com.miui.home"))
        assertEquals(OverlayAction.HIDE, step("ru.yandex.yandexmaps"))
        assertEquals(OverlayAction.KEEP, step("com.google.android.inputmethod.latin"))
        assertEquals(OverlayAction.HIDE, step("com.whatsapp"))
        assertEquals(OverlayAction.SHOW, step("com.miui.home"))
        assertFalse(hidden)
    }

    @Test fun effectiveAllowedFiltersUninstalledAndExcluded() {
        val selected = setOf("a", "b", "launcher", "gone", "com.android.settings")
        val installed = setOf("a", "b", "launcher", "com.android.settings", "c")
        val excluded = setOf("launcher", "com.android.settings")
        assertEquals(setOf("a", "b"), OverlayPolicy.effectiveAllowed(selected, installed, excluded))
    }

    @Test fun selectableExcludesLaunchersAndSelf() {
        val res = OverlayPolicy.selectable(listOf("a", "self", "home", "b", "a"), setOf("self", "home"))
        assertEquals(listOf("a", "b"), res)
    }
}
