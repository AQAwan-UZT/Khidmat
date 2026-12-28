package pk.khidmat.gharkarobar.testing

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import pk.khidmat.gharkarobar.domain.time.DateRanges

/**
 * Test clock whose [nowMillis] can be advanced deterministically.
 */
class MutableClock(
    var nowMillis: Long,
    private val zone: ZoneId = DateRanges.KARACHI,
) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(nowMillis, zone)

    override fun instant(): Instant = Instant.ofEpochMilli(nowMillis)

    override fun millis(): Long = nowMillis
}
