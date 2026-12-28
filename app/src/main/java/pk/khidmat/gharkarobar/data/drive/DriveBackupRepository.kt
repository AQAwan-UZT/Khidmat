package pk.khidmat.gharkarobar.data.drive

import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import pk.khidmat.gharkarobar.data.backup.BackupCodec
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.backup.BackupSnapshot
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.domain.time.DateRanges

class DriveBackupRepository(
    private val settings: SettingsRepository,
    private val backup: BackupRepository,
    private val store: DriveBackupStore,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
) {
    suspend fun link(session: DriveSession) {
        store.list(session.accessToken)
        settings.enableBackup(session.email)
    }

    suspend fun unlink() {
        settings.disableBackup()
    }

    suspend fun backupNow(session: DriveSession): DriveBackupInfo {
        requireLinked(session)
        val upload = try {
            val snapshot = backup.exportSnapshot()
            val bytes = BackupCodec.encode(snapshot)
            val uploadTimestamp = clock.millis()
            val entryCount = entryCount(snapshot)
            val name = "$BACKUP_PREFIX$uploadTimestamp$BACKUP_SUFFIX"
            val uploaded = store.upload(
                accessToken = session.accessToken,
                name = name,
                bytes = bytes,
                appProperties = mapOf(
                    PROP_SCHEMA_VERSION to BackupCodec.SUPPORTED_SCHEMA_VERSION.toString(),
                    PROP_ENTRY_COUNT to entryCount.toString(),
                    PROP_EXPORTED_AT to uploadTimestamp.toString(),
                ),
            )
            Uploaded(
                file = uploaded,
                name = name,
                uploadTimestamp = uploadTimestamp,
                entryCount = entryCount,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            settings.recordBackupFailure(clock.millis())
            throw e
        }
        settings.recordBackupSuccess(upload.uploadTimestamp)
        pruneQuietly(session.accessToken)
        return DriveBackupInfo(
            fileId = upload.file.id,
            name = upload.name,
            epochMillis = upload.uploadTimestamp,
            sizeBytes = upload.file.sizeBytes,
            entryCount = upload.entryCount,
        )
    }

    suspend fun backups(session: DriveSession): List<DriveBackupInfo> {
        requireLinked(session)
        return store.list(session.accessToken)
            .mapNotNull { file ->
                val epoch = backupEpochMillis(file.name) ?: return@mapNotNull null
                DriveBackupInfo(
                    fileId = file.id,
                    name = file.name,
                    epochMillis = epoch,
                    sizeBytes = file.sizeBytes,
                    entryCount = file.appProperties[PROP_ENTRY_COUNT]?.toIntOrNull() ?: 0,
                )
            }
            .sortedWith(compareByDescending<DriveBackupInfo> { it.epochMillis }.thenByDescending { it.name })
    }

    suspend fun restore(session: DriveSession, fileId: String) {
        requireLinked(session)
        val bytes = store.download(session.accessToken, fileId)
        backup.restoreArchive(bytes)
    }

    suspend fun deleteAllBackups(session: DriveSession): Int {
        requireLinked(session)
        val own = ownBackupFiles(session.accessToken)
        var deleted = 0
        for (file in own) {
            store.delete(session.accessToken, file.id)
            deleted++
        }
        return deleted
    }

    private suspend fun requireLinked(session: DriveSession) {
        val current = settings.settings.first()
        if (!current.backupEnabled || current.backupAccountEmail != session.email) {
            throw WrongGoogleAccountException()
        }
    }

    private suspend fun pruneQuietly(accessToken: String) {
        try {
            val own = ownBackupFiles(accessToken)
                .sortedWith(
                    compareByDescending<DriveBackupFile> { backupEpochMillis(it.name) ?: -1L }
                        .thenByDescending { it.name }
                )
            for (file in own.drop(MAX_BACKUPS)) {
                try {
                    store.delete(accessToken, file.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Leave this file for the next backup's prune pass.
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A prune failure after a successful upload must not fail the backup.
        }
    }

    private suspend fun ownBackupFiles(accessToken: String): List<DriveBackupFile> =
        store.list(accessToken).filter { backupEpochMillis(it.name) != null }

    private fun entryCount(snapshot: BackupSnapshot): Int {
        val payload = snapshot.payload
        return payload.accounts.size +
            payload.contacts.size +
            payload.categories.size +
            payload.transactions.size +
            payload.reserves.size +
            payload.reserveMovements.size +
            snapshot.photos.size
    }

    private data class Uploaded(
        val file: DriveBackupFile,
        val name: String,
        val uploadTimestamp: Long,
        val entryCount: Int,
    )

    companion object {
        const val BACKUP_PREFIX = "khidmat-backup-"
        const val BACKUP_SUFFIX = ".gkar"
        const val MAX_BACKUPS = 3

        private const val PROP_SCHEMA_VERSION = "schemaVersion"
        private const val PROP_ENTRY_COUNT = "entryCount"
        private const val PROP_EXPORTED_AT = "exportedAtEpochMillis"

        private fun backupEpochMillis(name: String): Long? {
            if (!name.startsWith(BACKUP_PREFIX) || !name.endsWith(BACKUP_SUFFIX)) return null
            val core = name.substring(
                BACKUP_PREFIX.length,
                name.length - BACKUP_SUFFIX.length,
            )
            if (core.isEmpty() || core.any { !it.isDigit() }) return null
            return core.toLongOrNull()
        }
    }
}
