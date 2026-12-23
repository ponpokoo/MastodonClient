package io.github.ponpokoo.mastodonclient.feature.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.SentimentSatisfiedAlt
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R
import io.github.ponpokoo.mastodonclient.core.preferences.ComposerAction
import io.github.ponpokoo.mastodonclient.ui.theme.composeSubmitContainer
import io.github.ponpokoo.mastodonclient.ui.theme.composeSubmitPressedContainer
import io.github.ponpokoo.mastodonclient.ui.theme.onComposeSubmitContainer

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComposerBottomBar(
    state: ComposePostUiState,
    isEditing: Boolean,
    isReply: Boolean,
    cwEnabled: Boolean,
    hasContent: Boolean,
    onAction: (ComposerAction) -> Unit,
    onSubmit: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                    .testTag("compose_action_bar"),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.preferences.composerActionOrder
                    .filterNot { it in state.preferences.hiddenComposerActions }
                    .forEach { action ->
                        when (action) {
                            ComposerAction.Media -> ComposerToolbarButton(
                                icon = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.compose_attach_image_or_video),
                                active = state.attachments.isNotEmpty(),
                                enabled = !state.isImportingMedia && !state.isPosting && !state.isSavingDraft && !state.isLoading && state.pollOptions.isEmpty() &&
                                    !state.quotingNative && state.attachments.size < state.configuration.maxMediaAttachments,
                            ) { onAction(action) }
                            ComposerAction.Poll -> ComposerToolbarButton(
                                icon = Icons.Outlined.Poll,
                                contentDescription = if (state.pollOptions.isEmpty()) stringResource(R.string.compose_add_poll) else stringResource(R.string.compose_remove_poll),
                                active = state.pollOptions.isNotEmpty(),
                                enabled = !isEditing && !state.quotingNative && state.attachments.isEmpty() && !state.isImportingMedia &&
                                    !state.isLoading && !state.isPosting && !state.isSavingDraft,
                            ) { onAction(action) }
                            ComposerAction.Emoji -> ComposerToolbarButton(
                                Icons.Outlined.SentimentSatisfiedAlt,
                                stringResource(R.string.compose_emoji_picker_title),
                            ) { onAction(action) }
                            ComposerAction.ContentWarning -> ComposerToolbarButton(
                                icon = Icons.Outlined.WarningAmber,
                                contentDescription = if (cwEnabled) stringResource(R.string.compose_remove_content_warning) else stringResource(R.string.compose_add_content_warning),
                                active = cwEnabled,
                            ) { onAction(action) }
                            ComposerAction.Mention -> ComposerToolbarButton(
                                Icons.Outlined.AlternateEmail,
                                stringResource(R.string.compose_insert_mention),
                            ) { onAction(action) }
                            ComposerAction.SaveDraft -> ComposerToolbarButton(
                                Icons.Outlined.Drafts,
                                stringResource(R.string.compose_save_draft),
                                enabled = hasContent && !isEditing && !state.isImportingMedia && !state.isLoading &&
                                    !state.isPosting && !state.isSavingDraft,
                            ) { onAction(action) }
                            ComposerAction.Language -> ComposerToolbarButton(
                                icon = Icons.Outlined.Language,
                                contentDescription = stringResource(R.string.compose_language_description, state.language ?: stringResource(R.string.compose_default_language)),
                                enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading,
                            ) { onAction(action) }
                            ComposerAction.Hashtag -> {
                                val insertHashtagLabel = stringResource(R.string.compose_insert_hashtag)
                                IconButton(
                                    onClick = { onAction(action) },
                                    enabled = !state.isPosting && !state.isSavingDraft && !state.isLoading &&
                                        state.text.length < state.configuration.maxCharacters,
                                    modifier = Modifier.size(42.dp).semantics {
                                        contentDescription = insertHashtagLabel
                                    },
                                ) { Text("#", style = MaterialTheme.typography.titleLarge) }
                            }
                            ComposerAction.DeleteDraft -> ComposerToolbarButton(
                                Icons.Outlined.DeleteOutline,
                                stringResource(R.string.compose_clear_body),
                                enabled = state.text.isNotEmpty() && !state.isPosting && !state.isSavingDraft && !state.isImportingMedia,
                            ) { onAction(action) }
                        }
                    }
            }
            val submitEnabled = state.canSubmit
            val submitInteractionSource = remember { MutableInteractionSource() }
            val submitPressed by submitInteractionSource.collectIsPressedAsState()
            val submitContainer by animateColorAsState(
                targetValue = if (submitEnabled && submitPressed) {
                    MaterialTheme.colorScheme.composeSubmitPressedContainer
                } else {
                    MaterialTheme.colorScheme.composeSubmitContainer
                },
                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                label = "composeSubmitContainer",
            )
            Button(
                onClick = onSubmit,
                enabled = submitEnabled,
                shapes = ButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(percent = 34),
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 44.dp).padding(start = 6.dp).testTag("compose_submit"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = submitContainer,
                    contentColor = MaterialTheme.colorScheme.onComposeSubmitContainer,
                ),
                interactionSource = submitInteractionSource,
            ) {
                if (state.isPosting || state.isImportingMedia) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isEditing) stringResource(R.string.action_update) else if (isReply) stringResource(R.string.action_reply) else if (state.quoteStatusId != null) stringResource(R.string.action_quote) else stringResource(R.string.action_post))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComposerToolbarButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (active && enabled) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "composerToolbarContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active && enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "composerToolbarContent",
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(42.dp).background(containerColor, CircleShape),
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}
