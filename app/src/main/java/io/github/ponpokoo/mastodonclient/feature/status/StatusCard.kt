package io.github.ponpokoo.mastodonclient.feature.status

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import io.github.ponpokoo.mastodonclient.domain.model.QuoteMode
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.LocaleManagerCompat
import io.github.ponpokoo.mastodonclient.domain.model.MediaAttachment
import io.github.ponpokoo.mastodonclient.domain.model.TimelineStatus
import io.github.ponpokoo.mastodonclient.domain.model.EmojiReaction
import io.github.ponpokoo.mastodonclient.domain.model.mentionedAccountIdFor
import io.github.ponpokoo.mastodonclient.domain.model.replyToAccountName
import io.github.ponpokoo.mastodonclient.feature.common.StatusContentText
import io.github.ponpokoo.mastodonclient.feature.common.CustomEmojiText
import io.github.ponpokoo.mastodonclient.feature.common.ContentWarning
import io.github.ponpokoo.mastodonclient.feature.common.FilterWarning
import io.github.ponpokoo.mastodonclient.core.preferences.AvatarIconSize
import io.github.ponpokoo.mastodonclient.feature.common.LocalReadingSettings
import io.github.ponpokoo.mastodonclient.feature.timeline.ReactionPickerSheet
import io.github.ponpokoo.mastodonclient.feature.emoji.EmojiPickerSheetMotion

