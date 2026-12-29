package pk.khidmat.gharkarobar.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.data.backup.BackupAuthenticationException
import pk.khidmat.gharkarobar.data.backup.BackupException
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.backup.InvalidBackupException
import pk.khidmat.gharkarobar.data.backup.UnsupportedBackupVersionException
import pk.khidmat.gharkarobar.data.backup.WeakBackupPasswordException
import pk.khidmat.gharkarobar.data.drive.BackupScheduler
import pk.khidmat.gharkarobar.data.drive.DriveAuthRequiredException
import pk.khidmat.gharkarobar.data.drive.DriveBackupException
import pk.khidmat.gharkarobar.data.drive.DriveBackupInfo
import pk.khidmat.gharkarobar.data.drive.DriveBackupRepository
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.drive.GoogleDriveAuth
import pk.khidmat.gharkarobar.data.drive.WrongGoogleAccountException
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.domain.time.DateRanges
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

enum class BackupAuthAction {
    ENABLE_AND_BACKUP,
    BACKUP_NOW,
    LIST_FOR_RESTORE,
    DELETE_BACKUPS,
}

data class BackupUiState(
    val settings: AppSettings = AppSettings(),
    val backups: List<DriveBackupInfo> = emptyList(),
    val busy: Boolean = false,
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
    val needsGoogleAuth: BackupAuthAction? = null,
    val manualShareFile: File? = null,
    val dataReplaced: Boolean = false,
    val backupsLoaded: Boolean = false,
)

