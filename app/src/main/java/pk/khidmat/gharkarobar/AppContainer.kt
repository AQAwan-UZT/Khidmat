package pk.khidmat.gharkarobar

import android.content.Context
import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.KarobarRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.ReportRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.data.security.KeystoreSecretStore
import pk.khidmat.gharkarobar.data.security.SecretStore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val defaultsStarted = AtomicBoolean(false)

    val settings: SettingsRepository = SettingsRepository.create(appContext)
    val secretStore: SecretStore = KeystoreSecretStore(appContext)
    val db: AppDatabase

    val ledger: LedgerRepository
    val ghar: GharRepository
    val karobar: KarobarRepository
    val taxonomy: TaxonomyRepository
    val reports: ReportRepository
    val backup: BackupRepository

    init {
        val passphrase = secretStore.databasePassphrase()
        try {
            db = DatabaseFactory.create(appContext, passphrase)
        } finally {
            // DatabaseFactory also zeroes; double-zero is safe.
            passphrase.fill('\u0000')
        }

        ledger = LedgerRepository(db)
        ghar = GharRepository(db, ledger)
        karobar = KarobarRepository(db, ledger)
        taxonomy = TaxonomyRepository(db)
        reports = ReportRepository(db, karobar)
        backup = BackupRepository(
            db = db,
            settings = settings,
            secretStore = secretStore,
            filesDir = appContext.filesDir,
        )

        ensureDefaultsAsync()
    }

    fun ensureDefaultsAsync() {
        if (!defaultsStarted.compareAndSet(false, true)) return
        appScope.launch {
            runCatching { taxonomy.ensureDefaults() }
                .onFailure { Log.w(TAG, "Default taxonomy setup failed", it) }
        }
    }

    companion object {
        private const val TAG = "AppContainer"
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}
