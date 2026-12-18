package io.github.y0ji.play.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.y0ji.play.PlayApp
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.PlaybackSnapshot
import io.github.y0ji.play.core.ScanSummary
import io.github.y0ji.play.core.Settings
import io.github.y0ji.play.data.VideoMetadataProbe
import io.github.y0ji.play.permissions.Roots
import io.github.y0ji.play.permissions.StoragePermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as PlayApp).repository
    private val settingsStore = (application as PlayApp).settingsStore

    val settings: StateFlow<Settings> = settingsStore.settings

    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items.asStateFlow()

    private val _playback = MutableStateFlow<Map<String, PlaybackSnapshot>>(emptyMap())
    val playback: StateFlow<Map<String, PlaybackSnapshot>> = _playback.asStateFlow()

    private val _folders = MutableStateFlow<List<String>>(emptyList())
    val folders: StateFlow<List<String>> = _folders.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _lastScan = MutableStateFlow<ScanSummary?>(null)
    val lastScan: StateFlow<ScanSummary?> = _lastScan.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var extraRoots: List<String> = emptyList()
    private var lastScanAt = 0L
    private val metadataMutex = Mutex()
    private var settingsUpdateJob: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.load()
            reload()
            val application = getApplication<Application>()
            if (_items.value.isEmpty() && StoragePermission.hasAccess(application)) {
                scan()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch { reload() }
    }

    fun updateLibrarySettings(transform: (Settings) -> Settings) {
        settingsUpdateJob = viewModelScope.launch {
            val result = runCatching { settingsStore.update(transform) }
            result.onFailure { _error.value = it.message ?: it.javaClass.simpleName }
        }
    }

    fun rescan() {
        viewModelScope.launch {
            reload()
            scanInternal(notify = true)
        }
    }

    fun refreshOnResume() {
        val now = System.currentTimeMillis()
        if (now - lastScanAt < 10_000L) return
        scanInternal(notify = false)
    }

    fun scan() = scanInternal(notify = true)

    private fun scanInternal(notify: Boolean) {
        if (_scanning.value) return
        lastScanAt = System.currentTimeMillis()
        val application = getApplication<Application>()
        val roots = Roots.dedupe(StoragePermission.storageRoots(application) + extraRoots)
        val pendingSettingsUpdate = settingsUpdateJob
        _scanning.value = true
        viewModelScope.launch {
            pendingSettingsUpdate?.join()
            _error.value = null
            val result = runCatching { repository.scan(roots) }
            result.onSuccess { summary -> if (notify) _lastScan.value = summary }
            result.onFailure { _error.value = it.message ?: it.javaClass.simpleName }
            if (result.isSuccess) {
                reload()
            }
            _scanning.value = false
        }
    }

    fun search(text: String) {
        _query.value = text
        viewModelScope.launch {
            if (text.isBlank()) {
                _searchResults.value = emptyList()
                return@launch
            }
            val result = runCatching { repository.search(text) }.getOrDefault(emptyList())
            if (_query.value == text) {
                _searchResults.value = result
            }
        }
    }

    fun consumeLastScan() {
        _lastScan.value = null
    }

    fun consumeError() {
        _error.value = null
    }

    private suspend fun reload() {
        extraRoots = runCatching { repository.settings().extraRoots }.getOrDefault(extraRoots)
        val all = runCatching { repository.listRecent(10_000) }.getOrElse {
            _error.value = it.message ?: it.javaClass.simpleName
            emptyList()
        }
        _items.value = all
        _folders.value = all.map { it.folder }.filter { it.isNotBlank() }.distinct().sorted()

        val history = runCatching { repository.listHistory(10_000) }.getOrDefault(emptyList())
        _playback.value = history.associateBy { it.itemId }

        enrichVideoMetadata()
    }

    private fun enrichVideoMetadata() {
        viewModelScope.launch {
            if (!metadataMutex.tryLock()) return@launch

            try {
                while (true) {
                    val candidates = _items.value
                        .asSequence()
                        .filter { it.mime.startsWith("video/", ignoreCase = true) }
                        .filter { it.width == 0L || it.height == 0L }
                        .take(50)
                        .toList()

                    if (candidates.isEmpty()) break

                    val updates = withContext(Dispatchers.IO) {
                        candidates.mapNotNull { VideoMetadataProbe.probe(it) }
                    }
                    val saveResult = runCatching { repository.updateMediaMetadata(updates) }
                    if (saveResult.isFailure) {
                        saveResult.exceptionOrNull()?.let {
                            _error.value = it.message ?: it.javaClass.simpleName
                        }
                        break
                    }

                    reload()
                }
            } finally {
                metadataMutex.unlock()
            }
        }
    }
}