class BackupViewModel(
    private val settings: SettingsRepository,
    private val drive: DriveBackupRepository,
    private val backup: BackupRepository,
    private val auth: GoogleDriveAuth,
    private val scheduler: BackupScheduler,
    private val shareDir: File,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    private var session: DriveSession? = null
    private var started = false

    /**
     * True when backup was linked only to list Drive backups for restore on a
     * fresh install without uploading. If the user leaves before a restore
     * succeeds, the link is rolled back so backup cannot stay enabled without
     * scheduled work.
     */
    @Volatile
    private var pendingFreshRestoreLink = false

    @Volatile
    private var restoreListInFlight = false

    @Volatile
    private var restoreListLeaveRequested = false
    private val restoreLinkMutex = Mutex()

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            settings.settings.collect { current ->
                _state.update { it.copy(settings = current) }
            }
        }
    }

    fun beginEnable() {
        if (_state.value.busy) return
        _state.update { it.copy(needsGoogleAuth = BackupAuthAction.ENABLE_AND_BACKUP) }
    }

    fun beginRestoreFromDrive() {
        if (_state.value.busy) return
        _state.update { it.copy(needsGoogleAuth = BackupAuthAction.LIST_FOR_RESTORE) }
    }

    fun onGoogleAuthLaunched() {
        _state.update { it.copy(needsGoogleAuth = null) }
    }

    fun onGoogleAuthCancelled() {
        _state.update { it.copy(needsGoogleAuth = null) }
    }

    fun onAuthorized(session: DriveSession, action: BackupAuthAction) {
        if (!beginBusy()) return
        if (action == BackupAuthAction.LIST_FOR_RESTORE) {
            restoreListInFlight = true
            restoreListLeaveRequested = false
        }
        viewModelScope.launch {
            var linkedSession: DriveSession? = null
            var freshRestoreLink = false
            try {
                val result = withContext(ioDispatcher) {
                    try {
                        val backups = when (action) {
                            BackupAuthAction.ENABLE_AND_BACKUP -> {
                                drive.link(session)
                                linkedSession = session
                                try {
                                    drive.backupNow(session)
                                } finally {
                                    // link() already enabled backup; a failed first upload must
                                    // not leave backup enabled with no scheduled work.
                                    scheduler.schedule()
                                }
                                drive.backups(session)
                            }

                            BackupAuthAction.BACKUP_NOW -> {
                                drive.backupNow(session)
                                drive.backups(session)
                            }

                            BackupAuthAction.LIST_FOR_RESTORE -> {
                                val current = settings.settings.first()
                                if (current.backupEnabled) {
                                    if (session.email != current.backupAccountEmail) {
                                        throw WrongGoogleAccountException()
                                    }
                                } else {
                                    drive.link(session)
                                    freshRestoreLink = true
                                }
                                drive.backups(session)
                            }

                            BackupAuthAction.DELETE_BACKUPS -> {
                                val current = settings.settings.first()
                                if (current.backupEnabled) {
                                    if (session.email != current.backupAccountEmail) {
                                        throw WrongGoogleAccountException()
                                    }
                                } else {
                                    drive.link(session)
                                    linkedSession = session
                                    scheduler.schedule()
                                }
                                drive.deleteAllBackups(session)
                                drive.backups(session)
                            }
                        }
                        Result.success(backups)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                result.onSuccess { list ->
                    if (
                        action == BackupAuthAction.LIST_FOR_RESTORE &&
                        freshRestoreLink &&
                        restoreListLeaveRequested
                    ) {
                        withContext(ioDispatcher) {
                            restoreLinkMutex.withLock { rollbackFreshRestoreLink() }
                        }
                        this@BackupViewModel.session = null
                        _state.update {
                            it.copy(
                                backups = emptyList(),
                                backupsLoaded = false,
                                error = null,
                                needsGoogleAuth = null,
                            )
                        }
                    } else {
                        this@BackupViewModel.session = session
                        if (action == BackupAuthAction.LIST_FOR_RESTORE && freshRestoreLink) {
                            pendingFreshRestoreLink = true
                        }
                        _state.update {
                            it.copy(
                                backups = list,
                                backupsLoaded = true,
                                error = null,
                                info = if (action == BackupAuthAction.DELETE_BACKUPS) {
                                    UiTextKey.BACKUPS_DELETED
                                } else {
                                    it.info
                                },
                                needsGoogleAuth = null,
                            )
                        }
                    }
                }.onFailure { error ->
                    if (freshRestoreLink) {
                        pendingFreshRestoreLink = false
                        withContext(ioDispatcher) { rollbackFreshRestoreLink() }
                    }
                    linkedSession?.let { this@BackupViewModel.session = it }
                    _state.update {
                        it.copy(
                            error = mapDriveActionError(error),
                            needsGoogleAuth = null,
                        )
                    }
                }
            } catch (e: CancellationException) {
                if (freshRestoreLink) {
                    pendingFreshRestoreLink = false
                    withContext(NonCancellable) {
                        withContext(ioDispatcher) { rollbackFreshRestoreLink() }
                    }
                }
                throw e
            } finally {
                if (action == BackupAuthAction.LIST_FOR_RESTORE) {
                    restoreListInFlight = false
                    restoreListLeaveRequested = false
                }
                endBusy()
            }
        }
    }

    fun requestBackupNow() {
        if (!beginBusy()) return
        viewModelScope.launch {
            try {
                val existing = session
                if (existing != null) {
                    val result = withContext(ioDispatcher) {
                        ensureScheduleIfEnabled()
                        backupAndReload(existing)
                    }
                    applyBackupResult(result)
                } else {
                    val current = withContext(ioDispatcher) {
                        val snapshot = settings.settings.first()
                        ensureScheduleIfEnabled(snapshot)
                        snapshot
                    }
                    val email = current.backupAccountEmail
                    if (email.isNullOrBlank()) {
                        _state.update { it.copy(error = UiTextKey.GOOGLE_SIGN_IN_NEEDED) }
                        return@launch
                    }
                    val authResult = withContext(ioDispatcher) {
                        try {
                            Result.success(auth.silent(email))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                    val silentSession = authResult.fold(
                        onSuccess = { it },
                        onFailure = { error ->
                            handleSilentAuthFailure(error, BackupAuthAction.BACKUP_NOW)
                            null
                        },
                    ) ?: return@launch
                    val result = withContext(ioDispatcher) { backupAndReload(silentSession) }
                    if (result.isSuccess) this@BackupViewModel.session = silentSession
                    applyBackupResult(result)
                }
            } finally {
                endBusy()
            }
        }
    }

    fun restoreBackup(fileId: String) {
        if (_state.value.busy) return
        val existing = session
        if (existing == null) {
            _state.update { it.copy(needsGoogleAuth = BackupAuthAction.LIST_FOR_RESTORE) }
            return
        }
        if (!beginBusy()) return
        viewModelScope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    restoreLinkMutex.withLock {
                        try {
                            drive.restore(existing, fileId)
                            // Restore commits the linked backup state before any leave cleanup
                            // can run, so leaving later must not unlink a restored setup.
                            pendingFreshRestoreLink = false
                            val current = settings.settings.first()
                            if (current.backupEnabled) scheduler.schedule()
                            Result.success(Unit)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                }
                result.onSuccess {
                    _state.update {
                        it.copy(
                            dataReplaced = true,
                            info = UiTextKey.RESTORE_COMPLETE,
                            error = null,
                            needsGoogleAuth = null,
                        )
                    }
                }.onFailure { error ->
                    _state.update {
                        it.copy(
                            error = mapRestoreError(error),
                            needsGoogleAuth = null,
                        )
                    }
                }
            } finally {
                endBusy()
            }
        }
    }

    fun unlink() {
        if (!beginBusy()) return
        viewModelScope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    try {
                        drive.unlink()
                        scheduler.cancel()
                        Result.success(Unit)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                result.onSuccess {
                    pendingFreshRestoreLink = false
                    session = null
                    _state.update {
                        it.copy(
                            backups = emptyList(),
                            backupsLoaded = false,
                            error = null,
                            needsGoogleAuth = null,
                        )
                    }
                }.onFailure { error ->
                    _state.update { it.copy(error = mapDriveActionError(error)) }
                }
            } finally {
                endBusy()
            }
        }
    }

    fun deleteAllBackups() {
        if (!beginBusy()) return
        viewModelScope.launch {
            try {
                val existing = session
                val workingSession: DriveSession? = if (existing != null) {
                    existing
                } else {
                    val email = withContext(ioDispatcher) { settings.settings.first().backupAccountEmail }
                    if (email.isNullOrBlank()) {
                        _state.update { it.copy(needsGoogleAuth = BackupAuthAction.DELETE_BACKUPS) }
                        null
                    } else {
                        val authResult = withContext(ioDispatcher) {
                            try {
                                Result.success(auth.silent(email))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }
                        }
                        authResult.fold(
                            onSuccess = { it },
                            onFailure = { error ->
                                handleSilentAuthFailure(error, BackupAuthAction.DELETE_BACKUPS)
                                null
                            },
                        )
                    }
                }
                if (workingSession == null) return@launch

                val result = withContext(ioDispatcher) {
                    try {
                        val current = settings.settings.first()
                        if (current.backupEnabled) {
                            if (workingSession.email != current.backupAccountEmail) {
                                throw WrongGoogleAccountException()
                            }
                        } else {
                            drive.link(workingSession)
                            scheduler.schedule()
                        }
                        drive.deleteAllBackups(workingSession)
                        Result.success(drive.backups(workingSession))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                result.onSuccess { list ->
                    session = workingSession
                    _state.update {
                        it.copy(
                            backups = list,
                            backupsLoaded = true,
                            error = null,
                            info = UiTextKey.BACKUPS_DELETED,
                            needsGoogleAuth = null,
                        )
                    }
                }.onFailure { error ->
                    _state.update {
                        it.copy(
                            error = mapDriveActionError(error),
                            needsGoogleAuth = null,
                        )
                    }
                }
            } finally {
                endBusy()
            }
        }
    }

    fun exportManual(password: CharArray, confirm: CharArray) {
        if (!beginBusy()) {
            zero(password)
            zero(confirm)
            return
        }
        _state.update { it.copy(manualShareFile = null) }
        viewModelScope.launch {
            try {
                val outcome = withContext(ioDispatcher) {
                    try {
                        if (password.size < MIN_PASSWORD_LENGTH) {
                            ExportOutcome.Error(UiTextKey.PASSWORD_TOO_SHORT)
                        } else if (!password.contentEquals(confirm)) {
                            ExportOutcome.Error(UiTextKey.PASSWORD_MISMATCH)
                        } else {
                            val bytes = backup.exportEncrypted(password)
                            if (!shareDir.isDirectory) {
                                if (!shareDir.mkdirs() && !shareDir.isDirectory) {
                                    throw IOException("Cannot create backup share directory")
                                }
                            }
                            val file = File(shareDir, "$MANUAL_BACKUP_PREFIX${clock.millis()}$MANUAL_BACKUP_SUFFIX")
                            file.writeBytes(bytes)
                            ExportOutcome.Success(file)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        ExportOutcome.Error(UiTextKey.BACKUP_FAILED)
                    }
                }
                when (outcome) {
                    is ExportOutcome.Success -> _state.update {
                        it.copy(
                            manualShareFile = outcome.file,
                            info = UiTextKey.MANUAL_BACKUP_READY,
                            error = null,
                        )
                    }

                    is ExportOutcome.Error -> _state.update {
                        it.copy(
                            manualShareFile = null,
                            error = outcome.error,
                            info = null,
                        )
                    }
                }
            } finally {
                zero(password)
                zero(confirm)
                endBusy()
            }
        }
    }

    fun restoreManual(fileBytes: ByteArray, password: CharArray) {
        if (!beginBusy()) {
            zero(password)
            return
        }
        viewModelScope.launch {
            try {
                val outcome = withContext(ioDispatcher) {
                    try {
                        if (fileBytes.size.toLong() > MAX_MANUAL_BACKUP_BYTES) {
                            return@withContext RestoreOutcome.Error(UiTextKey.BACKUP_FILE_TOO_LARGE)
                        }
                        backup.restoreEncrypted(fileBytes, password)
                        RestoreOutcome.Success
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: WeakBackupPasswordException) {
                        RestoreOutcome.Error(UiTextKey.PASSWORD_TOO_SHORT)
                    } catch (e: BackupAuthenticationException) {
                        RestoreOutcome.Error(UiTextKey.WRONG_PASSWORD_OR_DAMAGED_FILE)
                    } catch (e: InvalidBackupException) {
                        RestoreOutcome.Error(UiTextKey.DAMAGED_BACKUP_FILE)
                    } catch (e: UnsupportedBackupVersionException) {
                        RestoreOutcome.Error(UiTextKey.DAMAGED_BACKUP_FILE)
                    } catch (e: Exception) {
                        RestoreOutcome.Error(UiTextKey.BACKUP_FAILED)
                    }
                }
                when (outcome) {
                    RestoreOutcome.Success -> _state.update {
                        it.copy(
                            dataReplaced = true,
                            info = UiTextKey.RESTORE_COMPLETE,
                            error = null,
                        )
                    }

                    is RestoreOutcome.Error -> _state.update {
                        it.copy(
                            error = outcome.error,
                            info = null,
                        )
                    }
                }
            } finally {
                zero(password)
                endBusy()
            }
        }
    }

    fun consumeMessages() {
        _state.update { it.copy(error = null, info = null) }
    }

    fun consumeShareFile() {
        _state.update { it.copy(manualShareFile = null) }
    }

    /**
     * Best-effort list load when the enabled Backup screen is opened. It uses
     * the in-memory session or silent auth only; if Google needs consent the
     * explicit "Restore from Google Drive" action handles it. It never uploads.
     */
    fun loadBackupsOnOpen() {
        val snapshot = _state.value
        if (
            !snapshot.settings.backupEnabled ||
            snapshot.backupsLoaded ||
            snapshot.busy ||
            snapshot.needsGoogleAuth != null
        ) {
            return
        }
        if (!beginBusy()) return
        viewModelScope.launch {
            try {
                val current = withContext(ioDispatcher) { settings.settings.first() }
                val email = current.backupAccountEmail
                if (!current.backupEnabled || email.isNullOrBlank()) return@launch
                val working = session?.takeIf { it.email == email } ?: withContext(ioDispatcher) {
                    try {
                        auth.silent(email)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                } ?: return@launch
                val result = withContext(ioDispatcher) {
                    try {
                        Result.success(drive.backups(working))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                result.onSuccess { list ->
                    session = working
                    _state.update {
                        it.copy(
                            backups = list,
                            backupsLoaded = true,
                            error = null,
                            needsGoogleAuth = null,
                        )
                    }
                }
            } finally {
                endBusy()
            }
        }
    }

    /** Clears the restore-complete state before the Activity is recreated. */
    fun acknowledgeRestoreComplete() {
        _state.update { it.copy(dataReplaced = false, error = null, info = null) }
    }

    /**
     * Called when the user leaves the backup screen (button, system back, or
     * onboarding back). If backup was only linked to browse Drive backups for
     * restore and no restore has succeeded, roll that link back off the UI
     * thread so backup cannot remain enabled without scheduled work.
     */
    fun cleanupPendingRestoreLink() {
        if (restoreListInFlight) {
            restoreListLeaveRequested = true
            return
        }
        if (!pendingFreshRestoreLink) return
        viewModelScope.launch {
            val cleaned = withContext(ioDispatcher) {
                restoreLinkMutex.withLock {
                    if (!pendingFreshRestoreLink) return@withLock false
                    pendingFreshRestoreLink = false
                    rollbackFreshRestoreLink()
                    true
                }
            }
            if (cleaned) {
                session = null
                _state.update {
                    it.copy(
                        backups = emptyList(),
                        backupsLoaded = false,
                        error = null,
                        needsGoogleAuth = null,
                    )
                }
            }
        }
    }

    private suspend fun rollbackFreshRestoreLink() {
        try {
            drive.unlink()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort cleanup; still cancel any scheduled work below.
        }
        try {
            scheduler.cancel()
        } catch (_: Exception) {
            // Best-effort cleanup on leaving the screen.
        }
    }

    private suspend fun ensureScheduleIfEnabled() {
        try {
            ensureScheduleIfEnabled(settings.settings.first())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort scheduling; the upload attempt should still run.
        }
    }

    private fun ensureScheduleIfEnabled(current: AppSettings) {
        if (!current.backupEnabled) return
        try {
            scheduler.schedule()
        } catch (_: Exception) {
            // Best-effort scheduling; the upload attempt should still run.
        }
    }

    private suspend fun backupAndReload(session: DriveSession): Result<List<DriveBackupInfo>> = try {
        drive.backupNow(session)
        Result.success(drive.backups(session))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun applyBackupResult(result: Result<List<DriveBackupInfo>>) {
        result.onSuccess { list ->
            _state.update {
                it.copy(
                    backups = list,
                    backupsLoaded = true,
                    error = null,
                    needsGoogleAuth = null,
                )
            }
        }.onFailure { error ->
            _state.update {
                it.copy(
                    error = mapDriveActionError(error),
                    needsGoogleAuth = null,
                )
            }
        }
    }

    private fun handleSilentAuthFailure(error: Throwable, action: BackupAuthAction) {
        when (error) {
            is DriveAuthRequiredException -> _state.update { it.copy(needsGoogleAuth = action) }
            is WrongGoogleAccountException -> _state.update { it.copy(error = UiTextKey.WRONG_GOOGLE_ACCOUNT) }
            else -> _state.update { it.copy(error = UiTextKey.BACKUP_FAILED) }
        }
    }

    private fun mapDriveActionError(error: Throwable): UiTextKey = when (error) {
        is WrongGoogleAccountException -> UiTextKey.WRONG_GOOGLE_ACCOUNT
        is DriveAuthRequiredException -> UiTextKey.GOOGLE_SIGN_IN_NEEDED
        is IOException, is BackupException, is DriveBackupException -> UiTextKey.BACKUP_FAILED
        else -> UiTextKey.BACKUP_FAILED
    }

    private fun mapRestoreError(error: Throwable): UiTextKey = when (error) {
        is WrongGoogleAccountException -> UiTextKey.WRONG_GOOGLE_ACCOUNT
        is DriveAuthRequiredException -> UiTextKey.GOOGLE_SIGN_IN_NEEDED
        is InvalidBackupException, is UnsupportedBackupVersionException -> UiTextKey.DAMAGED_BACKUP_FILE
        else -> UiTextKey.BACKUP_FAILED
    }

    private fun beginBusy(): Boolean {
        while (true) {
            val current = _state.value
            if (current.busy) return false
            val next = current.copy(busy = true, error = null, info = null)
            if (_state.compareAndSet(current, next)) return true
        }
    }

    private fun endBusy() {
        _state.update { it.copy(busy = false) }
    }

    private fun zero(chars: CharArray) {
        chars.fill('\u0000')
    }

    private sealed interface ExportOutcome {
        data class Success(val file: File) : ExportOutcome
        data class Error(val error: UiTextKey) : ExportOutcome
    }

    private sealed interface RestoreOutcome {
        data object Success : RestoreOutcome
        data class Error(val error: UiTextKey) : RestoreOutcome
    }

    companion object {
        const val MAX_MANUAL_BACKUP_BYTES: Long = 250L * 1024L * 1024L
        const val MIN_PASSWORD_LENGTH: Int = 8
        const val MANUAL_BACKUP_PREFIX: String = "khidmat-backup-"
        const val MANUAL_BACKUP_SUFFIX: String = ".gkbackup"
    }
}
