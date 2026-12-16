package ru.ivanivorontsov.pocoguard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent

/** Мгновенно узнаёт, какое приложение на экране, и держит чёрный экран поверх неразрешённых. */
class GuardAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
        GuardService.start(this)
        Engine.evaluate(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (!GuardService.running) GuardService.start(this)
        Engine.onForeground(this, pkg)
        if (pkg == "com.android.systemui" && OverlayController.isShowing && !Engine.hiddenForAllowed &&
            Engine.isLocked(this) && Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        gone()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        gone()
        super.onDestroy()
    }

    private fun gone() {
        if (instance === this) {
            instance = null
            OverlayController.onAccessibilityGone(applicationContext)
        }
    }

    companion object {
        @Volatile var instance: GuardAccessibilityService? = null
    }
}
