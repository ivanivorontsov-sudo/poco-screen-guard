package ru.ivanivorontsov.pocoguard

import android.app.Activity
import android.app.Dialog
import android.os.SystemClock
import android.view.Gravity
import android.widget.ScrollView
import ru.ivanivorontsov.pocoguard.core.ChangePolicy
import ru.ivanivorontsov.pocoguard.core.ConfirmationGate

/** Барьер от импульсивного ослабления: 5 раз подтвердить фразу. */
object ConfirmDialog {
    fun show(a: Activity, reasons: List<String>, onConfirmed: () -> Unit) {
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val gate = ConfirmationGate(required = 5, minIntervalMs = 600L, idleResetMs = 30_000L)
        val col = Ui.vbox(a).apply {
            setBackgroundColor(Ui.BG)
            val p = Ui.dp(a, 20); setPadding(p, Ui.dp(a, 40), p, p)
        }
        col.addView(Ui.text(a, "Вы ослабляете ограничения", 24f, Ui.WARN, true))
        col.addView(Ui.text(a, reasons.joinToString("\n") { "• $it" }, 16f), Ui.lp(a, top = 12))
        col.addView(Ui.text(a, "Чтобы сохранить, нажмите кнопку 5 раз подряд. Не спешите: подумайте, точно ли это нужно.", 15f, Ui.MUTED), Ui.lp(a, top = 16))
        val step = Ui.text(a, "Шаг 1 из 5", 20f, Ui.ACCENT, true).apply { gravity = Gravity.CENTER }
        col.addView(step, Ui.lp(a, top = 20))
        val btn = Ui.button(a, "«" + ChangePolicy.PHRASE + "»", Ui.CONFIRM) {}.apply { textSize = 17f; minHeight = Ui.dp(a, 88) }
        col.addView(btn, Ui.lp(a, top = 10))
        val note = Ui.text(a, "", 14f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        col.addView(note, Ui.lp(a, top = 6))
        col.addView(Ui.button(a, "Отмена — ничего не менять") { d.dismiss() }, Ui.lp(a, top = 24))
        btn.setOnClickListener {
            val now = SystemClock.elapsedRealtime()
            if (gate.expireIfIdle(now)) note.text = "Прогресс сброшен из-за паузы."
            when (gate.tap(now)) {
                ConfirmationGate.Result.TOO_FAST -> note.text = "Слишком быстро — нажмите ещё раз спокойно."
                ConfirmationGate.Result.STEP -> { step.text = "Шаг " + (gate.count + 1) + " из 5"; note.text = "Подтверждено: " + gate.count + " из 5" }
                ConfirmationGate.Result.COMPLETED -> { d.dismiss(); onConfirmed() }
                ConfirmationGate.Result.ALREADY_DONE -> {}
            }
        }
        d.setContentView(ScrollView(a).apply { setBackgroundColor(Ui.BG); addView(col) })
        d.setCancelable(true)
        d.show()
    }
}
