package com.pifu.ledger.capture

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import com.pifu.ledger.sync.SyncWorker

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            SyncWorker.schedulePeriodic(context)
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, PifuNotificationListenerService::class.java)
                )
            }
        }
    }
}
