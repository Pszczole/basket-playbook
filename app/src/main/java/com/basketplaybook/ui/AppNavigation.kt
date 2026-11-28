package com.basketplaybook.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.basketplaybook.ui.editor.EditorScreen
import com.basketplaybook.ui.list.PlayListScreen
import com.basketplaybook.ui.viewer.ViewerScreen

private object Routes {
    const val LIST = "plays"
    const val EDITOR = "editor?playId={playId}"
    const val VIEWER = "viewer/{playId}"
    fun editor(id: Long = -1L) = "editor?playId=$id"
    fun viewer(id: Long) = "viewer/$id"
}

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            PlayListScreen(
                onOpen = { nav.navigate(Routes.viewer(it)) },
                onEdit = { nav.navigate(Routes.editor(it)) },
                onCreate = { nav.navigate(Routes.editor()) },
            )
        }
        composable(
            Routes.EDITOR,
            arguments = listOf(navArgument("playId") { type = NavType.LongType; defaultValue = -1L }),
        ) {
            EditorScreen(onBack = { nav.popBackStack() })
        }
        composable(
            Routes.VIEWER,
            arguments = listOf(navArgument("playId") { type = NavType.LongType }),
        ) {
            ViewerScreen(onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.editor(it)) })
        }
    }
}
