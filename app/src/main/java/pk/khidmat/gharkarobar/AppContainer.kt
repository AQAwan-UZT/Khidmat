package pk.khidmat.gharkarobar

import android.content.Context
import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.drive.BackupScheduler
import pk.khidmat.gharkarobar.data.drive.DriveAutoBackupCoordinator
import pk.khidmat.gharkarobar.data.drive.DriveBackupRepository
import pk.khidmat.gharkarobar.data.drive.DriveBackupStore
import pk.khidmat.gharkarobar.data.drive.GoogleDriveApiStore
import pk.khidmat.gharkarobar.data.drive.GoogleDriveAuth
import pk.khidmat.gharkarobar.data.drive.PlayServicesGoogleDriveAuth
import pk.khidmat.gharkarobar.data.drive.WorkManagerBackupScheduler
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.reminders.BillReminderScheduler
import pk.khidmat.gharkarobar.data.reminders.WorkManagerBillReminderScheduler
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.KarobarRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.ReportRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.data.security.DeviceLockChecker
import pk.khidmat.gharkarobar.data.security.EncryptedPinStore
import pk.khidmat.gharkarobar.data.security.KeystoreSecretStore
import pk.khidmat.gharkarobar.data.security.PinManager
import pk.khidmat.gharkarobar.data.security.PinRecoveryManager
import pk.khidmat.gharkarobar.data.security.PinStore
import pk.khidmat.gharkarobar.data.security.SecretStore
import pk.khidmat.gharkarobar.ui.lock.AndroidDeviceLockChecker

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val defaultsStarted = AtomicBoolean(false)

    val settings: SettingsRepository = SettingsRepository.create(appContext)
    val secretStore: SecretStore = KeystoreSecretStore(appContext)
    val pinStore: PinStore = EncryptedPinStore.create(appContext, secretStore)
    val pinManager: PinManager = PinManager(pinStore)
    val deviceLockChecker: DeviceLockChecker = AndroidDeviceLockChecker(appContext)
    val pinRecoveryManager: PinRecoveryManager = PinRecoveryManager(
        pinManager = pinManager,
        settings = settings,
        deviceLock = deviceLockChecker,
    )
    val db: AppDatabase

    val ledger: LedgerRepository
    val ghar: GharRepository
    val karobar: KarobarRepository
    val taxonomy: TaxonomyRepository
    val reports: ReportRepository
    val backup: BackupRepository
    val googleDriveAuth: GoogleDriveAuth
    val googleDriveStore: DriveBackupStore
    val driveBackup: DriveBackupRepository
    val autoBackup: DriveAutoBackupCoordinator
    val backupScheduler: BackupScheduler
    val billReminderScheduler: BillReminderScheduler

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
        googleDriveAuth = PlayServicesGoogleDriveAuth(appContext)
        googleDriveStore = GoogleDriveApiStore()
        driveBackup = DriveBackupRepository(
            settings = settings,
            backup = backup,
            store = googleDriveStore,
        )
        autoBackup = DriveAutoBackupCoordinator(
            settings = settings,
            drive = driveBackup,
            auth = googleDriveAuth,
        )
        backupScheduler = WorkManagerBackupScheduler(appContext)
        billReminderScheduler = WorkManagerBillReminderScheduler(appContext, settings, db)

        ensureDefaultsAsync()
        scheduleBackupIfEnabledAsync()
    }

    fun ensureDefaultsAsync() {
        if (!defaultsStarted.compareAndSet(false, true)) return
        appScope.launch {
            runCatching { taxonomy.ensureDefaults() }
                .onFailure { Log.w(TAG, "Default taxonomy setup failed", it) }
        }
    }

    private fun scheduleBackupIfEnabledAsync() {
        appScope.launch {
            try {
                if (settings.settings.first().backupEnabled) {
                    backupScheduler.schedule()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Backup schedule check failed", e)
            }
        }
    }

    companion object {
        private const val TAG = "AppContainer"
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}
