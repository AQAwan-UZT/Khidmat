package pk.khidmat.gharkarobar.testing

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import pk.khidmat.gharkarobar.data.drive.DriveBackupFile
import pk.khidmat.gharkarobar.data.drive.DriveBackupRepository
import pk.khidmat.gharkarobar.data.drive.DriveBackupStore

/**
 * In-memory [DriveBackupStore] used by Drive backup tests. It never touches Google services.
 */
class FakeDriveStore : DriveBackupStore {
    val files: MutableList<DriveBackupFile> = mutableListOf()
    private val contents: MutableMap<String, ByteArray> = mutableMapOf()
    private var nextId = 1

    var uploadCount: Int = 0
        private set
    var listCalls: Int = 0
        private set
    var downloadCalls: Int = 0
        private set
    var deleteCalls: Int = 0
        private set
    var totalCalls: Int = 0
        private set

    var failUpload: IOException? = null
    var failDownload: IOException? = null
    var failDelete: IOException? = null
    var failList: IOException? = null

    /** When set, this many list calls succeed before [failList] (or an IOException) is thrown. */
    var failListAfterCalls: Int? = null
    private var listCallsSinceFailureArmed = 0

    /** Throws [failDelete] only after this many successful deletes while it is set. */
    var deleteFailureAfter: Int = 0
    private var deletesSinceFailureArmed = 0

    /** Optional non-IOException failure for upload (e.g. DriveAuthRequiredException). */
    var uploadThrowable: Throwable? = null

    /** When set, pauses [list] on this 1-based call number until completed. */
    var listGate: CompletableDeferred<Unit>? = null
    var listGateCallNumber: Int = 1

    fun seed(
        name: String,
        bytes: ByteArray = "seed".toByteArray(),
        appProperties: Map<String, String> = emptyMap(),
        id: String = "seed-${nextId++}",
        createdAtEpochMillis: Long = parseEpochMillis(name) ?: 0L,
    ): DriveBackupFile {
        val file = DriveBackupFile(
            id = id,
            name = name,
            createdAtEpochMillis = createdAtEpochMillis,
            sizeBytes = bytes.size.toLong(),
            appProperties = appProperties,
        )
        files.add(file)
        contents[id] = bytes.copyOf()
        return file
    }

    fun bytesOf(fileId: String): ByteArray? = contents[fileId]?.copyOf()

    override suspend fun list(accessToken: String): List<DriveBackupFile> {
        totalCalls++
        listCalls++
        val gate = listGate
        if (gate != null && listCalls == listGateCallNumber) gate.await()
        val failAfter = failListAfterCalls
        if (failAfter != null) {
            if (listCallsSinceFailureArmed >= failAfter) {
                listCallsSinceFailureArmed = 0
                throw failList ?: IOException("list failed")
            }
            listCallsSinceFailureArmed++
            return files.toList()
        }
        failList?.let { throw it }
        return files.toList()
    }

    override suspend fun upload(
        accessToken: String,
        name: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveBackupFile {
        totalCalls++
        uploadCount++
        uploadThrowable?.let { throw it }
        failUpload?.let { throw it }
        val file = DriveBackupFile(
            id = "file-${nextId++}",
            name = name,
            createdAtEpochMillis = parseEpochMillis(name) ?: 0L,
            sizeBytes = bytes.size.toLong(),
            appProperties = appProperties,
        )
        files.add(file)
        contents[file.id] = bytes.copyOf()
        return file
    }

    override suspend fun download(accessToken: String, fileId: String): ByteArray {
        totalCalls++
        downloadCalls++
        failDownload?.let { throw it }
        val bytes = contents[fileId] ?: throw IOException("Missing fake file $fileId")
        return bytes.copyOf()
    }

    override suspend fun delete(accessToken: String, fileId: String) {
        totalCalls++
        deleteCalls++
        val failure = failDelete
        if (failure != null) {
            if (deletesSinceFailureArmed >= deleteFailureAfter) {
                deletesSinceFailureArmed = 0
                throw failure
            }
            deletesSinceFailureArmed++
        }
        val removed = files.removeAll { it.id == fileId }
        if (!removed) throw IOException("Missing fake file $fileId")
        contents.remove(fileId)
    }

    companion object {
        private fun parseEpochMillis(name: String): Long? {
            if (!name.startsWith(DriveBackupRepository.BACKUP_PREFIX)) return null
            if (!name.endsWith(DriveBackupRepository.BACKUP_SUFFIX)) return null
            return name
                .removePrefix(DriveBackupRepository.BACKUP_PREFIX)
                .removeSuffix(DriveBackupRepository.BACKUP_SUFFIX)
                .toLongOrNull()
        }
    }
}
