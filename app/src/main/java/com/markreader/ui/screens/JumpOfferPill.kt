package com.markreader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.markreader.R
import kotlinx.coroutines.delay

/** How long an offer stays up when nothing asks for longer, as a long snackbar would. */
private const val OFFER_TIMEOUT_MS = 8_000L

/**
 * The way back after a jump, or forward after going back: a small pill beside the menu button.
 *
 * A pill rather than a snackbar. A snackbar is a full-width bar that pushes the menu button up
 * above it; this sits on the button's row, under the thumb, and says only what a tap does.
 *
 * Shown while [offer] is set, and timed out through [onTimeout] with the offer's id, for as long
 * as the accessibility settings ask for a control that disappears by itself.
 */
@Composable
fun JumpOfferPill(
    offer: JumpOffer?,
    containerColor: Color,
    contentColor: Color,
    onTimeout: (id: Long) -> Unit,
    onClick: (JumpDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accessibility = LocalAccessibilityManager.current
    val timedOut by rememberUpdatedState(onTimeout)
    LaunchedEffect(offer) {
        val shown = offer ?: return@LaunchedEffect
        val timeout = accessibility?.calculateRecommendedTimeoutMillis(
            OFFER_TIMEOUT_MS,
            containsIcons = true,
            containsText = true,
            containsControls = true
        ) ?: OFFER_TIMEOUT_MS
        delay(timeout)
        timedOut(shown.id)
    }

    // The last direction offered, so the pill keeps its label while it animates out.
    var direction by remember { mutableStateOf(JumpDirection.Back) }
    if (offer != null) direction = offer.direction

    AnimatedVisibility(
        visible = offer != null,
        modifier = modifier,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut()
    ) {
        Surface(
            onClick = { onClick(direction) },
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            shadowElevation = 3.dp,
            modifier = Modifier
                .heightIn(min = 40.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            AnimatedContent(
                targetState = direction,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "jumpOfferDirection"
            ) { shown ->
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (shown) {
                            JumpDirection.Back -> Icons.AutoMirrored.Rounded.Undo
                            JumpDirection.Forward -> Icons.AutoMirrored.Rounded.Redo
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            when (shown) {
                                JumpDirection.Back -> R.string.action_jump_back
                                JumpDirection.Forward -> R.string.action_jump_forward
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
