package com.pifu.ledger.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.pifu.ledger.capture.PifuNotificationListenerService

data class CapturePermissionStatus(
    val notificationListenerGranted: Boolean,
    val smsGranted: Boolean,
    val postNotificationGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val isOppoOrOnePlus: Boolean
) {
    val allCoreGranted: Boolean
        get() = notificationListenerGranted && smsGranted && postNotificationGranted
}

object OppoKeepAliveHelper {

    fun inspectStatus(context: Context): CapturePermissionStatus {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val expectedComponent = ComponentName(context, PifuNotificationListenerService::class.java).flattenToString()
        val notifListenerOk = enabledListeners.contains(expectedComponent) ||
            enabledListeners.contains(context.packageName)

        val smsOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED

        val postNotifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOk = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        val isOppo = listOf("oppo", "oneplus", "realme", "oplus").any { brand.contains(it) }

        return CapturePermissionStatus(
            notificationListenerGranted = notifListenerOk,
            smsGranted = smsOk,
            postNotificationGranted = postNotifOk,
            batteryOptimizationIgnored = batteryOk,
            isOppoOrOnePlus = isOppo
        )
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openIgnoreBatteryOptimization(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(direct) }.isFailure) {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    /**
     * Attempts OPPO ColorOS / Oplus AutoStart & Background Running settings, falling back safely
     * to standard App Details screen if vendor Activity names change across ColorOS versions.
     */
    fun openOppoAutoStartSettings(context: Context) {
        val candidates = listOf(
            ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")
        )
        for (cn in candidates) {
            val intent = Intent().apply {
                component = cn
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
