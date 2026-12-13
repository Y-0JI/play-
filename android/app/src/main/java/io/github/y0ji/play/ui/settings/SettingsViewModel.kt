package io.github.y0ji.play.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.y0ji.play.PlayApp
import io.github.y0ji.play.core.Settings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as PlayApp).settingsStore
    val settings: StateFlow<Settings> = store.settings

    init {
        viewModelScope.launch { store.load() }
    }

    fun setDecoderMode(mode: String) {
        save(store.settings.value.copy(decoderMode = mode))
    }

    fun setTheme(theme: String) {
        save(store.settings.value.copy(theme = theme))
    }

    fun setSubtitleSize(size: Int) {
        save(store.settings.value.copy(subtitleSize = size.toUInt()))
    }

    fun setResumeEnabled(enabled: Boolean) {
        save(store.settings.value.copy(resumeEnabled = enabled))
    }

    fun addRoot(path: String, onSaved: () -> Unit) {
        val current = store.settings.value
        if (path in current.extraRoots) return
        save(current.copy(extraRoots = current.extraRoots + path), onSaved)
    }

    fun removeRoot(path: String, onSaved: () -> Unit) {
        val current = store.settings.value
        if (path !in current.extraRoots) return
        save(current.copy(extraRoots = current.extraRoots - path), onSaved)
    }

    private fun save(settings: Settings, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch {
            runCatching { store.save(settings) }
            onSaved?.invoke()
        }
    }
}
