package com.pifu.ledger.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.pifu.ledger.PifuApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val txId = intent.getStringExtra(CaptureNotificationHelper.EXTRA_TX_ID) ?: return
        val notifId = intent.getIntExtra(CaptureNotificationHelper.EXTRA_NOTIF_ID, 0)
        val app = context.applicationContext as? PifuApplication ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    CaptureNotificationHelper.ACTION_UNDO -> app.container.ledgerRepository.softDeleteTransaction(txId)
                    CaptureNotificationHelper.ACTION_CONFIRM -> app.container.ledgerRepository.confirmReviewTransaction(txId)
                }
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
