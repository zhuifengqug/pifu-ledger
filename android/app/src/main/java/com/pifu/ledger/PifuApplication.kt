package com.pifu.ledger

import android.app.Application
import com.pifu.ledger.capture.CaptureNotificationHelper
import com.pifu.ledger.data.local.PifuDatabase
import com.pifu.ledger.data.local.PreferencesStore
import com.pifu.ledger.data.remote.SyncApiClient
import com.pifu.ledger.data.repository.LedgerRepository
import com.pifu.ledger.data.repository.SyncRepository
import com.pifu.ledger.sync.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: PifuDatabase = PifuDatabase.create(application)
    val preferencesStore: PreferencesStore = PreferencesStore(application)
    val syncApiClient: SyncApiClient = SyncApiClient()

    val ledgerRepository: LedgerRepository = LedgerRepository(
        db = database,
        prefs = preferencesStore,
        onLocalMutation = { SyncWorker.enqueueImmediate(application) }
    )

    val syncRepository: SyncRepository = SyncRepository(
        db = database,
        prefs = preferencesStore,
        api = syncApiClient
    )
}

class PifuApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CaptureNotificationHelper.ensureChannels(this)
        SyncWorker.schedulePeriodic(this)
        appScope.launch {
            container.ledgerRepository.ensureSeeded()
        }
    }
}
