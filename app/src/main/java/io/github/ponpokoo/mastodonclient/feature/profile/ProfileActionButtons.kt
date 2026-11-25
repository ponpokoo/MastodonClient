package io.github.ponpokoo.mastodonclient.feature.profile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.domain.model.AccountRelationship

private val ConnectedInnerCorner = CornerSize(6.dp)
private val PillOuterCorner = CornerSize(50)
private val PressedMorphShape = RoundedCornerShape(10.dp)
private val ConnectedLeadingProfileShape = RoundedCornerShape(
    topStart = PillOuterCorner,
    bottomStart = PillOuterCorner,
    topEnd = ConnectedInnerCorner,
    bottomEnd = ConnectedInnerCorner,
)
internal val ConnectedTrailingProfileShape: Shape = RoundedCornerShape(
    topStart = ConnectedInnerCorner,
    bottomStart = ConnectedInnerCorner,
    topEnd = PillOuterCorner,
    bottomEnd = PillOuterCorner,
)
internal val ConnectedTrailingPressedShape: Shape = PressedMorphShape
internal val ProfileActionButtonContentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)

internal fun followActionLabel(relationship: AccountRelationship?, locked: Boolean): String = when {
    relationship == null -> "確認中"
    relationship.following -> "フォロー中"
    relationship.requested -> "リクエスト中"
    locked -> "リクエスト"
    else -> "フォロー"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FollowActionButton(
    relationship: AccountRelationship?,
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    allowCancelRequest: Boolean = false,
    connectedLeading: Boolean = false,
) {
    val label = followActionLabel(relationship, locked)
    val icon = when {
        relationship?.following == true -> Icons.Outlined.HowToReg
        relationship == null || relationship.requested -> Icons.Outlined.Schedule
        else -> Icons.Outlined.PersonAdd
    }
    val canClick = enabled && relationship != null && (!relationship.requested || relationship.following || allowCancelRequest)
    val isTonal = relationship == null || relationship.following || relationship.requested
    val restingShape = if (connectedLeading) ConnectedLeadingProfileShape else CircleShape
    val shapes = ButtonDefaults.shapes(shape = restingShape, pressedShape = PressedMorphShape)
    val buttonModifier = modifier.testTag("follow_action")
    if (isTonal) {
        FilledTonalButton(
            onClick = onClick,
            shapes = shapes,
            contentPadding = ProfileActionButtonContentPadding,
            modifier = buttonModifier,
            enabled = canClick,
        ) { ActionButtonLabel(icon, label) }
    } else {
        Button(
            onClick = onClick,
            shapes = shapes,
            contentPadding = ProfileActionButtonContentPadding,
            modifier = buttonModifier,
            enabled = canClick,
        ) { ActionButtonLabel(icon, label) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditProfileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    connectedLeading: Boolean = false,
) {
    val restingShape = if (connectedLeading) ConnectedLeadingProfileShape else CircleShape
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(shape = restingShape, pressedShape = PressedMorphShape),
        contentPadding = ProfileActionButtonContentPadding,
        modifier = modifier.testTag("edit_profile_action"),
    ) {
        Text("プロフィールを編集")
    }
}

@Composable
private fun RowScope.ActionButtonLabel(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label)
}
