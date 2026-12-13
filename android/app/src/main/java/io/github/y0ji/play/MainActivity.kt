package io.github.y0ji.play

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.y0ji.play.permissions.StoragePermission
import io.github.y0ji.play.playback.PipState
import io.github.y0ji.play.ui.AppNav
import io.github.y0ji.play.ui.permission.PermissionGate
import io.github.y0ji.play.ui.theme.PlayTheme

class MainActivity : ComponentActivity() {
    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipState.inPictureInPicture = isInPictureInPictureMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PlayApp
        setContent {
            val settings by app.settingsStore.settings.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { app.settingsStore.load() }
            val darkTheme = when (settings.theme) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            PlayTheme(darkTheme = darkTheme) {
                val context = LocalContext.current
                var granted by remember {
                    mutableStateOf(StoragePermission.hasAccess(context))
                }
                if (granted) {
                    AppNav()
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        PermissionGate(onGranted = { granted = true })
                    }
                }
            }
        }
    }
}
