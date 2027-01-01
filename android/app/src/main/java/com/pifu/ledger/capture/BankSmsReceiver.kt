package com.pifu.ledger.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.pifu.ledger.PifuApplication
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.RawCaptureInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Primary capture channel B: listens to incoming Chinese bank transaction SMS locally.
 * Concatenates multi-part SMS segments before handing off to BankSmsParser.
 */
class BankSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages.firstOrNull()?.displayOriginatingAddress.orEmpty()
        val body = messages.joinToString(separator = "") { it.displayMessageBody.orEmpty() }.trim()
        val timestamp = messages.firstOrNull()?.timestampMillis?.takeIf { it > 0 } ?: System.currentTimeMillis()
        if (body.isBlank()) return

        val app = context.applicationContext as? PifuApplication ?: return
        val input = RawCaptureInput(
            source = CaptureSource.BANK_SMS,
            packageName = "sms",
            sender = sender,
            title = sender,
            content = body,
            receivedAt = timestamp
        )

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PifuNotificationListenerService.handleCaptureResult(app, input)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
