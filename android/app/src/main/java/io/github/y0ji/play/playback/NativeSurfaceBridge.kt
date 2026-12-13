package io.github.y0ji.play.playback

import android.view.Surface

object NativeSurfaceBridge {
    init {
        System.loadLibrary("play_core")
    }

    external fun attach(surface: Surface, width: Int, height: Int)

    external fun detach()
}
