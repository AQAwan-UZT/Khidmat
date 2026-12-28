package pk.khidmat.gharkarobar.domain.time

import java.time.Instant
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class DateRangesTest {
    @Test fun `karachi day boundary is 19 00 UTC in winter`() {
        val range = DateRanges.day(Instant.parse("2026-12-27T19:10:00Z").toEpochMilli())
        assertEquals(Instant.parse("2026-12-27T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2026-12-28T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `week starts monday in karachi`() {
        val range = DateRanges.week(Instant.parse("2026-12-27T19:10:00Z").toEpochMilli()) // Mon 00:10 PKT
        assertEquals(Instant.parse("2026-12-27T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2027-01-03T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `month range covers the whole karachi month`() {
        val range = DateRanges.month(YearMonth.of(2026, 2))
        assertEquals(Instant.parse("2026-01-31T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2026-02-28T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `week start includes sunday in same week`() {
        val range = DateRanges.week(Instant.parse("2027-01-03T18:59:59Z").toEpochMilli()) // Sun 23:59:59 PKT
        assertEquals(Instant.parse("2026-12-27T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2027-01-03T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `day range handles utc pkt boundary`() {
        val beforeMidnightPkt = DateRanges.day(Instant.parse("2026-12-27T18:59:59Z").toEpochMilli())
        assertEquals(Instant.parse("2026-12-26T19:00:00Z").toEpochMilli(), beforeMidnightPkt.fromInclusive)
        assertEquals(Instant.parse("2026-12-27T19:00:00Z").toEpochMilli(), beforeMidnightPkt.toExclusive)
    }

    @Test fun `month handles leap year boundary`() {
        val range = DateRanges.month(YearMonth.of(2024, 2))
        assertEquals(Instant.parse("2024-01-31T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2024-02-29T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `day range is inclusive exclusive`() {
        val range = DateRanges.day(Instant.parse("2026-06-15T12:00:00Z").toEpochMilli())
        val start = Instant.parse("2026-06-14T19:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-06-15T19:00:00Z").toEpochMilli()
        assertEquals(start, range.fromInclusive)
        assertEquals(end, range.toExclusive)
        assert(start in range.fromInclusive until range.toExclusive)
        assert(end - 1 in range.fromInclusive until range.toExclusive)
        assert(end !in range.fromInclusive until range.toExclusive)
    }
}
