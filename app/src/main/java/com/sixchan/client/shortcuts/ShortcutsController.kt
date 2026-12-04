package com.sixchan.client.shortcuts

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.sixchan.client.MainActivity
import com.sixchan.client.R
import com.sixchan.client.data.api.Board

/**
 * Keeps the launcher's dynamic shortcuts (long-press the app icon) in sync
 * with the user's favorite boards - up to [MAX_DYNAMIC_SHORTCUTS] favorites
 * become one-tap shortcuts to that board. A static "Settings" shortcut is
 * declared in res/xml/shortcuts.xml.
 */
object ShortcutsController {

    const val ACTION_OPEN_BOARD = "com.sixchan.client.action.OPEN_BOARD"
    const val ACTION_OPEN_SETTINGS = "com.sixchan.client.action.OPEN_SETTINGS"
    const val EXTRA_BOARD = "com.sixchan.client.extra.BOARD"
    const val EXTRA_THREAD_ID = "com.sixchan.client.extra.THREAD_ID"
    const val EXTRA_SCREEN = "com.sixchan.client.extra.SCREEN"
    const val SCREEN_SETTINGS = "settings"

    private const val MAX_DYNAMIC_SHORTCUTS = 4

    fun sync(context: Context, boards: List<Board>, favorites: Set<String>) {
        runCatching {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return
            val favoriteBoards = boards.filter { it.slug in favorites }.take(MAX_DYNAMIC_SHORTCUTS)
            manager.dynamicShortcuts = favoriteBoards.map { board ->
                ShortcutInfo.Builder(context, "board-${board.slug}")
                    .setShortLabel(board.name)
                    .setLongLabel(context.getString(R.string.shortcut_board_long, board.name))
                    .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_board))
                    .setIntent(
                        Intent(context, MainActivity::class.java)
                            .setAction(ACTION_OPEN_BOARD)
                            .putExtra(EXTRA_BOARD, board.slug),
                    )
                    .build()
            }
        }
    }
}
