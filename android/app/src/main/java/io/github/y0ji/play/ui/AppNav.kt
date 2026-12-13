package io.github.y0ji.play.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.y0ji.play.ui.folder.FolderScreen
import io.github.y0ji.play.ui.library.LibraryScreen
import io.github.y0ji.play.ui.library.LibraryViewModel
import io.github.y0ji.play.ui.player.PlayerScreen
import io.github.y0ji.play.ui.settings.SettingsScreen

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel()

    NavHost(navController = navController, startDestination = "library") {
        composable("library") {
            LibraryScreen(
                onOpenFolder = { folder ->
                    navController.navigate("folder/${Uri.encode(folder)}")
                },
                onOpenMedia = { itemId -> navController.navigate("player/$itemId") },
                onOpenSettings = { navController.navigate("settings") },
                viewModel = libraryViewModel
            )
        }
        composable(
            route = "folder/{path}",
            arguments = listOf(navArgument("path") { type = NavType.StringType })
        ) {
            FolderScreen(
                onBack = { navController.popBackStack() },
                onOpenMedia = { itemId -> navController.navigate("player/$itemId") }
            )
        }
        composable(
            route = "player/{itemId}",
            arguments = listOf(navArgument("itemId") { type = NavType.StringType })
        ) {
            PlayerScreen(onBack = { navController.popBackStack() })
        }
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onRootsChanged = libraryViewModel::rescan
            )
        }
    }
}
