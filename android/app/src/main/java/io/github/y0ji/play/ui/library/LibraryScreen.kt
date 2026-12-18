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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import io.github.y0ji.play.ui.components.MxBottomPanel
import io.github.y0ji.play.ui.components.MxPanelRow
import io.github.y0ji.play.util.folderLabel
import io.github.y0ji.play.util.folderSearchResults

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
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val lastScan by viewModel.lastScan.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var viewPanelOpen by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var sortModeName by rememberSaveable { mutableStateOf(MediaSortMode.DEFAULT.name) }
    val sortMode = remember(sortModeName) {
        runCatching { MediaSortMode.valueOf(sortModeName) }.getOrDefault(MediaSortMode.DEFAULT)
    }
    val searchFieldVisible = searchActive || query.isNotBlank()
    val searchFocusRequester = remember { FocusRequester() }
    var focusRequest by remember { mutableIntStateOf(0) }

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
            IconButton(
                onClick = {
                    focusManager.clearFocus()
                    viewPanelOpen = true
                },
                enabled = tab != 1
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_view_mode),
                    contentDescription = stringResource(R.string.view_mode)
                )
            }
            Box {
                IconButton(onClick = {
                    focusManager.clearFocus()
                    menuExpanded = true
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more),
                        contentDescription = stringResource(R.string.more_options),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(if (scanning) R.string.scanning else R.string.scan))
                        },
                        onClick = {
                            menuExpanded = false
                            viewModel.scan()
                        },
                        enabled = !scanning,
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_scan),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings_open)) },
                        onClick = {
                            menuExpanded = false
                            onOpenSettings()
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                }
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
        if (viewPanelOpen) {
            MxBottomPanel(
                onDismissRequest = { viewPanelOpen = false },
                title = stringResource(R.string.view_mode)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    MxPanelRow(
                        text = stringResource(R.string.layout_grid),
                        selected = !listMode,
                        onClick = {
                            listMode = false
                            viewPanelOpen = false
                        }
                    )
                    MxPanelRow(
                        text = stringResource(R.string.layout_list),
                        selected = listMode,
                        onClick = {
                            listMode = true
                            viewPanelOpen = false
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(R.string.sort),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                    MediaSortMode.entries.forEach { mode ->
                        MxPanelRow(
                            text = when (mode) {
                                MediaSortMode.DEFAULT -> stringResource(R.string.sort_default)
                                MediaSortMode.NAME -> stringResource(R.string.sort_name)
                                MediaSortMode.DATE_ADDED -> stringResource(R.string.sort_date)
                                MediaSortMode.SIZE -> stringResource(R.string.sort_size)
                                MediaSortMode.DURATION -> stringResource(R.string.sort_duration)
                                else -> stringResource(R.string.sort_default)
                            },
                            selected = sortMode == mode,
                            onClick = {
                                sortModeName = mode.name
                                viewPanelOpen = false
                            }
                        )
                    }
                }
            }
        }
        TabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            val titles = listOf(R.string.tab_videos, R.string.tab_folders, R.string.tab_recent)
            titles.forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(stringResource(title)) }
                )
            }
        }

        val searching = query.isNotBlank()
        val matchedFolders = remember(folders, query) {
            folderSearchResults(folders, query)
        }
        when {
            tab == 1 -> {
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

            else -> {
                val source = when {
                    searching -> searchResults
                    tab == 2 -> recent
                    else -> items
                }
                val shown = remember(source, sortMode) {
                    sortMediaItems(
                        items = source,
                        mode = sortMode,
                        title = { it.title },
                        addedAt = { it.addedAt },
                        sizeBytes = { it.sizeBytes },
                        durationMs = { it.durationMs }
                    )
                }
                if (shown.isEmpty()) {
                    EmptyState(
                        searching = searching,
                        query = query,
                        scanning = scanning,
                        onScan = viewModel::scan
                    )
                } else {
                    key(sortMode) {
                        MediaCollection(
                            items = shown,
                            layout = if (listMode) MediaLayout.LIST else MediaLayout.GRID,
                            modifier = Modifier
                        ) { item ->
                            onOpenMedia(item.id)
                        }
                    }
                }
            }
        }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable { onOpenFolder(folder) }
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
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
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
