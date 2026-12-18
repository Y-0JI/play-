package io.github.y0ji.play.data

import io.github.y0ji.play.core.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SettingsStore(private val repository: CoreRepository) {
    private val loadMutex = Mutex()
    private var loaded = false

    private val _settings = MutableStateFlow(defaults())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    suspend fun load() {
        loadMutex.withLock {
            if (loaded) return
            runCatching { repository.settings() }.onSuccess {
                _settings.value = it
                loaded = true
            }
        }
    }

    suspend fun save(settings: Settings) {
        loadMutex.withLock {
            repository.saveSettings(settings)
            _settings.value = settings
            loaded = true
        }
    }

    suspend fun update(transform: (Settings) -> Settings) {
        loadMutex.withLock {
            val current = if (loaded) {
                _settings.value
            } else {
                repository.settings()
            }
            val updated = transform(current)
            repository.saveSettings(updated)
            _settings.value = updated
            loaded = true
        }
    }

    companion object {
        fun defaults() = Settings(
            decoderMode = "hw",
            theme = "system",
            subtitleSize = 18u,
            resumeEnabled = true,
            extraRoots = emptyList(),
            showHiddenFiles = false,
            recognizeNomedia = true,
            libraryViewMode = "FILES",
            libraryLayout = "GRID",
            librarySort = "DEFAULT",
            librarySortAscending = null,
            fieldThumbnail = true,
            fieldLength = true,
            fieldFileExtension = false,
            fieldPlayedTime = false,
            fieldResolution = false,
            fieldFrameRate = false,
            fieldPath = false,
            fieldSize = true,
            fieldDate = false,
            displayLengthOverThumbnail = true
        )
    }
}
