package pk.khidmat.gharkarobar.ui.lock

object AppLockPolicy {
    private const val DEFAULT_GRACE_MILLIS = 60_000L

    fun shouldLockAfterBackground(
        nowMillis: Long,
        backgroundedAtMillis: Long?,
        graceMillis: Long = DEFAULT_GRACE_MILLIS,
    ): Boolean {
        if (backgroundedAtMillis == null) return false
        return nowMillis - backgroundedAtMillis >= graceMillis
    }
}
