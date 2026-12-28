package pk.khidmat.gharkarobar.domain.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class MillisRange(val fromInclusive: Long, val toExclusive: Long)

object DateRanges {
    val KARACHI: ZoneId = ZoneId.of("Asia/Karachi")

    fun day(atMillis: Long, zone: ZoneId = KARACHI): MillisRange {
        val date = localDate(atMillis, zone)
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return MillisRange(start, end)
    }

    fun week(atMillis: Long, zone: ZoneId = KARACHI): MillisRange {
        val monday = localDate(atMillis, zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = monday.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        return MillisRange(start, end)
    }

    fun month(yearMonth: YearMonth, zone: ZoneId = KARACHI): MillisRange {
        val startDate = yearMonth.atDay(1)
        val endDate = yearMonth.plusMonths(1).atDay(1)
        return MillisRange(
            fromInclusive = startDate.atStartOfDay(zone).toInstant().toEpochMilli(),
            toExclusive = endDate.atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }

    private fun localDate(atMillis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
}
