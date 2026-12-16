package ru.ivanivorontsov.pocoguard

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

object Perms {
    fun overlay(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun accessibility(ctx: Context): Boolean {
        if (GuardAccessibilityService.instance != null) return true
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, GuardAccessibilityService::class.java)
        return enabled.split(':').any {
            ComponentName.unflattenFromString(it) == me
        }
    }

    @Suppress("DEPRECATION")
    fun usage(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun battery(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun notifications(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun pkgUri(ctx: Context) = Uri.parse("package:" + ctx.packageName)

    private fun tryStart(a: Activity, vararg intents: Intent): Boolean {
        for (i in intents) {
            try { a.startActivity(i); return true } catch (_: Exception) {}
        }
        return false
    }

    fun openOverlay(a: Activity) = tryStart(a,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(a)),
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), appDetails(a))

    fun openAccessibility(a: Activity) = tryStart(a, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), appDetails(a))

    fun openUsage(a: Activity) = tryStart(a,
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri(a)),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS), appDetails(a))

    @Suppress("BatteryLife")
    fun openBattery(a: Activity) = tryStart(a,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri(a)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails(a))

    fun requestNotifications(a: Activity) {
        val prefs = a.getSharedPreferences("ui", Context.MODE_PRIVATE)
        val asked = prefs.getBoolean("notif_asked", false)
        if (Build.VERSION.SDK_INT >= 33 && !notifications(a) &&
            (!asked || a.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            prefs.edit().putBoolean("notif_asked", true).apply()
            a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        } else {
            tryStart(a, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName), appDetails(a))
        }
    }

    fun appDetails(ctx: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(ctx))

    fun openXiaomi(a: Activity) = tryStart(a,
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", a.packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
            .putExtra("extra_pkgname", a.packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", a.packageName),
        appDetails(a))

    fun openAppInfo(a: Activity) = tryStart(a, appDetails(a))
}
