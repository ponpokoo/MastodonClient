package io.github.ponpokoo.mastodonclient.feature.status

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.StatusPoll
import io.github.ponpokoo.mastodonclient.feature.common.QuantityText
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToLong

internal fun pollDurationText(seconds: Long, maxExpiration: Long? = null): QuantityText = when {
    seconds == maxExpiration && seconds >= 86_400L && seconds % 86_400L != 0L ->
        QuantityText(R.plurals.poll_duration_approximate_days, (seconds / 86_400.0).roundToLong())
    seconds % 86_400L == 0L -> QuantityText(R.plurals.poll_duration_days, seconds / 86_400L)
    seconds % 3_600L == 0L -> QuantityText(R.plurals.poll_duration_hours, seconds / 3_600L)
    seconds % 60L == 0L -> QuantityText(R.plurals.poll_duration_minutes, seconds / 60L)
    else -> QuantityText(R.plurals.poll_duration_seconds, seconds)
}

@Composable
internal fun pollDurationLabel(seconds: Long, maxExpiration: Long? = null): String =
    pollDurationText(seconds, maxExpiration).resolve()

internal fun StatusPoll.expirationInstant(): Instant? = expiresAt?.let {
    runCatching { Instant.parse(it) }.getOrNull()
}

internal fun StatusPoll.hasEnded(now: Instant): Boolean = expired || expirationInstant()?.let { !it.isAfter(now) } == true

internal fun StatusPoll.remainingDuration(now: Instant): Duration? {
    val end = expirationInstant() ?: return null
    if (hasEnded(now)) return null
    return Duration.between(now, end)
}

@Composable
internal fun StatusPoll.remainingLabel(now: Instant): String? {
    val seconds = remainingDuration(now)?.seconds ?: return null
    return when {
        seconds >= 86_400 -> QuantityText(R.plurals.poll_remaining_days, seconds / 86_400L).resolve()
        seconds >= 3_600 -> QuantityText(R.plurals.poll_remaining_hours, seconds / 3_600L).resolve()
        seconds >= 60 -> QuantityText(R.plurals.poll_remaining_minutes, seconds / 60L).resolve()
        else -> stringResource(R.string.poll_ending_soon)
    }
}

/** A missing voter count must not silently change the meaning of multiple-choice percentages. */
internal fun StatusPoll.resultFraction(optionVotes: Long?): Float? {
    if (optionVotes == null) return null
    val denominator = if (multiple) votersCount ?: return null else votesCount
    return if (denominator <= 0) 0f else (optionVotes.toDouble() / denominator).toFloat().coerceIn(0f, 1f)
}
