package com.markreader.ui.screens

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.markreader.file.DocumentType
import com.markreader.file.DocumentTypeResolver
import com.markreader.file.OPENABLE_MIME_TYPES
import com.markreader.R
import com.markreader.file.tryTakePersistablePermission
import com.markreader.data.RecentFile
import com.markreader.ui.expressive.CollapsingLargeTopBar
import com.markreader.ui.expressive.SectionHeader
import com.markreader.ui.expressive.SegmentPosition
import com.markreader.ui.expressive.rememberExpressiveScrollBehavior
import com.markreader.ui.expressive.segmentPositionFor
import com.markreader.ui.expressive.segmentShape
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenViewer: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenEditor: (String) -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    val context = LocalContext.current

    // The navigation effects below are keyed on Unit, so they capture whichever callback
    // they saw first. Reading through these keeps a recomposed caller's lambda live.
    val currentOnOpenViewer by rememberUpdatedState(onOpenViewer)
    val currentOnOpenEditor by rememberUpdatedState(onOpenEditor)

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                context.contentResolver.tryTakePersistablePermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onFilePicked(uri)
        }
    )

    val createFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
        onResult = { uri ->
            if (uri != null) {
                context.contentResolver.tryTakePersistablePermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.onNewFileCreated(uri)
        }
    )

    LaunchedEffect(Unit) {
        viewModel.launchPickerSignal.collectLatest {
            openFileLauncher.launch(OPENABLE_MIME_TYPES)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.launchCreateSignal.collectLatest {
            createFileLauncher.launch("untitled.md")
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateToViewer.collectLatest { uriString ->
            currentOnOpenViewer(uriString)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateToEditor.collectLatest { uriString ->
            currentOnOpenEditor(uriString)
        }
    }

    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
    val readingProgress by viewModel.readingProgress.collectAsStateWithLifecycle()
    val scrollBehavior = rememberExpressiveScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            CollapsingLargeTopBar(
                title = stringResource(R.string.app_name),
                scrollBehavior = scrollBehavior
            ) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.home_settings_description)
                    )
                }
            }
        }
    ) { paddingValues: PaddingValues ->
        val recents = recentFiles
        when {
            recents == null -> {
                // Waiting for the first DataStore emission; avoid flashing the empty state.
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues))
            }
            recents.isEmpty() -> {
                EmptyHomeContent(
                    paddingValues = paddingValues,
                    onOpenFile = viewModel::onOpenFileRequested,
                    onNewFile = viewModel::onNewFileRequested
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                ) {
                    item(key = "quick_actions") {
                        QuickActionsRow(
                            onOpenFile = viewModel::onOpenFileRequested,
                            onNewFile = viewModel::onNewFileRequested
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                    item(key = "recent_header") {
                        SectionHeader(stringResource(R.string.home_section_recent))
                    }
                    itemsIndexed(
                        items = recents,
                        key = { _, file -> file.uri }
                    ) { index, file ->
                        RecentFileRow(
                            file = file,
                            progressPercent = readingProgress[file.uri],
                            position = segmentPositionFor(index, recents.size),
                            onClick = { viewModel.onRecentFileClicked(file.uri) },
                            onRemove = { viewModel.onRemoveRecentFile(file.uri) },
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 180),
                                    fadeOutSpec = tween(durationMillis = 120),
                                    placementSpec = tween(durationMillis = 200)
                                )
                                .padding(bottom = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

// ── Quick actions ──────────────────────────────────────────────────────────────

@Composable
private fun QuickActionsRow(
    onOpenFile: () -> Unit,
    onNewFile: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onOpenFile()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(
                topStart = 28.dp, topEnd = 12.dp,
                bottomStart = 28.dp, bottomEnd = 12.dp
            ),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(text = stringResource(R.string.home_open_file))
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onNewFile()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(
                topStart = 12.dp, topEnd = 28.dp,
                bottomStart = 12.dp, bottomEnd = 28.dp
            ),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(text = stringResource(R.string.home_new_file))
        }
    }
}

// ── Recent file row ────────────────────────────────────────────────────────────

@Composable
private fun RecentFileRow(
    file: RecentFile,
    progressPercent: Int?,
    position: SegmentPosition,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val relativeTime = remember(file.lastOpenedMillis) {
        DateUtils.getRelativeTimeSpanString(
            file.lastOpenedMillis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
    }

    Surface(
        onClick = onClick,
        shape = segmentShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = fileTypeIcon(file.displayName),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RowPill(
                        text = fileTypeLabel(file.displayName),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RowPill(
                        text = relativeTime,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // The one that changes as you read, so the one in colour.
                    if (progressPercent != null) {
                        RowPill(
                            text = stringResource(R.string.viewer_reading_progress_percent, progressPercent),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onRemove()
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.home_remove_from_recents),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** A fact about the file, in the shape of the reader's own percent chip. */
@Composable
private fun RowPill(text: String, containerColor: Color, contentColor: Color) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

// ── Empty state ────────────────────────────────────────────────────────────────

@Composable
private fun EmptyHomeContent(
    paddingValues: PaddingValues,
    onOpenFile: () -> Unit,
    onNewFile: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))

        Image(
            painter = painterResource(id = R.drawable.ic_logo),
            contentDescription = stringResource(R.string.home_app_icon_description),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
            modifier = Modifier.size(128.dp)
        )
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 24.dp)
        )
        Text(
            text = stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
        Button(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onOpenFile()
            },
            shape = MaterialTheme.shapes.extraLarge,
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp),
            modifier = Modifier.padding(top = 32.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                text = stringResource(R.string.home_empty_open_file),
                style = MaterialTheme.typography.titleMedium
            )
        }
        OutlinedButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onNewFile()
            },
            shape = MaterialTheme.shapes.extraLarge,
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                text = stringResource(R.string.home_empty_new_file),
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(modifier = Modifier.weight(1.3f))
    }
}

// ── File type helpers ──────────────────────────────────────────────────────────

@Composable
private fun fileTypeLabel(displayName: String): String =
    when (DocumentTypeResolver.resolveFromHints(displayName)) {
        DocumentType.Markdown -> stringResource(R.string.file_type_markdown)
        DocumentType.PlainText -> stringResource(R.string.file_type_text)
        // The extension is the most specific name we have for the rest, and shorter than
        // anything we would write for it.
        else -> displayName.substringAfterLast('.', "").uppercase()
    }

private fun fileTypeIcon(displayName: String): ImageVector =
    when (DocumentTypeResolver.resolveFromHints(displayName)) {
        DocumentType.Markdown -> Icons.AutoMirrored.Rounded.MenuBook
        DocumentType.PlainText -> Icons.Rounded.Description
        else -> Icons.Rounded.Code
    }
