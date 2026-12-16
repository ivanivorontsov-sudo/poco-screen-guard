package ru.ivanivorontsov.pocoguard

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import ru.ivanivorontsov.pocoguard.core.OverlayPolicy

object Apps {
    data class Entry(val pkg: String, val label: String)

    private var cacheAt = 0L
    private var launchable: Map<String, String> = emptyMap()
    private var launchers: Set<String> = emptySet()
    private var imes: Set<String> = emptySet()
    private var dialer: String? = null

    val ALWAYS = setOf(
        "com.android.incallui", "com.android.server.telecom", "com.android.phone",
        "com.android.emergency", "com.android.dialer",
    )
    val BLOCKED_FROM_SELECTION = setOf(
        "com.android.settings", "com.miui.securitycenter", "com.android.systemui",
        "com.xiaomi.misettings", "com.miui.powerkeeper",
    )
    private val MAPS = listOf(
        "ru.yandex.yandexmaps", "ru.yandex.yandexnavi", "com.google.android.apps.maps", "ru.dublgis.dgismobile",
    )

    @Synchronized
    private fun refresh(ctx: Context, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && cacheAt != 0L && now - cacheAt < 60_000L) return
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val map = HashMap<String, String>()
        for (ri in pm.queryIntentActivities(main, 0)) {
            val pkg = ri.activityInfo.packageName
            if (!map.containsKey(pkg)) map[pkg] = ri.loadLabel(pm)?.toString() ?: pkg
        }
        launchable = map
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        launchers = pm.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
        imes = try {
            ctx.getSystemService(InputMethodManager::class.java).inputMethodList.map { it.packageName }.toSet()
        } catch (_: Exception) { emptySet() }
        dialer = try { ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage } catch (_: Exception) { null }
        cacheAt = now
    }

    fun invalidate() { cacheAt = 0L }

    fun excluded(ctx: Context): Set<String> { refresh(ctx); return launchers + BLOCKED_FROM_SELECTION + ctx.packageName }
    fun alwaysAllowed(ctx: Context): Set<String> { refresh(ctx); return ALWAYS + setOfNotNull(dialer) }
    fun neutral(ctx: Context): Set<String> { refresh(ctx); return imes + setOf(ctx.packageName, "com.android.systemui", "android") }
    fun dialerPackage(ctx: Context): String? { refresh(ctx); return dialer }

    fun effectiveAllowed(ctx: Context, selected: Set<String>): Set<String> {
        refresh(ctx)
        return OverlayPolicy.effectiveAllowed(selected, launchable.keys, excluded(ctx))
    }

    fun selectable(ctx: Context): List<Entry> {
        refresh(ctx, force = true)
        return OverlayPolicy.selectable(launchable.keys, excluded(ctx))
            .map { Entry(it, launchable[it] ?: it) }
            .sortedBy { it.label.lowercase() }
    }

    fun label(ctx: Context, pkg: String): String { refresh(ctx); return launchable[pkg] ?: pkg }

    fun icon(ctx: Context, pkg: String): Drawable? =
        try { ctx.packageManager.getApplicationIcon(pkg) } catch (_: Exception) { null }

    fun defaultAllowed(ctx: Context): Set<String> {
        refresh(ctx, force = true)
        val sms = try { Telephony.Sms.getDefaultSmsPackage(ctx) } catch (_: Exception) { null }
        val set = linkedSetOf<String>()
        dialer?.let { set += it }
        sms?.let { set += it }
        set += MAPS.filter { launchable.containsKey(it) }
        return OverlayPolicy.effectiveAllowed(set, launchable.keys, excluded(ctx))
    }

    /** Пакеты, которые показываются на чёрном экране: телефон всегда + выбранные. */
    fun overlayList(ctx: Context, selected: Set<String>): List<Entry> {
        val pkgs = linkedSetOf<String>()
        dialerPackage(ctx)?.let { if (launchable.containsKey(it)) pkgs += it }
        pkgs += effectiveAllowed(ctx, selected).sortedBy { label(ctx, it).lowercase() }
        return pkgs.map { Entry(it, label(ctx, it)) }
    }
}
