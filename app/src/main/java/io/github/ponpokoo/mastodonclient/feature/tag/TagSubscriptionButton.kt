package io.github.ponpokoo.mastodonclient.feature.tag

import io.github.ponpokoo.mastodonclient.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun TagSubscriptionButton(following: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shapes = ButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(10.dp),
    )
    val padding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
    if (following) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            shapes = shapes,
            modifier = modifier.height(32.dp),
            contentPadding = padding,
        ) {
            Text(stringResource(R.string.tag_following), style = MaterialTheme.typography.labelSmall)
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shapes = shapes,
            modifier = modifier.height(32.dp),
            contentPadding = padding,
        ) {
            Text(stringResource(R.string.tag_follow), style = MaterialTheme.typography.labelSmall)
        }
    }
}
