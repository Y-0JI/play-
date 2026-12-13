package io.github.y0ji.play

import android.app.Application
import io.github.y0ji.play.data.CoreRepository

class PlayApp : Application() {
    val repository: CoreRepository by lazy {
        CoreRepository(this)
    }
}
