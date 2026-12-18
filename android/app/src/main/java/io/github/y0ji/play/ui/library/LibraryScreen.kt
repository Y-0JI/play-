package io.github.y0ji.play.ui.library

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.y0ji.play.R
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.PlaybackSnapshot
import io.github.y0ji.play.ui.components.MxBottomPanel
import io.github.y0ji.play.ui.components.MxPanelRow
import io.github.y0ji.play.ui.components.MxPanelSwitchRow
import io.github.y0ji.play.util.folderLabel
import io.github.y0ji.play.util.folderSearchResults
import java.util.Locale

enum class LibraryViewMode { ALL_FOLDERS, FILES, FOLDERS }

data class MediaFolderGroup(
    val folder: String,
    val items: List<MediaItem>
)

private fun parseLibraryViewMode(value: String?): LibraryViewMode =
    runCatching { LibraryViewMode.valueOf(value.orEmpty()) }
        .getOrDefault(LibraryViewMode.FILES)

private fun parseMediaLayout(value: String?): MediaLayout =
    runCatching { MediaLayout.valueOf(value.orEmpty()) }
        .getOrDefault(MediaLayout.GRID)

private fun parseMediaSortMode(value: String?): MediaSortMode =
    runCatching { MediaSortMode.valueOf(value.orEmpty()) }
        .getOrDefault(MediaSortMode.DEFAULT)

private fun defaultSortAscending(mode: MediaSortMode): Boolean = when (mode) {
    MediaSortMode.NAME,
    MediaSortMode.PATH,
    MediaSortMode.TYPE,
    MediaSortMode.STATUS -> true

    else -> false
}

private fun playbackStatusRank(snapshot: PlaybackSnapshot?): Int = when {
    snapshot == null -> 0
    snapshot.positionMs > 0L -> 1
    snapshot.positionMs == 0L -> 2
    else -> 0
}

private fun sortLibraryMedia(
    source: List<MediaItem>,
    sortMode: MediaSortMode,
    ascending: Boolean?,
    playback: Map<String, PlaybackSnapshot>
): List<MediaItem> = sortMediaItems(
    items = source,
    mode = sortMode,
    title = { it.title },
    addedAt = { it.addedAt },
    sizeBytes = { it.sizeBytes },
    durationMs = { it.durationMs },
    ascending = ascending,
    playedAt = { playback[it.id]?.lastPlayedAt ?: 0L },
    statusRank = { playbackStatusRank(playback[it.id]) },
    resolutionArea = {
        if (it.width > 0L && it.height > 0L) it.width * it.height else 0L
    },
    resolutionHeight = { it.height },
    resolutionWidth = { it.width },
    frameRate = { it.frameRate },
    mimeType = { it.mime },
    fileExtension = { it.path.substringAfterLast('.', "") },
    path = { it.path }
)

