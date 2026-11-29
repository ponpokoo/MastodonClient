package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.feature.common.QuantityText
import java.time.Duration
import io.github.ponpokoo.mastodonclient.domain.model.*
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class PollPresentationTest {
    @Test fun serverMaximumUsesApproximateDaysWithoutChangingOrdinaryDurations() {
        assertEquals(QuantityText(R.plurals.poll_duration_approximate_days, 30), pollDurationText(2_629_746L, 2_629_746L))
        assertEquals(QuantityText(R.plurals.poll_duration_days, 7), pollDurationText(604_800L, 604_800L))
        assertEquals(QuantityText(R.plurals.poll_duration_hours, 1), pollDurationText(3_600L, 3_600L))
        assertEquals(QuantityText(R.plurals.poll_duration_minutes, 30), pollDurationText(1_800L, 2_629_746L))
        assertEquals(QuantityText(R.plurals.poll_duration_seconds, 2_629_746), pollDurationText(2_629_746L))
    }

    private val poll = StatusPoll("poll", "2026-11-02T09:00:00Z", false, true, 18, 10, false,
        emptySet(), listOf(PollOption("apple", 8)))

    @Test fun multipleChoiceUsesVotersAndDoesNotInventPercentagesWhenMissing() {
        assertEquals(0.8f, poll.resultFraction(8)!!, 0.001f)
        assertEquals(0.6f, poll.resultFraction(6)!!, 0.001f)
        assertNull(poll.copy(votersCount = null).resultFraction(8))
        assertNull(poll.resultFraction(null))
        assertEquals(0f, poll.copy(votersCount = 0).resultFraction(0)!!, 0f)
        assertEquals(1f, poll.resultFraction(20)!!, 0f)
    }

    @Test fun singleChoiceUsesVotesAndDeadlineIncludesTheExactEndInstant() {
        assertEquals(0.5f, poll.copy(multiple = false, votesCount = 16).resultFraction(8)!!, 0f)
        assertFalse(poll.hasEnded(Instant.parse("2026-11-02T08:59:59Z")))
        assertTrue(poll.hasEnded(Instant.parse("2026-11-02T09:00:00Z")))
        assertEquals(Duration.ofHours(1), poll.remainingDuration(Instant.parse("2026-11-02T08:00:00Z")))
        assertEquals(Duration.ofSeconds(1), poll.remainingDuration(Instant.parse("2026-11-02T08:59:59Z")))
        assertNull(poll.remainingDuration(Instant.parse("2026-11-02T09:00:00Z")))
        assertTrue(poll.copy(expired = true).hasEnded(Instant.EPOCH))
        assertFalse(poll.copy(expiresAt = null).hasEnded(Instant.now()))
        assertFalse(poll.copy(expiresAt = "invalid").hasEnded(Instant.now()))
    }
}