internal val LocalReactionListOpener = staticCompositionLocalOf<((String, EmojiReaction) -> Unit)?> { null }
internal val LocalFavouriteListOpener = staticCompositionLocalOf<((String) -> Unit)?> { null }

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun StatusCard(
    status: TimelineStatus,
    onStatusClick: ((String) -> Unit)?,
    onAuthorClick: ((String) -> Unit)? = null,
    onMediaClick: ((List<MediaAttachment>, Int) -> Unit)? = null,
    onOpenLink: (String) -> Unit = {},
    actions: StatusActions = StatusActions(),
    onReactionLongPress: ((EmojiReaction) -> Unit)? = null,
    onMoreClick: ((TimelineStatus, Boolean) -> Unit)? = null,
    onUnavailableAction: (String) -> Unit,
    preferences: StatusDisplayPreferences = StatusDisplayPreferences(),
    fullWidthContent: Boolean = false,
    isVotingPoll: Boolean = false,
    afterActions: (@Composable () -> Unit)? = null,
    authorAvatarResource: Int? = null,
    useTimelineImagePreviews: Boolean = false,
    collapseLongContent: Boolean = true,
    reactionPickerMotion: EmojiPickerSheetMotion = EmojiPickerSheetMotion.HeaderOnly,
    showBoostAttribution: Boolean = true,
    enableBodySelection: Boolean = false,
    topPadding: Dp = 12.dp,
) {
    val onReply = actions.onReply?.let { handler -> { handler(status) } }
    val onBoost = actions.onBoost?.let { handler -> { handler(status) } }
    val onQuote = actions.onQuote?.let { handler -> { mode: QuoteMode -> handler(status, mode) } }
    val onFavourite = actions.onFavourite?.let { handler -> { handler(status) } }
    val onBookmark = actions.onBookmark?.let { handler -> { handler(status) } }
    val onReact = actions.onReact?.let { handler -> { emoji: String? -> handler(status, emoji) } }
    val onVotePoll = actions.onVotePoll?.let { handler -> { choices: Set<Int> -> handler(status, choices) } }
    val displayPreferences = preferences.timelineDisplay
    if (status.filterDisplay.hidden) return
    var filterRevealed by rememberSaveable(status.filterScope, status.statusId, status.filterDisplay.warnings) { mutableStateOf(false) }
    val filterContentVisible = status.filterDisplay.warnings.isEmpty() || filterRevealed
    val translationUi = LocalStatusTranslation.current
    val reading = LocalReadingSettings.current
    // An untouched card follows local preferences; a manual choice survives setting changes.
    var contentOverride by rememberSaveable(reading.accountKey, status.filterScope, status.statusId, status.spoilerText) { mutableStateOf<Boolean?>(null) }
    val contentExpanded = contentOverride ?: (status.spoilerText.isBlank() || reading.preferences.expandSpoilers)
    // Keep media choices alive while CW or filters remove the media content.
    val mediaState = rememberStatusMediaState(status)
    var reactionPickerOpen by rememberSaveable(status.filterScope, status.statusId) { mutableStateOf(false) }
    val reactionListOpener = LocalReactionListOpener.current
    val serverCapabilities = io.github.ponpokoo.mastodonclient.feature.common.LocalServerCapabilities.current
    val canOpenReactionPicker = serverCapabilities.supportsReactionActions && onReact != null
    if (reactionPickerOpen && !canOpenReactionPicker) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            reactionPickerOpen = false
        }
    }
    val favouriteListOpener = LocalFavouriteListOpener.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val avatarSize = when (displayPreferences.avatarIconSize) {
        AvatarIconSize.Small -> 40.dp
        AvatarIconSize.Standard -> 44.dp
        AvatarIconSize.Large -> 56.dp
    }
    val contentStart = avatarSize + 8.dp
    val headerEdgeShift = if (onMoreClick == null) 0.dp else 16.dp

    Column(
        modifier = Modifier.fillMaxWidth()
            .then(if (onStatusClick == null || !filterContentVisible) Modifier else Modifier.clickable { onStatusClick(status.statusId) })
            .padding(start = 8.dp, top = topPadding, end = 16.dp, bottom = 2.dp)
            .testTag("timeline_status"),
    ) {
        StatusCardHeader(
            status = status,
            displayPreferences = displayPreferences,
            avatarSize = avatarSize,
            contentStart = contentStart,
            headerEdgeShift = headerEdgeShift,
            authorAvatarResource = authorAvatarResource,
            showBoostAttribution = showBoostAttribution,
            onAuthorClick = onAuthorClick,
            onMore = onMoreClick?.let { handler -> { handler(status, filterContentVisible && contentExpanded) } },
        )

        Column(modifier = Modifier.padding(start = if (fullWidthContent) 8.dp else contentStart)) {
            if (status.filterDisplay.warnings.isNotEmpty()) FilterWarning(
                status.filterDisplay.warnings, filterRevealed, { filterRevealed = !filterRevealed },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = displayPreferences.fontSize.spValue(),
                    lineHeight = displayPreferences.lineHeightSp().sp,
                ),
            )
            if (!filterContentVisible) return@Column
            status.replyToAccountName()?.let { accountName ->
                Text(
                    text = stringResource(R.string.post_replying_to, accountName),
                    modifier = Modifier
                        .then(
                            if (onAuthorClick == null || status.inReplyToAccountId == null) Modifier
                            else Modifier.clickable { onAuthorClick(status.inReplyToAccountId) },
                        )
                        .padding(top = 2.dp)
                        .testTag("status_reply_target"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (status.spoilerText.isNotBlank()) {
                ContentWarning(
                    expanded = contentExpanded,
                    onToggle = { contentOverride = !contentExpanded },
                ) {
                    CustomEmojiText(
                        text = status.spoilerText,
                        emojis = status.customEmojis,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = displayPreferences.fontSize.spValue(),
                            lineHeight = displayPreferences.lineHeightSp().sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            val bodyContent: @Composable () -> Unit = {
                if (status.contentHtml.isNotBlank()) {
                    val translation = translationUi.entryFor(status)?.takeIf { it.showingTranslation && it.result != null }
                    val contentHtml = translation?.result?.contentHtml ?: status.contentHtml
                    val bodyLanguage = translation?.let {
                        translationLocale(it.result?.language)?.toLanguageTag() ?: it.requestedLanguage
                    } ?: status.language
                    val configuration = LocalConfiguration.current
                    val bodyLocales = remember(context, configuration, bodyLanguage) {
                        statusBodyLocales(bodyLanguage, LocaleManagerCompat.getSystemLocales(context).toLanguageTags())
                    }
                    val body: @Composable (Int, ((TextLayoutResult) -> Unit)?) -> Unit = { maxLines, onLayout ->
                        StatusContentText(
                            contentHtml = contentHtml,
                            customEmojis = status.customEmojis,
                            modifier = Modifier.padding(top = if (status.spoilerText.isBlank()) 4.dp else 0.dp),
                            emojiHeight = 24.dp,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = displayPreferences.fontSize.spValue(),
                                lineHeight = displayPreferences.lineHeightSp().sp,
                                localeList = bodyLocales,
                            ),
                            onLinkClick = { link ->
                                val accountId = status.mentionedAccountIdFor(link)
                                if (accountId != null && onAuthorClick != null) onAuthorClick(accountId)
                                else onOpenLink(link)
                            },
                            onNonLinkClick = onStatusClick?.let { { it(status.statusId) } },
                            maxLines = maxLines,
                            onTextLayout = onLayout,
                            enableSelection = enableBodySelection,
                        )
                    }
                    if (collapseLongContent && status.spoilerText.isBlank()) {
                        key(reading.transientSessionKey, status.filterScope, status.timelineId, status.statusId, contentHtml) {
                            CollapsibleStatusBody(
                                accountKey = reading.transientSessionKey,
                                filterScope = status.filterScope,
                                timelineId = status.timelineId,
                                statusId = status.statusId,
                                contentHtml = contentHtml,
                            ) { maxLines, onLayout -> body(maxLines, onLayout) }
                        }
                    } else body(Int.MAX_VALUE, null)
                    if (translation != null) {
                        StatusTranslationFooter(translation) { translationUi.showOriginal(translation.key) }
                    }
                }
                status.poll?.let { poll ->
                    Spacer(Modifier.height(8.dp))
                    PollCard(poll, onVote = onVotePoll, voting = isVotingPoll)
                }
                StatusMediaSection(
                    status = status,
                    state = mediaState,
                    preferences = preferences,
                    onMediaClick = onMediaClick,
                    useTimelineImagePreviews = useTimelineImagePreviews,
                )
                status.previewCard?.let { card ->
                    Spacer(Modifier.height(8.dp))
                    StatusLinkPreview(
                        card = card,
                        hasMediaAttachments = status.mediaAttachments.isNotEmpty(),
                        thumbnailSize = displayPreferences.thumbnailSize,
                        onClick = { onOpenLink(card.url) },
                    )
                }
            }
            if (status.spoilerText.isNotBlank()) {
                val motionScheme = MaterialTheme.motionScheme
                AnimatedVisibility(
                    visible = contentExpanded,
                    enter = expandVertically(
                        animationSpec = motionScheme.fastSpatialSpec(),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
                    exit = shrinkVertically(
                        animationSpec = motionScheme.fastSpatialSpec(),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        bodyContent()
                    }
                }
            } else {
                bodyContent()
            }
            if (displayPreferences.showReactions && status.reactions.isNotEmpty()) {
                StatusCardReactions(
                    status = status,
                    supportsReactionActions = serverCapabilities.supportsReactionActions,
                    onReact = onReact,
                    onReactionLongPress = onReactionLongPress,
                    reactionListOpener = reactionListOpener,
                )
            }
            Spacer(Modifier.height(4.dp))
            StatusActionRow(
                status = status,
                onReply = onReply,
                onBoost = onBoost,
                onQuote = onQuote,
                onFavourite = onFavourite,
                onFavouriteLongClick = favouriteListOpener?.takeIf { status.favouritesCount > 0 }?.let { opener ->
                    { opener(status.statusId) }
                },
                onReaction = onReact?.let { { reactionPickerOpen = true } },
                onShare = {
                    val url = status.url
                    if (url == null) {
                        onUnavailableAction(resources.getString(R.string.action_share))
                    } else {
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, url)
                                },
                                resources.getString(R.string.post_share_title),
                            ),
                        )
                    }
                },
                onBookmark = onBookmark,
                preferences = displayPreferences,
            )
            afterActions?.let { content ->
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }

    if (reactionPickerOpen && canOpenReactionPicker) {
        ReactionPickerSheet(
            motion = reactionPickerMotion,
            onDismiss = { reactionPickerOpen = false },
            onSelected = { emoji ->
                reactionPickerOpen = false
                onReact(emoji)
            },
        )
    }
}

private fun statusBodyLocales(language: String?, systemLanguageTags: String): LocaleList {
    val postLocale = translationLocale(language)
    val tags = (listOfNotNull(postLocale?.toLanguageTag()) + systemLanguageTags.split(','))
        .filter(String::isNotEmpty)
        .distinct()
    return if (tags.isEmpty()) LocaleList.current else LocaleList(tags.joinToString(","))
}
