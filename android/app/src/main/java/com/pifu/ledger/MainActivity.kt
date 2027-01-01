package com.pifu.ledger

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.pifu.ledger.capture.CaptureNotificationHelper
import com.pifu.ledger.ui.MainViewModel
import com.pifu.ledger.ui.PifuApp
import com.pifu.ledger.ui.theme.PifuLedgerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            PifuLedgerTheme {
                PifuApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val txId = intent.getStringExtra(CaptureNotificationHelper.EXTRA_TX_ID)
        if (!txId.isNullOrBlank()) {
            viewModel.openTransactionById(txId)
            return
        }
        // Feature ③: Handle system Share -> Image -> 蚍蜉记账
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (uri != null) {
                viewModel.recognizeScreenshotUri(this, uri)
            }
        }
    }
}
