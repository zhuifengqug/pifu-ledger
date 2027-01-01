package com.pifu.ledger.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pifu.ledger.MainActivity
import com.pifu.ledger.R
import com.pifu.ledger.domain.model.LedgerTransaction
import com.pifu.ledger.domain.model.MoneyFormat
import com.pifu.ledger.domain.model.ReviewStatus
import com.pifu.ledger.domain.model.TransactionType

object CaptureNotificationHelper {
    const val CHANNEL_AUTO_RECORD = "pifu_auto_record"
    const val EXTRA_TX_ID = "extra_tx_id"
    const val EXTRA_NOTIF_ID = "extra_notif_id"

    const val ACTION_UNDO = "com.pifu.ledger.ACTION_UNDO"
    const val ACTION_CONFIRM = "com.pifu.ledger.ACTION_CONFIRM"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_AUTO_RECORD,
            "自动记账提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "支付完成自动入账或进入待确认箱时弹出快捷操作通知"
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    fun showRecordedNotification(
        context: Context,
        tx: LedgerTransaction,
        categoryName: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)

        val notifId = tx.id.hashCode()
        val signedPrefix = when (tx.type) {
            TransactionType.EXPENSE -> "-"
            TransactionType.INCOME -> "+"
            else -> ""
        }
        val moneyText = "$signedPrefix${MoneyFormat.formatYuan(tx.amountCents)}"
        val isPending = tx.reviewStatus == ReviewStatus.PENDING_REVIEW

        val title = if (isPending) {
            "待确认账单 $moneyText"
        } else {
            "已记账 · $categoryName $moneyText"
        }
        val content = buildString {
            append(tx.merchant)
            append(" · ")
            append(tx.source.label)
            if (tx.cardLast4 != null) append(" · 尾号${tx.cardLast4}")
            if (tx.isRefund) append(" · 退款")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TX_ID, tx.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_AUTO_RECORD)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        if (isPending) {
            builder.addAction(0, "确认入账", actionIntent(context, ACTION_CONFIRM, tx.id, notifId, 1))
            builder.addAction(0, "忽略", actionIntent(context, ACTION_UNDO, tx.id, notifId, 2))
        } else {
            builder.addAction(0, "改分类", openPendingIntent)
            builder.addAction(0, "撤销", actionIntent(context, ACTION_UNDO, tx.id, notifId, 4))
        }

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    fun showMergedNotification(context: Context, tx: LedgerTransaction) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val notifId = tx.id.hashCode()
        val builder = NotificationCompat.Builder(context, CHANNEL_AUTO_RECORD)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("已去重合并 ${MoneyFormat.formatYuan(tx.amountCents)}")
            .setContentText("${tx.merchant}${tx.cardLast4?.let { " · 已补全银行卡($it)" } ?: ""}")
            .setAutoCancel(true)
            .setSilent(true)
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun actionIntent(
        context: Context,
        action: String,
        txId: String,
        notifId: Int,
        salt: Int
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TX_ID, txId)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        return PendingIntent.getBroadcast(
            context,
            notifId * 31 + salt,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
