package io.github.ponpokoo.mastodonclient.feature.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ponpokoo.mastodonclient.R

/** Browsing toolbar height, excluding system bar insets. */
internal val AppTopBarHeight = 56.dp

@Composable
internal fun rememberIsScrolled(listState: LazyListState): Boolean {
    val scrolled by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    return scrolled
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun appTopBarContainerColor(scrolled: Boolean): Color {
    val target = if (scrolled) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "app_top_bar_container",
    )
    return color
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun appTopBarColors(scrolled: Boolean = false): TopAppBarColors {
    val container = appTopBarContainerColor(scrolled)
    return TopAppBarDefaults.topAppBarColors(
        containerColor = container,
        scrolledContainerColor = container,
    )
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun AppTopBarIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shapes = IconButtonDefaults.shapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(12.dp),
        ),
        content = content,
    )
}

@Composable
internal fun AppTopBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = stringResource(R.string.action_back),
) {
    AppTopBarIconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = contentDescription)
    }
}
