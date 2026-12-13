package io.github.y0ji.play.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Picture-in-picture flag shared between the activity and the player screen. */
object PipState {
    var inPictureInPicture by mutableStateOf(false)
}
