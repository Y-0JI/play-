package io.github.y0ji.play.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.y0ji.play.ui.folder.FolderScreen
import io.github.y0ji.play.ui.library.LibraryScreen

@Composable
fun AppNav() {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "library") {
        composable("library") {
            LibraryScreen(
                onOpenFolder = { folder ->
                    navController.navigate("folder/${Uri.encode(folder)}")
                }
            )
        }
        composable(
            route = "folder/{path}",
            arguments = listOf(navArgument("path") { type = NavType.StringType })
        ) {
            FolderScreen(onBack = { navController.popBackStack() })
        }
    }
}
