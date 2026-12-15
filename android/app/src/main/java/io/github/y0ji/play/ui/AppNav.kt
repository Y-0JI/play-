package io.github.y0ji.play.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.y0ji.play.ui.about.AboutScreen
import io.github.y0ji.play.ui.folder.FolderScreen
import io.github.y0ji.play.ui.library.LibraryScreen
import io.github.y0ji.play.ui.library.LibraryViewModel
import io.github.y0ji.play.ui.player.PlayerScreen
import io.github.y0ji.play.ui.settings.SettingsScreen

@Composable
private fun ScreenSurface(content: @Composable () -> Unit) {
    // Player route intentionally skips this: an opaque Compose surface would
    // cover the SurfaceView layer that libmpv renders into.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        content()
    }
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel()

    NavHost(navController = navController, startDestination = "library") {
        composable("library") {
            ScreenSurface {
                LibraryScreen(
                    onOpenFolder = { folder ->
                        navController.navigate("folder/${Uri.encode(folder)}")
                    },
                    onOpenMedia = { itemId -> navController.navigate("player/$itemId") },
                    onOpenSettings = { navController.navigate("settings") },
                    viewModel = libraryViewModel
                )
            }
        }
        composable(
            route = "folder/{path}",
            arguments = listOf(navArgument("path") { type = NavType.StringType })
        ) {
            ScreenSurface {
                FolderScreen(
                    onBack = { navController.popBackStack() },
                    onOpenMedia = { itemId -> navController.navigate("player/$itemId") }
                )
            }
        }
        composable(
            route = "player/{itemId}",
            arguments = listOf(navArgument("itemId") { type = NavType.StringType })
        ) {
            PlayerScreen(onBack = { navController.popBackStack() })
        }
        composable("settings") {
            ScreenSurface {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onRootsChanged = libraryViewModel::rescan,
                    onOpenAbout = { navController.navigate("about") }
                )
            }
        }
        composable("about") {
            ScreenSurface {
                AboutScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