@Composable
fun LibraryScreen(
    onOpenFolder: (String) -> Unit,
    onOpenMedia: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LibraryViewModel = viewModel()
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val items by viewModel.items.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val lastScan by viewModel.lastScan.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()

    var searchActive by rememberSaveable { mutableStateOf(false) }
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var viewMenuExpanded by remember { mutableStateOf(false) }
    val searchFieldVisible = searchActive || query.isNotBlank()
    val searchFocusRequester = remember { FocusRequester() }
    var focusRequest by remember { mutableIntStateOf(0) }

    val viewMode = remember(settings.libraryViewMode) {
        parseLibraryViewMode(settings.libraryViewMode)
    }
    val layout = remember(settings.libraryLayout) {
        parseMediaLayout(settings.libraryLayout)
    }
    val sortMode = remember(settings.librarySort) {
        parseMediaSortMode(settings.librarySort)
    }
    val sortAscending = settings.librarySortAscending ?: defaultSortAscending(sortMode)
    val mediaSettingsEnabled = viewMode != LibraryViewMode.FOLDERS
    val fields = remember(settings) {
        MediaFieldConfig(
            thumbnail = settings.fieldThumbnail,
            length = settings.fieldLength,
            fileExtension = settings.fieldFileExtension,
            playedTime = settings.fieldPlayedTime,
            resolution = settings.fieldResolution,
            frameRate = settings.fieldFrameRate,
            path = settings.fieldPath,
            size = settings.fieldSize,
            date = settings.fieldDate,
            lengthOverThumbnail = settings.displayLengthOverThumbnail
        )
    }

    LaunchedEffect(focusRequest) {
        if (focusRequest > 0) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshOnResume()
    }

    LaunchedEffect(lastScan) {
        lastScan?.let { summary ->
            Toast.makeText(
                context,
                context.getString(
                    R.string.scan_result,
                    summary.added.toInt(),
                    summary.updated.toInt(),
                    summary.skipped.toInt()
                ),
                Toast.LENGTH_LONG
            ).show()
            viewModel.consumeLastScan()
        }
    }
    LaunchedEffect(error) {
        error?.let { message ->
            Toast.makeText(
                context,
                context.getString(R.string.scan_failed, message),
                Toast.LENGTH_LONG
            ).show()
            viewModel.consumeError()
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                searchActive = true
                focusRequest += 1
            }) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.search_open),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box {
                IconButton(onClick = {
                    focusManager.clearFocus()
                    viewMenuExpanded = true
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_folder),
                        contentDescription = stringResource(R.string.view_mode),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = viewMenuExpanded,
                    onDismissRequest = { viewMenuExpanded = false }
                ) {
                    LibraryViewMode.entries.forEach { mode ->
                        val selected = viewMode == mode
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = libraryViewModeLabel(mode),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            onClick = {
                                viewMenuExpanded = false
                                viewModel.updateLibrarySettings { current ->
                                    current.copy(libraryViewMode = mode.name)
                                }
                            }
                        )
                    }
                }
            }
            IconButton(onClick = {
                focusManager.clearFocus()
                panelOpen = true
            }) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.action_app_settings),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (searchFieldVisible) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::search,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .focusRequester(searchFocusRequester),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    IconButton(onClick = {
                        searchActive = false
                        if (query.isNotEmpty()) viewModel.search("")
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.search_close)
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                singleLine = true
            )
        }
        if (scanning) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (panelOpen) {
            LibrarySettingsPanel(
                viewMode = viewMode,
                layout = layout,
                sortMode = sortMode,
                sortAscending = sortAscending,
                mediaSettingsEnabled = mediaSettingsEnabled,
                settings = settings,
                scanning = scanning,
                onDismiss = { panelOpen = false },
                onViewMode = { mode ->
                    viewModel.updateLibrarySettings { current ->
                        current.copy(libraryViewMode = mode.name)
                    }
                },
                onLayout = { value ->
                    viewModel.updateLibrarySettings { current ->
                        current.copy(libraryLayout = value)
                    }
                },
                onSortMode = { mode ->
                    viewModel.updateLibrarySettings { current ->
                        current.copy(
                            librarySort = mode.name,
                            librarySortAscending = if (mode == MediaSortMode.DEFAULT) {
                                null
                            } else {
                                defaultSortAscending(mode)
                            }
                        )
                    }
                },
                onSortAscending = { ascending ->
                    viewModel.updateLibrarySettings { current ->
                        current.copy(librarySortAscending = ascending)
                    }
                },
                onFieldChange = { transform ->
                    viewModel.updateLibrarySettings(transform)
                },
                onScannerSettingChange = { transform ->
                    viewModel.updateLibrarySettings(transform)
                },
                onScan = {
                    panelOpen = false
                    viewModel.scan()
                },
                onOpenSettings = {
                    panelOpen = false
                    onOpenSettings()
                }
            )
        }

        val searching = query.isNotBlank()
        val matchedFolders = remember(folders, query) {
            folderSearchResults(folders, query)
        }
        when (viewMode) {
            LibraryViewMode.FOLDERS -> {
                val visibleFolders = if (searching) matchedFolders else folders
                if (visibleFolders.isEmpty()) {
                    EmptyState(
                        searching = searching,
                        query = query,
                        scanning = scanning,
                        onScan = viewModel::scan
                    )
                } else {
                    FolderList(
                        folders = visibleFolders,
                        onOpenFolder = onOpenFolder
                    )
                }
            }

            LibraryViewMode.FILES -> {
                val source = if (searching) searchResults else items
                val shown = remember(source, sortMode, sortAscending, playback) {
                    sortLibraryMedia(source, sortMode, sortAscending, playback)
                }
                if (shown.isEmpty()) {
                    EmptyState(
                        searching = searching,
                        query = query,
                        scanning = scanning,
                        onScan = viewModel::scan
                    )
                } else {
                    MediaCollection(
                        items = shown,
                        layout = layout,
                        fields = fields,
                        playback = playback,
                        modifier = Modifier,
                        onClick = { item -> onOpenMedia(item.id) }
                    )
                }
            }

            LibraryViewMode.ALL_FOLDERS -> {
                val source = if (searching) searchResults else items
                val groups = remember(source, sortMode, sortAscending, playback) {
                    sortLibraryMedia(source, sortMode, sortAscending, playback)
                        .groupBy { it.folder }
                        .map { (folder, folderItems) ->
                            MediaFolderGroup(folder = folder, items = folderItems)
                        }
                        .sortedBy { folderLabel(it.folder).lowercase(Locale.ROOT) }
                }
                if (source.isEmpty()) {
                    EmptyState(
                        searching = searching,
                        query = query,
                        scanning = scanning,
                        onScan = viewModel::scan
                    )
                } else {
                    GroupedMediaCollection(
                        groups = groups,
                        layout = layout,
                        fields = fields,
                        playback = playback,
                        onOpenFolder = onOpenFolder,
                        onOpenMedia = onOpenMedia
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySettingsPanel(
    viewMode: LibraryViewMode,
    layout: MediaLayout,
    sortMode: MediaSortMode,
    sortAscending: Boolean,
    mediaSettingsEnabled: Boolean,
    settings: io.github.y0ji.play.core.Settings,
    scanning: Boolean,
    onDismiss: () -> Unit,
    onViewMode: (LibraryViewMode) -> Unit,
    onLayout: (String) -> Unit,
    onSortMode: (MediaSortMode) -> Unit,
    onSortAscending: (Boolean) -> Unit,
    onFieldChange: ((io.github.y0ji.play.core.Settings) -> io.github.y0ji.play.core.Settings) -> Unit,
    onScannerSettingChange: ((io.github.y0ji.play.core.Settings) -> io.github.y0ji.play.core.Settings) -> Unit,
    onScan: () -> Unit,
    onOpenSettings: () -> Unit
) {
    MxBottomPanel(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.library_panel_title)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
        ) {
            PanelSectionTitle(stringResource(R.string.view_mode))
            LibraryViewMode.entries.forEach { mode ->
                MxPanelRow(
                    text = libraryViewModeLabel(mode),
                    selected = viewMode == mode,
                    onClick = { onViewMode(mode) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PanelSectionTitle(stringResource(R.string.layout_section))
            MxPanelRow(
                text = stringResource(R.string.layout_grid),
                selected = layout == MediaLayout.GRID,
                enabled = mediaSettingsEnabled,
                onClick = { onLayout(MediaLayout.GRID.name) }
            )
            MxPanelRow(
                text = stringResource(R.string.layout_list),
                selected = layout == MediaLayout.LIST,
                enabled = mediaSettingsEnabled,
                onClick = { onLayout(MediaLayout.LIST.name) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PanelSectionTitle(stringResource(R.string.sort))
            MxPanelRow(
                text = stringResource(R.string.sort_ascending),
                selected = mediaSettingsEnabled &&
                    sortMode != MediaSortMode.DEFAULT &&
                    sortAscending,
                enabled = mediaSettingsEnabled && sortMode != MediaSortMode.DEFAULT,
                onClick = { onSortAscending(true) }
            )
            MxPanelRow(
                text = stringResource(R.string.sort_descending),
                selected = mediaSettingsEnabled &&
                    sortMode != MediaSortMode.DEFAULT &&
                    !sortAscending,
                enabled = mediaSettingsEnabled && sortMode != MediaSortMode.DEFAULT,
                onClick = { onSortAscending(false) }
            )
            MediaSortMode.entries.forEach { mode ->
                MxPanelRow(
                    text = sortModeLabel(mode),
                    selected = sortMode == mode,
                    enabled = mediaSettingsEnabled,
                    onClick = { onSortMode(mode) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PanelSectionTitle(stringResource(R.string.fields_section))
            MxPanelSwitchRow(
                text = stringResource(R.string.field_thumbnail),
                checked = settings.fieldThumbnail,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldThumbnail = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_length),
                checked = settings.fieldLength,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldLength = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_file_extension),
                checked = settings.fieldFileExtension,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldFileExtension = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_played_time),
                checked = settings.fieldPlayedTime,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldPlayedTime = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_resolution),
                checked = settings.fieldResolution,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldResolution = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_frame_rate),
                checked = settings.fieldFrameRate,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldFrameRate = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_path),
                checked = settings.fieldPath,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldPath = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_size),
                checked = settings.fieldSize,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldSize = checked) }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.field_date),
                checked = settings.fieldDate,
                enabled = mediaSettingsEnabled,
                onCheckedChange = { checked ->
                    onFieldChange { current -> current.copy(fieldDate = checked) }
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PanelSectionTitle(stringResource(R.string.advanced_section))
            MxPanelSwitchRow(
                text = stringResource(R.string.display_length_over_thumbnail),
                checked = settings.displayLengthOverThumbnail,
                onCheckedChange = { checked ->
                    onScannerSettingChange { current ->
                        current.copy(displayLengthOverThumbnail = checked)
                    }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.show_hidden_files),
                checked = settings.showHiddenFiles,
                onCheckedChange = { checked ->
                    onScannerSettingChange { current ->
                        current.copy(showHiddenFiles = checked)
                    }
                }
            )
            MxPanelSwitchRow(
                text = stringResource(R.string.recognize_nomedia),
                checked = settings.recognizeNomedia,
                onCheckedChange = { checked ->
                    onScannerSettingChange { current ->
                        current.copy(recognizeNomedia = checked)
                    }
                }
            )
            Text(
                text = stringResource(R.string.scanner_settings_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MxPanelRow(
                text = stringResource(
                    if (scanning) R.string.scanning else R.string.action_scan_media
                ),
                enabled = !scanning,
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_scan),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = onScan
            )
            MxPanelRow(
                text = stringResource(R.string.action_app_settings),
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun GroupedMediaCollection(
    groups: List<MediaFolderGroup>,
    layout: MediaLayout,
    fields: MediaFieldConfig,
    playback: Map<String, PlaybackSnapshot>,
    onOpenFolder: (String) -> Unit,
    onOpenMedia: (String) -> Unit
) {
    when (layout) {
        MediaLayout.LIST -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                groups.forEach { group ->
                    item(key = "folder:${group.folder}") {
                        FolderGroupHeader(
                            folder = group.folder,
                            onClick = { onOpenFolder(group.folder) }
                        )
                    }
                    items(group.items, key = { "media:${it.id}" }) { item ->
                        MediaListItem(
                            item = item,
                            fields = fields,
                            playback = playback[item.id],
                            onClick = { onOpenMedia(item.id) }
                        )
                    }
                }
            }
        }

        MediaLayout.GRID -> {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                groups.forEach { group ->
                    item(
                        key = "folder:${group.folder}",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        FolderGroupHeader(
                            folder = group.folder,
                            onClick = { onOpenFolder(group.folder) }
                        )
                    }
                    gridItems(group.items, key = { "media:${it.id}" }) { item ->
                        MediaCard(
                            item = item,
                            fields = fields,
                            playback = playback,
                            onClick = { onOpenMedia(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderGroupHeader(folder: String, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FolderRow(folder = folder, onClick = onClick)
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun FolderList(folders: List<String>, onOpenFolder: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(folders, key = { it }) { folder ->
            Column(modifier = Modifier.fillMaxWidth()) {
                FolderRow(folder = folder, onClick = { onOpenFolder(folder) })
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
private fun FolderRow(folder: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_folder),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folderLabel(folder),
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = folder,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PanelSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun libraryViewModeLabel(mode: LibraryViewMode): String = when (mode) {
    LibraryViewMode.ALL_FOLDERS -> stringResource(R.string.view_all_folders)
    LibraryViewMode.FILES -> stringResource(R.string.view_files)
    LibraryViewMode.FOLDERS -> stringResource(R.string.view_folders)
}

@Composable
private fun sortModeLabel(mode: MediaSortMode): String = when (mode) {
    MediaSortMode.DEFAULT -> stringResource(R.string.sort_default)
    MediaSortMode.NAME -> stringResource(R.string.sort_name)
    MediaSortMode.DATE_ADDED -> stringResource(R.string.sort_date)
    MediaSortMode.SIZE -> stringResource(R.string.sort_size)
    MediaSortMode.DURATION -> stringResource(R.string.sort_duration)
    MediaSortMode.PLAYED_TIME -> stringResource(R.string.sort_played_time)
    MediaSortMode.STATUS -> stringResource(R.string.sort_status)
    MediaSortMode.RESOLUTION -> stringResource(R.string.sort_resolution)
    MediaSortMode.PATH -> stringResource(R.string.sort_path)
    MediaSortMode.FRAME_RATE -> stringResource(R.string.sort_frame_rate)
    MediaSortMode.TYPE -> stringResource(R.string.sort_type)
}

@Composable
private fun EmptyState(
    searching: Boolean,
    query: String,
    scanning: Boolean,
    onScan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (searching) {
                stringResource(R.string.no_results, query)
            } else {
                stringResource(R.string.empty_library)
            },
            style = MaterialTheme.typography.bodyLarge
        )
        if (!searching) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onScan, enabled = !scanning) {
                Text(stringResource(R.string.scan))
            }
        }
    }
}
