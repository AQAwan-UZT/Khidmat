package pk.khidmat.gharkarobar.testing

import pk.khidmat.gharkarobar.data.drive.BackupScheduler

/**
 * In-memory [BackupScheduler] that records schedule and cancel calls.
 */
class FakeBackupScheduler : BackupScheduler {
    var scheduled: Boolean = false
        private set
    var scheduleCalls: Int = 0
        private set
    var cancelCalls: Int = 0
        private set

    override fun schedule() {
        scheduleCalls++
        scheduled = true
    }

    override fun cancel() {
        cancelCalls++
        scheduled = false
    }
}
