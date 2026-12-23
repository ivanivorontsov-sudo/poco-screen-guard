package ru.ivanivorontsov.pocoguard

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import ru.ivanivorontsov.pocoguard.core.ChangePolicy
import ru.ivanivorontsov.pocoguard.core.GuardSettings
import ru.ivanivorontsov.pocoguard.core.ScreenTime
import ru.ivanivorontsov.pocoguard.core.TimeFmt

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var draft: GuardSettings
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var statusText: TextView
    private lateinit var remainText: TextView
    private lateinit var swText: TextView
    private lateinit var swToggle: TextView
    private lateinit var limitText: TextView
    private lateinit var bonusText: TextView
    private lateinit var enabledSwitch: Switch
    private lateinit var appsText: TextView
    private lateinit var dirtyText: TextView
    private lateinit var permBox: LinearLayout

    private val refresher = object : Runnable {
        override fun run() { renderLive(); handler.postDelayed(this, 500L) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        if (!store.initialized) {
            store.settings = GuardSettings(allowed = Apps.defaultAllowed(this))
            store.initialized = true
        }
        draft = store.settings
        setContentView(buildUi())
    }

    override fun onResume() {
        super.onResume()
        GuardService.start(this)
        renderAll()
        handler.post(refresher)
        Engine.evaluate(this)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun d(v: Int) = Ui.dp(this, v)

    private fun buildUi(): View {
        val col = Ui.vbox(this).apply { setPadding(d(16), d(24), d(16), d(32)) }
        col.addView(Ui.text(this, "Экранный страж", 26f, Ui.TEXT, true))
        col.addView(Ui.text(this, "Дневной лимит экрана для Xiaomi Poco (HyperOS)", 14f, Ui.MUTED))

        // Сегодня
        val today = Ui.card(this)
        statusText = Ui.text(this, "", 16f).also { today.addView(it) }
        remainText = Ui.text(this, "", 28f, Ui.ACCENT, true).also { today.addView(it, Ui.lp(this, top = 4)) }
        col.addView(today, Ui.lp(this, top = 16))

        // Секундомер
        val sw = Ui.card(this)
        sw.addView(Ui.text(this, "Секундомер перерыва", 14f, Ui.MUTED))
        swText = Ui.text(this, "00:00:00", 42f, Ui.TEXT, true).also { sw.addView(it) }
        val swRow = Ui.hbox(this)
        swToggle = Ui.button(this, "Старт") { BreakTimer.toggle(this); renderLive() }.also { swRow.addView(it, Ui.weighted(this)) }
        swRow.addView(Ui.button(this, "Сброс") { BreakTimer.reset(this); renderLive() }, Ui.weighted(this, 0))
        sw.addView(swRow, Ui.lp(this, top = 6))
        col.addView(sw, Ui.lp(this, top = 12))

        // Настройки
        val st = Ui.card(this)
        st.addView(Ui.text(this, "Настройки", 18f, Ui.TEXT, true))
        st.addView(Ui.text(this, "Уменьшать лимит и убирать приложения можно сразу. Увеличение лимита, новые разрешённые приложения и выключение требуют 5 подтверждений.", 13f, Ui.MUTED), Ui.lp(this, top = 4))

        st.addView(Ui.text(this, "Дневной лимит", 14f, Ui.MUTED), Ui.lp(this, top = 12))
        val limRow = Ui.hbox(this)
        limRow.addView(Ui.button(this, "−15") { changeLimit(-15) }, Ui.weighted(this))
        limitText = Ui.text(this, "", 22f, Ui.TEXT, true).apply { gravity = Gravity.CENTER }
        limRow.addView(limitText, Ui.weighted(this, 6).apply { weight = 1.6f })
        limRow.addView(Ui.button(this, "+15") { changeLimit(15) }, Ui.weighted(this, 0))
        st.addView(limRow, Ui.lp(this, top = 4))
        val presets = Ui.hbox(this)
        for ((i, m) in listOf(30, 60, 90, 120, 180).withIndex()) {
            presets.addView(Ui.button(this, if (m < 60) "$m м" else "${m / 60}" + (if (m % 60 == 0) " ч" else ",5 ч")) {
                draft = draft.copy(dailyLimitMin = m); renderDraft()
            }.apply { textSize = 14f; setPadding(d(4), 0, d(4), 0) }, Ui.weighted(this, if (i == 4) 0 else 4))
        }
        st.addView(presets, Ui.lp(this, top = 6))

        st.addView(Ui.text(this, "Передышка после 5 × «Да, я согласен»", 14f, Ui.MUTED), Ui.lp(this, top = 14))
        val bonRow = Ui.hbox(this)
        bonRow.addView(Ui.button(this, "−5") { draft = draft.copy(bonusMin = ChangePolicy.clampBonus(draft.bonusMin - 5)); renderDraft() }, Ui.weighted(this))
        bonusText = Ui.text(this, "", 20f, Ui.TEXT, true).apply { gravity = Gravity.CENTER }
        bonRow.addView(bonusText, Ui.weighted(this, 6).apply { weight = 1.6f })
        bonRow.addView(Ui.button(this, "+5") { draft = draft.copy(bonusMin = ChangePolicy.clampBonus(draft.bonusMin + 5)); renderDraft() }, Ui.weighted(this, 0))
        st.addView(bonRow, Ui.lp(this, top = 4))

        enabledSwitch = Switch(this).apply {
            text = "Ограничитель включён"; textSize = 16f; setTextColor(Ui.TEXT)
            setOnCheckedChangeListener { _, c -> if (draft.enabled != c) { draft = draft.copy(enabled = c); renderDraft() } }
        }
        st.addView(enabledSwitch, Ui.lp(this, top = 14))

        appsText = Ui.text(this, "", 15f).also { st.addView(it, Ui.lp(this, top = 14)) }
        st.addView(Ui.button(this, "Выбрать разрешённые приложения") { pickApps() }, Ui.lp(this, top = 6))

        dirtyText = Ui.text(this, "", 14f, Ui.WARN).also { st.addView(it, Ui.lp(this, top = 12)) }
        val saveRow = Ui.hbox(this)
        saveRow.addView(Ui.button(this, "Сохранить", 0xFF1B5E20.toInt()) { save() }, Ui.weighted(this))
        saveRow.addView(Ui.button(this, "Отменить правки") { draft = store.settings; renderDraft() }, Ui.weighted(this, 0))
        st.addView(saveRow, Ui.lp(this, top = 6))
        col.addView(st, Ui.lp(this, top = 12))

        // Мастер разрешений
        val pc = Ui.card(this)
        pc.addView(Ui.text(this, "Настройка для Xiaomi Poco (HyperOS)", 18f, Ui.TEXT, true))
        permBox = Ui.vbox(this).also { pc.addView(it, Ui.lp(this, top = 6)) }
        col.addView(pc, Ui.lp(this, top = 12))

        col.addView(Ui.button(this, "Показать пробный чёрный экран") {
            if (!Perms.overlay(this) && !Perms.accessibility(this))
                toast("Сначала дайте разрешение «Поверх других окон» или включите службу")
            else Engine.showTest(this)
        }, Ui.lp(this, top = 16))
        col.addView(Ui.text(this, "Без интернета, без рекламы и телеметрии. Все данные остаются на телефоне.", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }, Ui.lp(this, top = 12))

        return ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col) }
    }

    private fun changeLimit(delta: Int) {
        val cur = draft.dailyLimitMin
        val next = if (delta < 0 && cur <= 15) cur - 5 else if (delta > 0 && cur < 15) cur + 5 else cur + delta
        draft = draft.copy(dailyLimitMin = ChangePolicy.clampLimit(next)); renderDraft()
    }

    private fun pickApps() {
        Thread {
            val list = Apps.selectable(this)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val labels = list.map { it.label }.toTypedArray()
                val checked = BooleanArray(list.size) { list[it].pkg in draft.allowed }
                AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Разрешённые приложения")
                    .setMultiChoiceItems(labels, checked) { _, i, c -> checked[i] = c }
                    .setPositiveButton("Готово") { _, _ ->
                        val sel = list.indices.filter { checked[it] }.map { list[it].pkg }.toSet()
                        val hidden = draft.allowed - list.map { it.pkg }.toSet()
                        draft = draft.copy(allowed = sel + hidden); renderDraft()
                    }
                    .setNegativeButton("Отмена", null)
                    .show()
            }
        }.start()
    }

    private fun save() {
        val old = store.settings
        val new = draft
        if (old == new) { toast("Изменений нет"); return }
        val reasons = ChangePolicy.weakeningReasons(old, new) { Apps.label(this, it) }
        val apply = {
            store.settings = new
            Engine.evaluate(this)
            toast("Сохранено"); renderAll()
        }
        val shown = reasons.ifEmpty { listOf("Изменение настроек") }
        ConfirmDialog.show(this, shown, ChangePolicy.confirmWaitMs(old, new)) { apply() }
    }

    private fun renderAll() { renderDraft(); renderLive(); renderPerms() }

    private fun renderDraft() {
        limitText.text = TimeFmt.human(draft.dailyLimitMin * 60_000L)
        bonusText.text = "${draft.bonusMin} мин"
        if (enabledSwitch.isChecked != draft.enabled) enabledSwitch.isChecked = draft.enabled
        val names = Apps.effectiveAllowed(this, draft.allowed).map { Apps.label(this, it) }.sorted()
        appsText.text = "Разрешены на чёрном экране (${names.size}): " +
            (if (names.isEmpty()) "только «Телефон»" else names.joinToString(", ")) + ". Телефон и вызовы доступны всегда."
        val saved = store.settings
        dirtyText.text = when {
            draft == saved -> ""
            ChangePolicy.requiresConfirmation(saved, draft) -> "Есть несохранённые изменения (понадобится 5 подтверждений)"
            else -> "Есть несохранённые изменения"
        }
    }

    private fun renderLive() {
        val s = store.settings
        val u = ScreenTime.rollover(store.usage, Engine.today())
        statusText.text = when {
            !s.enabled -> "Ограничитель выключен"
            Engine.isLocked(this) -> "Лимит исчерпан — включён чёрный экран"
            else -> "Сегодня использовано " + TimeFmt.human(u.usedMs) + " из " + TimeFmt.human(ScreenTime.allowanceMs(s.dailyLimitMin, u))
        }
        remainText.text = "Осталось " + TimeFmt.human(ScreenTime.remainingMs(s.dailyLimitMin, u))
        val sw = BreakTimer.get(this)
        swText.text = TimeFmt.hms(sw.elapsed(BreakTimer.now()))
        swToggle.text = if (sw.running) "Пауза" else if (sw.accumulatedMs > 0) "Продолжить" else "Старт"
    }

    private fun renderPerms() {
        permBox.removeAllViews()
        fun row(ok: Boolean, title: String, hint: String?, action: () -> Unit) {
            val r = Ui.vbox(this)
            r.addView(Ui.text(this, (if (ok) "✅ " else "❌ ") + title, 16f, if (ok) Ui.OK else Ui.TEXT, true))
            if (hint != null) r.addView(Ui.text(this, hint, 13f, Ui.MUTED))
            r.addView(Ui.button(this, if (ok) "Открыть настройку" else "Разрешить") { action() }.apply { textSize = 14f }, Ui.lp(this, top = 4))
            permBox.addView(r, Ui.lp(this, top = 12))
        }
        row(Perms.overlay(this), "1. Поверх других окон", "Нужно для чёрного экрана.") { Perms.openOverlay(this) }
        row(Perms.accessibility(this), "2. Служба специальных возможностей",
            "Скачанные приложения → «Экранный страж» → включить. Если переключатель серый (Android 13–16): Настройки → Приложения → Экранный страж → ⋮ → «Разрешить ограниченные настройки», затем снова сюда.") { Perms.openAccessibility(this) }
        row(Perms.usage(this), "3. Доступ к статистике использования", "Запасной способ узнавать открытое приложение и сверять время.") { Perms.openUsage(this) }
        row(Perms.battery(this), "4. Без ограничений батареи", "Иначе HyperOS может усыпить учёт времени.") { Perms.openBattery(this) }
        row(Perms.notifications(this), "5. Уведомления", "Постоянное уведомление с остатком времени.") { Perms.requestNotifications(this) }

        permBox.addView(Ui.text(this, "6. Разрешения Xiaomi HyperOS", 16f, Ui.TEXT, true), Ui.lp(this, top = 16))
        permBox.addView(Ui.text(this,
            "• Автозапуск — включить\n• Всплывающие окна в фоне — разрешить\n• Экран блокировки (показ на экране блокировки) — разрешить\n• Контроль активности / батарея — «Нет ограничений»\n• В «Недавних» потяните карточку стража вниз и закрепите замочком",
            14f, Ui.MUTED), Ui.lp(this, top = 4))
        val xr = Ui.hbox(this)
        xr.addView(Ui.button(this, "Разрешения Xiaomi") { Perms.openXiaomi(this) }.apply { textSize = 14f }, Ui.weighted(this))
        xr.addView(Ui.button(this, "О приложении") { Perms.openAppInfo(this) }.apply { textSize = 14f }, Ui.weighted(this, 0))
        permBox.addView(xr, Ui.lp(this, top = 6))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        renderPerms()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
