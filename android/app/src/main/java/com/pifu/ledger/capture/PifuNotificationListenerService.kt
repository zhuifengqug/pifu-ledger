package com.pifu.ledger.capture

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.pifu.ledger.PifuApplication
import com.pifu.ledger.data.repository.IngestOutcome
import com.pifu.ledger.domain.model.CaptureSource
import com.pifu.ledger.domain.model.RawCaptureInput
import com.pifu.ledger.domain.parser.AlipayNotificationParser
import com.pifu.ledger.domain.parser.BankSmsParser
import com.pifu.ledger.domain.parser.WeChatNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Primary capture channel A: listens to WeChat, Alipay, UnionPay, and Bank app notifications.
 * Zero Root, zero Accessibility screenshot permission -> completely immune to banking app
 * "screen sharing" warnings and WeChat 8.0.81+ empty accessibility node trees.
 */
class PifuNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val watchedPackages: Set<String> = buildSet {
        add(WeChatNotificationParser.WECHAT_PACKAGE)
        add(AlipayNotificationParser.ALIPAY_PACKAGE)
        addAll(BankSmsParser.BANK_APP_PACKAGES)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg !in watchedPackages) return

        val notif = sbn.notification ?: return
        // Skip ongoing persistent notifications and group summaries
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val content = if (bigText.length >= normalText.length) bigText else normalText
        if (title.isBlank() && content.isBlank()) return

        val source = when (pkg) {
            WeChatNotificationParser.WECHAT_PACKAGE -> CaptureSource.WECHAT_NOTIFICATION
            AlipayNotificationParser.ALIPAY_PACKAGE -> CaptureSource.ALIPAY_NOTIFICATION
            else -> CaptureSource.BANK_APP_NOTIFICATION
        }

        val app = applicationContext as? PifuApplication ?: return
        val input = RawCaptureInput(
            source = source,
            packageName = pkg,
            title = title,
            content = content,
            receivedAt = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()
        )

        serviceScope.launch {
            handleCaptureResult(app, input)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        // Rebind proactively on OPPO ColorOS after background reclamation
        runCatching {
            requestRebind(ComponentName(this, PifuNotificationListenerService::class.java))
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        suspend fun handleCaptureResult(app: PifuApplication, input: RawCaptureInput) {
            val outcome = app.container.ledgerRepository.ingestRawCapture(input)
            val notify = app.container.preferencesStore.config.value.notifyOnAutoRecord
            if (!notify) return
            when (outcome) {
                is IngestOutcome.Recorded ->
                    CaptureNotificationHelper.showRecordedNotification(app, outcome.transaction, outcome.categoryName)
                is IngestOutcome.MergedCrossChannel ->
                    CaptureNotificationHelper.showMergedNotification(app, outcome.transaction)
                else -> Unit
            }
        }
    }
}
