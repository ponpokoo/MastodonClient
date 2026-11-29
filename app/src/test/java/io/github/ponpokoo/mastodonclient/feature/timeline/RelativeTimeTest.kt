package io.github.ponpokoo.mastodonclient.feature.timeline

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.feature.common.QuantityText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class RelativeTimeTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val now = Instant.parse("2026-10-01T03:00:00Z")

    @Test fun includesYearFromTheOneYearBoundary() {
        assertEquals(RelativeTime.Date(LocalDate.parse("2025-10-01"), R.string.relative_time_date), relativeTimeValue("2025-10-01T03:00:01Z", now, zone))
        assertEquals(RelativeTime.Date(LocalDate.parse("2025-10-01"), R.string.relative_time_date_with_year), relativeTimeValue("2025-10-01T03:00:00Z", now, zone))
        assertEquals(RelativeTime.Date(LocalDate.parse("2024-09-30"), R.string.relative_time_date_with_year), relativeTimeValue("2024-09-30T03:00:00Z", now, zone))
    }

    @Test fun usesCalendarYearsAcrossLeapYearsAndLocalDates() {
        val leapYearNow = Instant.parse("2024-03-01T00:00:00Z")
        assertEquals(RelativeTime.Date(LocalDate.parse("2023-03-01"), R.string.relative_time_date), relativeTimeValue("2023-03-01T00:00:01Z", leapYearNow, zone))
        assertEquals(RelativeTime.Date(LocalDate.parse("2023-03-01"), R.string.relative_time_date_with_year), relativeTimeValue("2023-03-01T00:00:00Z", leapYearNow, zone))
        assertEquals(RelativeTime.Date(LocalDate.parse("2025-10-01"), R.string.relative_time_date_with_year), relativeTimeValue("2025-09-30T16:00:00Z", now, zone))
    }

    @Test fun preservesRecentFutureAndInvalidTimestampHandling() {
        assertEquals(RelativeTime.Now, relativeTimeValue(now.plusSeconds(60).toString(), now, zone))
        assertEquals(RelativeTime.Elapsed(QuantityText(R.plurals.relative_time_minutes_ago, 5)), relativeTimeValue(now.minusSeconds(300).toString(), now, zone))
        assertEquals(RelativeTime.Elapsed(QuantityText(R.plurals.relative_time_hours_ago, 2)), relativeTimeValue(now.minusSeconds(7200).toString(), now, zone))
        assertEquals(RelativeTime.Elapsed(QuantityText(R.plurals.relative_time_days_ago, 3)), relativeTimeValue(now.minusSeconds(259200).toString(), now, zone))
        assertEquals(RelativeTime.Date(LocalDate.parse("2026-09-24"), R.string.relative_time_date), relativeTimeValue(now.minusSeconds(604800).toString(), now, zone))
        assertEquals(null, relativeTimeValue("invalid", now, zone))
    }
}
