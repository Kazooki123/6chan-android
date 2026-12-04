package com.sixchan.client.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.sixchan.client.ui.screens.about.AboutScreen
import com.sixchan.client.ui.screens.boards.BoardsScreen
import com.sixchan.client.ui.screens.license.LicenseScreen
import com.sixchan.client.ui.screens.settings.SettingsScreen
import com.sixchan.client.ui.screens.thread.ThreadDetailScreen
import com.sixchan.client.ui.screens.threads.ThreadsScreen

/**
 * Route names and builders for the navigation graph.
 *
 * Board slugs are imageboard-style tokens ("g", "tech"); they are still
 * URL-encoded when built into a route so a server returning an exotic slug
 * (slashes, spaces, "?"...) can never break path matching - a raw "/"
 * inside a path argument would make [NavHostController.navigate] throw and
 * crash the app instead of simply opening the thread.
 */
object Routes {
    const val BOARDS = "boards"
    const val BOARD = "board/{slug}?title={title}"
    const val THREAD = "thread/{board}/{threadId}"
    const val SETTINGS = "settings"
    const val LICENSE = "license"
    const val ABOUT = "about"

    fun board(slug: String, title: String? = null): String =
        "board/${Uri.encode(slug)}?title=${Uri.encode(title ?: "")}"

    fun thread(board: String, threadId: Long): String =
        "thread/${Uri.encode(board)}/$threadId"
}

@Composable
fun AppNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(
        navController = navController,
        startDestination = Routes.BOARDS,
        modifier = modifier,
    ) {
        composable(Routes.BOARDS) {
            BoardsScreen(
                onOpenBoard = { board ->
                    navController.navigate(Routes.board(board.slug, board.name))
                },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(
            route = Routes.BOARD,
            arguments = listOf(
                navArgument("slug") { type = NavType.StringType },
                navArgument("title") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val slug = entry.arguments?.getString("slug").orEmpty()
            val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
            ThreadsScreen(
                boardSlug = slug,
                boardTitle = title,
                onBack = { navController.popBackStack() },
                onOpenThread = { threadId ->
                    navController.navigate(Routes.thread(slug, threadId))
                },
            )
        }

        composable(
            route = Routes.THREAD,
            arguments = listOf(
                navArgument("board") { type = NavType.StringType },
                navArgument("threadId") { type = NavType.LongType },
            ),
        ) { entry ->
            val board = entry.arguments?.getString("board").orEmpty()
            val threadId = entry.arguments?.getLong("threadId") ?: 0L
            ThreadDetailScreen(
                boardSlug = board,
                threadId = threadId,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAbout = { navController.navigate(Routes.ABOUT) },
                onOpenLicense = { navController.navigate(Routes.LICENSE) },
            )
        }

        composable(Routes.ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onOpenLicense = { navController.navigate(Routes.LICENSE) },
            )
        }

        composable(Routes.LICENSE) {
            LicenseScreen(onBack = { navController.popBackStack() })
        }
    }
}
