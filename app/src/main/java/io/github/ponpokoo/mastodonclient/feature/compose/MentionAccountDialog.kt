package io.github.ponpokoo.mastodonclient.feature.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.domain.model.StatusAuthor
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogCard
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogHeader
import io.github.ponpokoo.mastodonclient.feature.common.AppDialogItemDivider
import io.github.ponpokoo.mastodonclient.feature.common.AppLoadingIndicator
import io.github.ponpokoo.mastodonclient.feature.common.AppModalDialog
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.accountAvatarModel
import io.github.ponpokoo.mastodonclient.feature.common.appDialogCardBorder
import io.github.ponpokoo.mastodonclient.feature.common.appDialogCardColor

internal fun filterMentionAccounts(
    query: String,
    following: List<StatusAuthor>,
    searchResults: List<StatusAuthor>,
): List<StatusAuthor> {
    val trimmed = query.trim().removePrefix("@")
    if (trimmed.isEmpty()) return following
    val matchedFollowing = following.filter { account ->
        account.displayName.contains(trimmed, ignoreCase = true) ||
            account.accountName.contains(trimmed, ignoreCase = true)
    }
    if (searchResults.isEmpty()) return matchedFollowing
    val seenIds = matchedFollowing.mapTo(HashSet()) { it.id }
    val seenNames = matchedFollowing.mapTo(HashSet()) { it.accountName.lowercase() }
    return buildList(matchedFollowing.size + searchResults.size) {
        addAll(matchedFollowing)
        searchResults.forEach { account ->
            val lowerName = account.accountName.lowercase()
            if (seenIds.add(account.id) && seenNames.add(lowerName)) {
                add(account)
            }
        }
    }
}

internal fun isMentionInserted(text: String, accountName: String): Boolean =
    Regex("(^|\\s)${Regex.escape("@$accountName")}(?=\\s|$)").containsMatchIn(text)

@Composable
internal fun MentionAccountDialog(
    query: String,
    following: List<StatusAuthor>,
    searchResults: List<StatusAuthor>,
    currentText: String,
    isLoadingFollowing: Boolean,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSelect: (StatusAuthor) -> Unit,
    onDismiss: () -> Unit,
) {
    val maxHeight = LocalWindowInfo.current.containerDpSize.height * 0.72f
    val trimmedQuery = query.trim().removePrefix("@")
    val isQueryActive = trimmedQuery.isNotEmpty()
    val accounts = remember(query, following, searchResults) {
        filterMentionAccounts(query, following, searchResults)
    }
    val searchDescription = stringResource(R.string.search_accounts)

    AppModalDialog(
        onDismiss = onDismiss,
        maxWidth = 360.dp,
        maxHeight = maxHeight,
    ) {
        AppDialogHeader(
            title = stringResource(R.string.compose_mention_account_title),
            closeContentDescription = stringResource(R.string.action_close),
            onDismiss = onDismiss,
            maxLines = 1,
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            shape = CircleShape,
            color = appDialogCardColor(),
            border = appDialogCardBorder(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = searchDescription },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.search_clear_input),
                                onClick = onClearQuery,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.search_clear_input),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        AppDialogCard(modifier = Modifier.weight(1f, fill = false)) {
            when {
                !isQueryActive && isLoadingFollowing -> Box(
                    Modifier.fillMaxWidth().height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppLoadingIndicator()
                }
                isQueryActive && accounts.isEmpty() && isSearching -> Box(
                    Modifier.fillMaxWidth().height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppLoadingIndicator()
                }
                accounts.isEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(
                            if (isQueryActive) R.string.search_accounts_empty
                            else R.string.compose_mentions_empty,
                        ),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    if (!isQueryActive) {
                        item(key = "mention_following_header") {
                            Text(
                                stringResource(R.string.account_following),
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    itemsIndexed(accounts, key = { _, it -> it.id }) { index, account ->
                        val inserted = remember(currentText, account.accountName) {
                            isMentionInserted(currentText, account.accountName)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(account) }
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = accountAvatarModel(account.avatarUrl),
                                contentDescription = null,
                                modifier = Modifier.size(36.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                CustomEmojiText(
                                    account.displayName,
                                    account.customEmojis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "@${account.accountName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (inserted) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (index < accounts.lastIndex) {
                            AppDialogItemDivider(startIndent = 64.dp, endIndent = 16.dp)
                        }
                    }
                }
            }
        }
    }
}
