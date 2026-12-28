package pk.khidmat.gharkarobar.data.backup

open class BackupException(cause: Throwable? = null) : Exception(cause)

class InvalidBackupException(cause: Throwable? = null) : BackupException(cause)

class UnsupportedBackupVersionException(cause: Throwable? = null) : BackupException(cause)

class BackupAuthenticationException(cause: Throwable? = null) : BackupException(cause)

class WeakBackupPasswordException(cause: Throwable? = null) : BackupException(cause)
