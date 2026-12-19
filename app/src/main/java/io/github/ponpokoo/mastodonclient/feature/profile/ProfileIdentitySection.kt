package io.github.ponpokoo.mastodonclient.feature.profile

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship
import io.github.ponpokoo.mastodonclient.domain.model.UserProfile
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.currentDisplayLocale
import io.github.ponpokoo.mastodonclient.ui.theme.onProfileFollowedByContainer
import io.github.ponpokoo.mastodonclient.ui.theme.profileFollowedByContainer
import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun ProfileIdentitySection(
    profile: UserProfile,
    relationship: AccountRelationship?,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val handle = profileAccountHandle(profile.author.accountName, profile.url)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val badgeStyle = MaterialTheme.typography.labelSmall
        val handleStyle = MaterialTheme.typography.bodyMedium
        val badgeHorizontalPadding = 8.dp
        val badgeModifier = Modifier
            .padding(start = 8.dp)
            .background(
                MaterialTheme.colorScheme.profileFollowedByContainer,
                CircleShape,
            )
            .padding(horizontal = badgeHorizontalPadding, vertical = 2.dp)
        val badgeWidth = measurer.measure(stringResource(R.string.profile_follows_you), badgeStyle).size.width +
            with(density) { badgeHorizontalPadding.roundToPx() * 2 }
        val handleWidth = measurer.measure(handle, handleStyle).size.width
        val extraWidth = with(density) { (if (profile.locked) 28.dp else 8.dp).roundToPx() }
        val badgeById = handleWidth + badgeWidth + extraWidth <= constraints.maxWidth
        val followed = relationship?.followedBy == true

        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CustomEmojiText(
                    text = profile.author.displayName,
                    emojis = profile.customEmojis,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (followed && !badgeById) {
                    Text(
                        stringResource(R.string.profile_follows_you),
                        badgeModifier,
                        style = badgeStyle,
                        color = MaterialTheme.colorScheme.onProfileFollowedByContainer,
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    handle,
                    Modifier.weight(1f, fill = false),
                    style = handleStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (profile.locked) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.account_locked),
                        modifier = Modifier.padding(start = 4.dp).size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (followed && badgeById) {
                    Text(
                        stringResource(R.string.profile_follows_you),
                        badgeModifier,
                        style = badgeStyle,
                        color = MaterialTheme.colorScheme.onProfileFollowedByContainer,
                        maxLines = 1,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 6.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.profile_joined_date, formatProfileDate(profile.createdAt)),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun profileAccountHandle(accountName: String, profileUrl: String): String {
    if ('@' in accountName) return "@$accountName"
    val host = runCatching { URI(profileUrl).host }.getOrNull().orEmpty()
    return if (host.isBlank()) "@$accountName" else "@$accountName@$host"
}

@Composable
private fun formatProfileDate(createdAt: String?): String {
    val pattern = stringResource(R.string.profile_joined_date_pattern)
    val displayLocale = currentDisplayLocale()
    if (createdAt.isNullOrBlank()) return "—"
    return runCatching {
        LocalDate.parse(createdAt.take(10)).format(DateTimeFormatter.ofPattern(pattern, displayLocale))
    }.getOrDefault(createdAt.take(10))
}
