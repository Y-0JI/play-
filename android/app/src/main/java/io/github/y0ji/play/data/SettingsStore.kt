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
        repository.saveSettings(settings)
        _settings.value = settings
        loaded = true
    }

    companion object {
        fun defaults() = Settings(
            decoderMode = "hw",
            theme = "system",
            subtitleSize = 18u,
            resumeEnabled = true,
            extraRoots = emptyList()
        )
    }
}
