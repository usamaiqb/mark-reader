package com.markreader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markreader.R
import com.markreader.ui.expressive.GroupOuterRadius
import com.markreader.ui.reader.ReaderAction
import com.markreader.ui.reader.ReaderActionId
import com.markreader.ui.reader.quickReaderActions
import kotlinx.coroutines.launch

private const val COLUMNS = 4
private const val WIDE_COLUMNS = 6
private const val WIDE_SCREEN_DP = 600
private const val QUICK_ROWS = 3
private const val IDLE_PILL_ALPHA = 0.45f
private const val DISABLED_TILE_ALPHA = 0.38f
private const val SECTION_CARD_ALPHA = 0.25f

/**
 * The reader's menu.
 *
 * It opens on three rows of actions, the most wanted first. Only when a document offers more than
 * fit is there a "More" button, which swaps the rows for every action, grouped in section cards.
 *
 * It draws whatever [actions] it gets and decides nothing about what a document offers; that is
 * [com.markreader.ui.reader.readerActionsFor]. A tap closes the sheet first and then calls
 * [onAction], so an action that opens another sheet does not open it under this one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderActionsSheet(
    actions: List<ReaderAction>,
    colors: ViewerColors,
    onDismiss: () -> Unit,
    onAction: (ReaderActionId) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val columns = if (LocalConfiguration.current.screenWidthDp >= WIDE_SCREEN_DP) WIDE_COLUMNS else COLUMNS
    val quickActions = quickReaderActions(actions, count = columns * QUICK_ROWS)
    val hasMore = actions.size > quickActions.size
    var showAll by rememberSaveable { mutableStateOf(false) }

    fun closeThen(id: ReaderActionId) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            onAction(id)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Below the status bar, for the reason given on the contents sheet in ViewerScreen.
        modifier = Modifier.statusBarsPadding(),
        containerColor = colors.surface,
        contentColor = colors.content
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!showAll) {
                ReaderActionGrid(
                    actions = quickActions,
                    columns = columns,
                    colors = colors,
                    emphasized = true,
                    onClick = ::closeThen
                )
                if (hasMore) {
                    MoreButton(colors = colors, onClick = { showAll = true })
                }
            } else {
                // Sections keep their declared order; one with no actions is not drawn at all.
                actions.groupBy { it.section }.toSortedMap().forEach { (section, sectionActions) ->
                    ReaderActionSectionCard(
                        title = stringResource(section.titleRes),
                        actions = sectionActions,
                        columns = columns,
                        colors = colors,
                        onClick = ::closeThen
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreButton(colors: ViewerColors, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .heightIn(min = 52.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colors.tonalContainer,
            contentColor = colors.content
        )
    ) {
        Text(text = stringResource(R.string.reader_menu_more))
        Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize)
        )
    }
}

@Composable
private fun ReaderActionSectionCard(
    title: String,
    actions: List<ReaderAction>,
    columns: Int,
    colors: ViewerColors,
    onClick: (ReaderActionId) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GroupOuterRadius),
        color = colors.tonalContainer.copy(alpha = SECTION_CARD_ALPHA),
        contentColor = colors.content
    ) {
        Column(modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.muted,
                modifier = Modifier
                    .padding(start = 18.dp, bottom = 2.dp)
                    .semantics { heading() }
            )
            ReaderActionGrid(
                actions = actions,
                columns = columns,
                colors = colors,
                emphasized = false,
                onClick = onClick
            )
        }
    }
}

@Composable
private fun ReaderActionGrid(
    actions: List<ReaderAction>,
    columns: Int,
    colors: ViewerColors,
    emphasized: Boolean,
    onClick: (ReaderActionId) -> Unit,
) {
    Column {
        actions.chunked(columns).forEach { row ->
            Row {
                row.forEach { action ->
                    ReaderActionTile(
                        action = action,
                        colors = colors,
                        emphasized = emphasized,
                        onClick = { onClick(action.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // A short last row keeps the same tile width as the rows above it.
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * An icon in a pill with its label underneath. The pill carries the state: tinted for the quick
 * row, and squared off and filled when a toggle is on.
 */
@Composable
private fun ReaderActionTile(
    action: ReaderAction,
    colors: ViewerColors,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOn = action.checked == true
    val pillRadius by animateDpAsState(
        targetValue = if (isOn) 14.dp else 22.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillRadius"
    )
    val pillColor by animateColorAsState(
        targetValue = when {
            isOn -> colors.content
            emphasized -> colors.tonalContainer
            else -> colors.tonalContainer.copy(alpha = IDLE_PILL_ALPHA)
        },
        label = "pillColor"
    )
    val iconColor = if (isOn) colors.surface else colors.content
    // A toggle is announced as one, with its state, rather than as a button.
    val interaction = if (action.checked != null) {
        Modifier.toggleable(
            value = isOn,
            enabled = action.enabled,
            role = Role.Switch,
            onValueChange = { onClick() }
        )
    } else {
        Modifier.clickable(enabled = action.enabled, role = Role.Button, onClick = onClick)
    }
    Column(
        modifier = modifier
            // A disabled tile, such as Jump back with nowhere to go, reads as unavailable.
            .alpha(if (action.enabled) 1f else DISABLED_TILE_ALPHA)
            .clip(RoundedCornerShape(18.dp))
            .then(interaction)
            .padding(top = 6.dp, bottom = 8.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Pill(color = pillColor, radius = pillRadius) {
            Icon(imageVector = iconFor(action), contentDescription = null, tint = iconColor)
        }
        Text(
            text = stringResource(action.labelRes),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 15.sp),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun Pill(color: Color, radius: Dp, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.size(width = 56.dp, height = 40.dp),
        shape = RoundedCornerShape(radius),
        color = color
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

private fun iconFor(action: ReaderAction): ImageVector = when (action.id) {
    ReaderActionId.Contents -> Icons.AutoMirrored.Rounded.FormatListBulleted
    ReaderActionId.Search -> Icons.Rounded.Search
    ReaderActionId.JumpBack -> Icons.AutoMirrored.Rounded.Undo
    ReaderActionId.ViewMode -> Icons.Rounded.SwapHoriz
    // The surface the tap goes to, matching its label.
    ReaderActionId.Surface -> if (action.labelRes == R.string.viewer_switch_to_light_surface) {
        Icons.Rounded.LightMode
    } else {
        Icons.Rounded.DarkMode
    }
    ReaderActionId.WrapCode -> Icons.AutoMirrored.Rounded.WrapText
    ReaderActionId.KeepScreenOn -> Icons.Rounded.Coffee
    ReaderActionId.Edit -> Icons.Rounded.Edit
    ReaderActionId.Export -> Icons.Rounded.Download
    ReaderActionId.Settings -> Icons.Rounded.Settings
}
