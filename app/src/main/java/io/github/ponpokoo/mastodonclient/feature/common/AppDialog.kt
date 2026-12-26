package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val AppDialogTitleStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleLarge.copy(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    )

@Composable
internal fun appDialogContainerColor(): Color {
    val colorScheme = MaterialTheme.colorScheme
    return if (colorScheme.surface.luminance() < 0.5f) {
        colorScheme.surfaceContainer
    } else {
        colorScheme.surfaceContainerHigh
    }
}

@Composable
internal fun appDialogCardColor(): Color {
    val colorScheme = MaterialTheme.colorScheme
    return if (colorScheme.surface.luminance() < 0.5f) {
        colorScheme.surfaceContainerHighest
    } else {
        colorScheme.surfaceContainerLow
    }
}

@Composable
internal fun appDialogCardBorder(): BorderStroke {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    return BorderStroke(
        width = 0.5.dp,
        color = colorScheme.outlineVariant.copy(alpha = if (isDark) 0.75f else 0.7f),
    )
}

@Composable
internal fun AppModalDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 360.dp,
    minHeight: Dp = Dp.Unspecified,
    maxHeight: Dp = Dp.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .heightIn(min = minHeight, max = maxHeight),
            shape = RoundedCornerShape(28.dp),
            color = appDialogContainerColor(),
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content,
            )
        }
    }
}

@Composable
internal fun AppDialogHeader(
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    closeButtonModifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    AppDialogHeader(
        closeContentDescription = closeContentDescription,
        onDismiss = onDismiss,
        modifier = modifier,
        closeButtonModifier = closeButtonModifier,
    ) {
        Text(
            text = title,
            style = AppDialogTitleStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun AppDialogHeader(
    closeContentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    closeButtonModifier: Modifier = Modifier,
    titleContent: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            titleContent()
        }
        AppDialogCloseButton(
            onClick = onDismiss,
            contentDescription = closeContentDescription,
            modifier = Modifier.align(Alignment.CenterEnd),
            buttonModifier = closeButtonModifier,
        )
    }
}

@Composable
internal fun AppDialogCloseButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    buttonModifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            modifier = buttonModifier.size(40.dp),
            shape = CircleShape,
            color = if (isDark) colorScheme.surfaceBright else colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, colorScheme.outlineVariant.copy(alpha = 0.8f)),
            shadowElevation = if (isDark) 1.dp else 1.5.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(22.dp),
                    tint = colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun AppDialogCard(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = bottomPadding),
        shape = RoundedCornerShape(20.dp),
        color = appDialogCardColor(),
        border = appDialogCardBorder(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

@Composable
internal fun AppDialogItemDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 16.dp,
    endIndent: Dp = 16.dp,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent, end = endIndent),
        thickness = 0.5.dp,
        color = colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.55f),
    )
}
