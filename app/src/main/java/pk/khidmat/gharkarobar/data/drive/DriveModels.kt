package pk.khidmat.gharkarobar.data.drive

data class DriveSession(
    val email: String,
    val accessToken: String,
)

open class DriveBackupException(cause: Throwable? = null) : Exception(cause)

class DriveAuthRequiredException(cause: Throwable? = null) : DriveBackupException(cause)

class WrongGoogleAccountException(cause: Throwable? = null) : DriveBackupException(cause)

data class DriveBackupFile(
    val id: String,
    val name: String,
    val createdAtEpochMillis: Long,
    val sizeBytes: Long,
    val appProperties: Map<String, String>,
)

interface DriveBackupStore {
    suspend fun list(accessToken: String): List<DriveBackupFile>

    suspend fun upload(
        accessToken: String,
        name: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveBackupFile

    suspend fun download(accessToken: String, fileId: String): ByteArray

    suspend fun delete(accessToken: String, fileId: String)
}

data class DriveBackupInfo(
    val fileId: String,
    val name: String,
    val epochMillis: Long,
    val sizeBytes: Long,
    val entryCount: Int,
)
