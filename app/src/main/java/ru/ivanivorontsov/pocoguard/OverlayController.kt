package ru.ivanivorontsov.pocoguard

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ru.ivanivorontsov.pocoguard.core.ConfirmationGate
import ru.ivanivorontsov.pocoguard.core.ScreenTime
import ru.ivanivorontsov.pocoguard.core.TimeFmt

/**
 * Чёрный экран — это окно WindowManager, а не Activity: его не убирают «Домой», «Назад» и «Недавние»,
 * и для него не нужен запуск Activity из фона (на HyperOS он режется разрешением «Всплывающие окна в фоне»).
 * Если служба спец. возможностей включена — окно TYPE_ACCESSIBILITY_OVERLAY (выше обычных оверлеев),
 * иначе TYPE_APPLICATION_OVERLAY.
 */
object OverlayController {
    private var root: View? = null
    private var wm: WindowManager? = null
    private var viaA11y = false
    private val gate = ConfirmationGate(required = 5, minIntervalMs = 450L, idleResetMs = 60_000L, waitMs = 10_000L)
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { val c = confirmBtn ?: return; renderGate(c.context, null, keepHint = true); ticker.postDelayed(this, 250) } }

    private var usageText: TextView? = null
    private var swText: TextView? = null
    private var swToggle: TextView? = null
    private var confirmBtn: TextView? = null
    private var hintText: TextView? = null

    val isShowing: Boolean get() = root != null

    private class Root(ctx: Context) : FrameLayout(ctx) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
            return super.dispatchKeyEvent(event)
        }
    }

    fun show(ctx: Context) {
        val a11y = GuardAccessibilityService.instance
        if (root != null) {
            if (a11y != null && !viaA11y) hide() else { updateDynamic(ctx); return }
        }
        val host: Context
        val type: Int
        when {
            a11y != null -> { host = a11y; type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY }
            Settings.canDrawOverlays(ctx) -> { host = ctx.applicationContext; type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY }
            else -> return
        }
        if (!attach(host, type) && type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY &&
            Settings.canDrawOverlays(ctx)) {
            attach(ctx.applicationContext, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        }
    }

    private fun attach(host: Context, type: Int): Boolean {
        val w = host.getSystemService(WindowManager::class.java) ?: return false
        gate.reset()
        gate.arm(SystemClock.elapsedRealtime())
        val view = build(host)
        ticker.removeCallbacks(tick); ticker.post(tick)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        return try {
            w.addView(view, lp)
            root = view; wm = w
            viaA11y = type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            hideBars(view)
            updateDynamic(host)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun hideBars(v: View) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                v.windowInsetsController?.let {
                    it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                v.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            }
        } catch (_: Exception) {}
    }

    fun hide() {
        val r = root ?: return
        try { wm?.removeViewImmediate(r) } catch (_: Exception) {}
        root = null; wm = null; viaA11y = false
        ticker.removeCallbacks(tick)
        usageText = null; swText = null; swToggle = null; confirmBtn = null; hintText = null
        gate.reset()
    }

    /** Служба спец. возможностей отключена — её окно исчезнет, переносим экран в обычный оверлей. */
    fun onAccessibilityGone(ctx: Context) {
        if (viaA11y) {
            hide()
            Engine.evaluate(ctx.applicationContext)
        }
    }

    fun updateDynamic(ctx: Context) {
        if (root == null) return
        val st = Store(ctx)
        val s = st.settings
        val u = ScreenTime.rollover(st.usage, Engine.today())
        usageText?.text = if (Engine.testMode) "Пробный показ. Лимит не тратится."
            else "Сегодня: " + TimeFmt.human(u.usedMs) + " из лимита " + TimeFmt.human(ScreenTime.allowanceMs(s.dailyLimitMin, u))
        val sw = st.loadStopwatch()
        swText?.text = TimeFmt.hms(sw.elapsed(SystemClock.elapsedRealtime()))
        swToggle?.text = if (sw.running) "Пауза" else "Старт"
        if (gate.expireIfIdle(SystemClock.elapsedRealtime())) renderGate(ctx, "Прогресс сброшен из-за паузы. Начните заново.")
    }

    private fun renderGate(ctx: Context, hint: String? = null, keepHint: Boolean = false) {
        val left = gate.remainingMs(SystemClock.elapsedRealtime())
        confirmBtn?.apply {
            isEnabled = left <= 0; alpha = if (left > 0) 0.5f else 1f
            text = if (left > 0) "Подождите " + ((left + 999) / 1000) + " с\n(" + gate.progressLabel() + ")"
                else "Да, я согласен\n(" + gate.progressLabel() + ")"
        }
        if (keepHint) return
        val bonus = Store(ctx).settings.bonusMin
        hintText?.text = hint ?: if (Engine.testMode) "5 нажатий (перед каждым 10 секунд) закроют пробный экран."
            else "5 нажатий, перед каждым — 10 секунд ожидания. Затем передышка $bonus мин."
    }

    private fun build(ctx: Context): View {
        val d = { v: Int -> Ui.dp(ctx, v) }
        val root = Root(ctx).apply { setBackgroundColor(Ui.BG); isFocusable = true; isFocusableInTouchMode = true }
        val col = Ui.vbox(ctx).apply { setPadding(d(20), d(36), d(20), d(20)) }
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        col.addView(Ui.text(ctx, "Время вышло", 30f, Ui.TEXT, true))
        usageText = Ui.text(ctx, "", 15f, Ui.MUTED).also { col.addView(it, Ui.lp(ctx, top = 4)) }

        // Секундомер перерыва
        val swCard = Ui.card(ctx)
        swCard.addView(Ui.text(ctx, "Секундомер перерыва", 14f, Ui.MUTED))
        swText = Ui.text(ctx, "00:00:00", 40f, Ui.ACCENT, true).also { swCard.addView(it) }
        val swRow = Ui.hbox(ctx)
        swToggle = Ui.button(ctx, "Старт") { BreakTimer.toggle(ctx); updateDynamic(ctx) }.also { swRow.addView(it, Ui.weighted(ctx)) }
        swRow.addView(Ui.button(ctx, "Сброс") { BreakTimer.reset(ctx); updateDynamic(ctx) }, Ui.weighted(ctx, 0))
        swCard.addView(swRow, Ui.lp(ctx, top = 6))
        col.addView(swCard, Ui.lp(ctx, top = 16))

        col.addView(Ui.text(ctx, "Доступные приложения", 14f, Ui.MUTED), Ui.lp(ctx, top = 16))
        val scroll = ScrollView(ctx)
        val list = Ui.vbox(ctx)
        scroll.addView(list)
        val apps = Apps.overlayList(ctx, Store(ctx).settings.allowed)
        if (apps.isEmpty()) list.addView(Ui.text(ctx, "Нет выбранных приложений. Их можно добавить в настройках.", 15f, Ui.MUTED))
        for (a in apps) list.addView(appRow(ctx, a), Ui.lp(ctx, top = 6))
        col.addView(scroll, Ui.lp(ctx, h = 0, top = 6, weight = 1f))

        confirmBtn = Ui.button(ctx, "", Ui.CONFIRM) { onConfirmTap(ctx) }.apply { textSize = 18f; minHeight = d(72) }
        col.addView(confirmBtn, Ui.lp(ctx, top = 12))
        hintText = Ui.text(ctx, "", 13f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        col.addView(hintText, Ui.lp(ctx, top = 6))
        renderGate(ctx)
        return root
    }

    private fun appRow(ctx: Context, a: Apps.Entry): View {
        val d = { v: Int -> Ui.dp(ctx, v) }
        val row = Ui.hbox(ctx).apply {
            background = Ui.rounded(Ui.CARD, d(12).toFloat(), 0xFF263238.toInt(), ctx)
            setPadding(d(12), d(10), d(12), d(10))
            minimumHeight = d(56)
            isClickable = true
        }
        val icon = ImageView(ctx).apply { Apps.icon(ctx, a.pkg)?.let { setImageDrawable(it) } }
        row.addView(icon, LinearLayout.LayoutParams(d(36), d(36)))
        row.addView(Ui.text(ctx, a.label, 17f).apply { setPadding(d(12), 0, 0, 0) })
        row.setOnClickListener { openAllowed(ctx, a.pkg) }
        return row
    }

    private fun openAllowed(ctx: Context, pkg: String) {
        val launch = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            ctx.startActivity(launch) // окно стража видимо — запуск разрешён и на HyperOS
            Engine.enterAllowed(pkg)
            hide()
        } catch (_: Exception) {
            hintText?.text = "Не удалось открыть приложение"
        }
    }

    private fun onConfirmTap(ctx: Context) {
        when (gate.tap(SystemClock.elapsedRealtime())) {
            ConfirmationGate.Result.TOO_FAST -> renderGate(ctx, "Слишком быстро — нажмите ещё раз спокойно.")
            ConfirmationGate.Result.WAITING -> renderGate(ctx, "Ещё рано — дождитесь конца отсчёта.")
            ConfirmationGate.Result.STEP -> renderGate(ctx)
            ConfirmationGate.Result.COMPLETED -> Engine.grantBreak(ctx)
            ConfirmationGate.Result.ALREADY_DONE -> {}
        }
    }
}
