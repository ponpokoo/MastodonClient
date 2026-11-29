package io.github.ponpokoo.mastodonclient.feature.timeline

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.feature.common.QuantityText
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal sealed interface RelativeTime {
    data object Now : RelativeTime
    data class Elapsed(val text: QuantityText) : RelativeTime
    data class Date(val date: LocalDate, @StringRes val pattern: Int) : RelativeTime
}

@Composable
internal fun relativeTime(value: String, calendarDates: Boolean = true): String =
    when (val time = relativeTimeValue(value, calendarDates = calendarDates)) {
        RelativeTime.Now -> stringResource(R.string.relative_time_now)
        is RelativeTime.Elapsed -> time.text.resolve()
        is RelativeTime.Date -> {
            val pattern = stringResource(time.pattern)
            val displayLocale = currentDisplayLocale()
            val formatter = androidx.compose.runtime.remember(pattern, displayLocale) {
                DateTimeFormatter.ofPattern(pattern, displayLocale)
            }
            time.date.format(formatter)
        }
        null -> ""
    }

internal fun relativeTimeValue(
    value: String,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    calendarDates: Boolean = true,
): RelativeTime? = runCatching {
    val instant = Instant.parse(value)
    val duration = Duration.between(instant, now).coerceAtLeast(Duration.ZERO)
    when {
        duration.seconds < 60 -> RelativeTime.Now
        duration.toMinutes() < 60 -> RelativeTime.Elapsed(QuantityText(R.plurals.relative_time_minutes_ago, duration.toMinutes()))
        duration.toHours() < 24 -> RelativeTime.Elapsed(QuantityText(R.plurals.relative_time_hours_ago, duration.toHours()))
        !calendarDates || duration.toDays() < 7 -> RelativeTime.Elapsed(QuantityText(R.plurals.relative_time_days_ago, duration.toDays()))
        else -> RelativeTime.Date(
            instant.atZone(zone).toLocalDate(),
            if (instant <= now.atZone(zone).minusYears(1).toInstant()) R.string.relative_time_date_with_year
            else R.string.relative_time_date,
        )
    }
}.getOrNull()
