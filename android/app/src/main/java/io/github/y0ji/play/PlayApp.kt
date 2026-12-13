package io.github.y0ji.play

import android.app.Application
import io.github.y0ji.play.data.CoreRepository
import io.github.y0ji.play.data.SettingsStore

class PlayApp : Application() {
    val repository: CoreRepository by lazy {
        CoreRepository(this)
    }

    val settingsStore: SettingsStore by lazy {
        SettingsStore(repository)
    }
}
