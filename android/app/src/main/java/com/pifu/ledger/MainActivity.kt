package com.pifu.ledger

import android.content.Intent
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
        handleDeepLink(intent)

        setContent {
            PifuLedgerTheme {
                PifuApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun handleDeepLink(intent: Intent?) {
        val txId = intent?.getStringExtra(CaptureNotificationHelper.EXTRA_TX_ID)
        if (!txId.isNullOrBlank()) {
            viewModel.openTransactionById(txId)
        }
    }
}
