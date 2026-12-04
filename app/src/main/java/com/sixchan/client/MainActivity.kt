package com.sixchan.client

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.sixchan.client.shortcuts.ShortcutsController
import com.sixchan.client.ui.navigation.AppNavHost
import com.sixchan.client.ui.navigation.Routes
import com.sixchan.client.ui.theme.SixChanTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

/**
 * Single-activity host for the whole Compose UI.
 *
 * Deep links arrive from three sources, all normalized by [DeepLink]:
 *  - the `sixchan://` URI scheme (board and thread views),
 *  - launcher shortcuts (long-press the app icon),
 *  - the home-screen widget (thread taps).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val newIntents = MutableStateFlow<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        newIntents.value = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SixChanTheme {
                val navController = rememberNavController()

                // Cold start: the launching intent may already carry a deep link.
                LaunchedEffect(navController) {
                    navigateToDeepLink(navController, intent)
                }
                // Warm start while the activity is on top (singleTop).
                LaunchedEffect(navController) {
                    newIntents.filterNotNull().collect { incoming ->
                        navigateToDeepLink(navController, incoming)
                        newIntents.value = null
                    }
                }

                AppNavHost(navController = navController)
            }
        }
    }

    private fun navigateToDeepLink(navController: NavController, intent: Intent?) {
        when (val target = DeepLink.fromIntent(intent)) {
            DeepLink.Settings -> navController.navigate(Routes.SETTINGS)
            is DeepLink.Board -> navController.navigate(Routes.board(target.slug))
            is DeepLink.Thread -> navController.navigate(Routes.thread(target.board, target.threadId))
            DeepLink.Boards, null -> Unit
        }
    }
}

/** Destinations that external entry points (widget, shortcuts, URIs) can request. */
sealed interface DeepLink {
    data object Boards : DeepLink
    data object Settings : DeepLink
    data class Board(val slug: String) : DeepLink
    data class Thread(val board: String, val threadId: Long) : DeepLink

    companion object {
        fun fromIntent(intent: Intent?): DeepLink? {
            if (intent == null) return null
            val board = intent.getStringExtra(ShortcutsController.EXTRA_BOARD)
            val threadId = intent.getLongExtra(ShortcutsController.EXTRA_THREAD_ID, -1L)
            val screen = intent.getStringExtra(ShortcutsController.EXTRA_SCREEN)
            return when {
                intent.action == ShortcutsController.ACTION_OPEN_SETTINGS ||
                    screen == ShortcutsController.SCREEN_SETTINGS -> Settings

                board != null && threadId > 0 -> Thread(board, threadId)
                board != null -> Board(board)

                intent.action == Intent.ACTION_VIEW -> fromUri(intent.data)
                else -> null
            }
        }

        /** Parses `sixchan://board/{slug}` and `sixchan://thread/{slug}/{id}`. */
        private fun fromUri(data: Uri?): DeepLink? {
            if (data?.scheme != "sixchan") return null
            val segments = data.pathSegments
            return when (data.host) {
                "board" -> segments.firstOrNull()?.let { Board(it) }
                "thread" -> {
                    val board = segments.getOrNull(0) ?: return null
                    val id = segments.getOrNull(1)?.toLongOrNull() ?: return null
                    Thread(board, id)
                }
                else -> null
            }
        }
    }
}
