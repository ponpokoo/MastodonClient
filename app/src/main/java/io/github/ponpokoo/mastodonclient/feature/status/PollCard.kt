package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.feature.common.QuantityText
import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ponpokoo.mastodonclient.domain.model.StatusPoll
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import io.github.ponpokoo.mastodonclient.ui.theme.appCardBorder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal data class PollVoteUiState(val sessionKey: String? = null, val pendingIds: Set<String> = emptySet())
internal val LocalPollVoteState = staticCompositionLocalOf { PollVoteUiState() }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PollCard(poll: StatusPoll, onVote: ((Set<Int>) -> Unit)?, voting: Boolean = false) {
    val shared = LocalPollVoteState.current
    val isVoting = voting || poll.id in shared.pendingIds
    var choices by rememberSaveable(shared.sessionKey, poll.id, poll.options.map { it.title }, poll.ownVotes) {
        mutableStateOf(poll.ownVotes)
    }
    var now by remember(poll.expiresAt) { mutableStateOf(Instant.now()) }
    LifecycleResumeEffect(poll.expiresAt) {
        now = Instant.now()
        onPauseOrDispose { }
    }
    val expiration = remember(poll.expiresAt) { poll.expirationInstant() }
    LaunchedEffect(expiration, now, poll.expired) {
        if (!poll.expired && expiration != null && expiration.isAfter(now)) {
            // Local deadline only; do not poll the server or invent final results.
            val wait = runCatching { java.time.Duration.between(Instant.now(), expiration).toMillis() }
                .getOrDefault(Long.MAX_VALUE).coerceAtLeast(1L)
            delay(minOf(wait, 60_000L))
            now = Instant.now()
        }
    }
    val ended = poll.hasEnded(now)
    val canVote = !ended && poll.voted != true && onVote != null
    val hidden = poll.options.any { it.votesCount == null }
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("status_poll"),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        border = appCardBorder(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.settings_composer_action_poll), style = MaterialTheme.typography.titleSmall)
                if (poll.multiple) {
                    Text(
                        stringResource(R.string.poll_multiple_choices),
                        modifier = Modifier.clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (poll.voted == true) {
                    Text(
                        stringResource(R.string.poll_voted),
                        modifier = Modifier.clip(CircleShape)
                            .background(colors.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.onPrimaryContainer,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                poll.options.forEachIndexed { index, option ->
                    val selected = index in choices
                    val isOwnVote = !canVote && index in poll.ownVotes
                    val fraction = poll.resultFraction(option.votesCount)
                    val animatedFraction by animateFloatAsState(
                        targetValue = fraction ?: 0f,
                        animationSpec = motionScheme.defaultSpatialSpec(),
                        label = "pollBarFraction",
                    )
                    val rowShape = RoundedCornerShape(if (canVote) 14.dp else 12.dp)
                    val rowBackground by animateColorAsState(
                        targetValue = if (canVote && selected) colors.secondaryContainer else colors.surfaceContainerHigh,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "pollOptionBackground",
                    )
                    val rowBorder by animateColorAsState(
                        targetValue = if (canVote && selected) colors.primary else Color.Transparent,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "pollOptionBorder",
                    )
                    val input = when {
                        !canVote -> Modifier
                        poll.multiple -> Modifier.toggleable(selected, enabled = !isVoting, role = Role.Checkbox) {
                            choices = choices.toMutableSet().apply { if (!add(index)) remove(index) }
                        }
                        else -> Modifier.selectable(selected, enabled = !isVoting, role = Role.RadioButton) { choices = setOf(index) }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .clip(rowShape)
                            .background(rowBackground)
                            .then(if (canVote) Modifier.border(BorderStroke(1.dp, rowBorder), rowShape) else Modifier)
                            .then(input)
                            .heightIn(min = if (canVote) 48.dp else 40.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (fraction != null && animatedFraction > 0f) {
                            Box(
                                Modifier.matchParentSize(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    Modifier.fillMaxWidth(animatedFraction).fillMaxHeight()
                                        .clip(rowShape)
                                        .background(colors.primary.copy(alpha = if (isOwnVote) 0.24f else 0.14f)),
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (canVote) {
                                if (poll.multiple) Checkbox(checked = selected, onCheckedChange = null, enabled = !isVoting)
                                else RadioButton(selected = selected, onClick = null, enabled = !isVoting)
                                Spacer(Modifier.width(8.dp))
                            }
                            CustomEmojiText(
                                text = option.title,
                                emojis = poll.customEmojis,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isOwnVote || (canVote && selected)) FontWeight.SemiBold else null,
                            )
                            if (isOwnVote) Text(" ✓", color = colors.primary, fontWeight = FontWeight.SemiBold)
                            option.votesCount?.let { count ->
                                Spacer(Modifier.width(8.dp))
                                val label = when {
                                    poll.multiple && poll.votersCount != null -> QuantityText(R.plurals.poll_voter_count, count).resolve()
                                    else -> QuantityText(R.plurals.poll_vote_count, count).resolve()
                                }
                                Text(
                                    if (fraction == null) label else stringResource(R.string.poll_count_with_percentage, label, (fraction * 100).roundToInt()),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = if (isOwnVote) FontWeight.SemiBold else MaterialTheme.typography.labelMedium.fontWeight,
                                    color = if (isOwnVote) colors.primary else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (hidden) Text(
                if (ended) stringResource(R.string.poll_results_unavailable) else stringResource(R.string.poll_results_hidden),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            if (canVote) Button(
                onClick = { onVote(choices) },
                enabled = choices.isNotEmpty() && !isVoting,
                shapes = ButtonDefaults.shapes(shape = CircleShape, pressedShape = RoundedCornerShape(10.dp)),
                modifier = Modifier.align(Alignment.End).testTag("poll_vote"),
            ) { Text(if (isVoting) stringResource(R.string.poll_voting) else stringResource(R.string.poll_vote)) }
            val voteCount = poll.votersCount?.let { QuantityText(R.plurals.poll_voted_count, it).resolve() }
                ?: QuantityText(R.plurals.poll_vote_count, poll.votesCount.coerceAtLeast(0)).resolve()
            val availability = if (ended) stringResource(R.string.poll_closed)
                else poll.remainingLabel(now) ?: stringResource(R.string.poll_open)
            Text(
                stringResource(R.string.poll_summary, availability, voteCount),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
            expiration?.let {
                val pattern = stringResource(R.string.poll_expiration_date_pattern)
                val displayLocale = currentDisplayLocale()
                val formatter = remember(pattern, displayLocale) { DateTimeFormatter.ofPattern(pattern, displayLocale) }
                Text(stringResource(R.string.poll_expiration_date, formatter.format(it.atZone(ZoneId.systemDefault()))),
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
