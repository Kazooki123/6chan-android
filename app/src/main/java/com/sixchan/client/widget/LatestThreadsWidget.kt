package com.sixchan.client.widget

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sixchan.client.MainActivity
import com.sixchan.client.R
import com.sixchan.client.data.api.Thread
import com.sixchan.client.data.repository.BoardRepository
import com.sixchan.client.data.settings.SettingsStore
import com.sixchan.client.shortcuts.ShortcutsController
import com.sixchan.client.ui.theme.DarkColors
import com.sixchan.client.ui.theme.LightColors
import com.sixchan.client.util.userMessage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

/** Internal state rendered by the widget. */
private sealed interface WidgetState {
    data object NotConfigured : WidgetState
    data class Error(val message: String) : WidgetState
    data class Ready(val board: String, val threads: List<Thread>) : WidgetState
}

/** Hilt entry point: lets the widget grab singletons without an injected receiver. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun settingsStore(): SettingsStore
    fun boardRepository(): BoardRepository
}

/** Receiver referenced from the manifest; delegates all work to [LatestThreadsWidget]. */
class LatestThreadsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LatestThreadsWidget
}

/**
 * "Latest threads" home-screen widget for one pinned board.
 *
 * - Pinned board is chosen in Settings (or defaults to unset).
 * - Refreshes every 30 minutes via updatePeriodMillis, and immediately when
 *   its header refresh button is tapped or the setting changes.
 * - Uses the same dynamic color schemes as the app, so the widget follows
 *   the user's wallpaper on Android 12+.
 * - Tapping a thread deep-links straight into it.
 */
object LatestThreadsWidget : GlanceAppWidget() {

    private const val THREADS_ON_WIDGET = 5

    private val KEY_BOARD = ActionParameters.Key<String>(ShortcutsController.EXTRA_BOARD)
    private val KEY_THREAD_ID = ActionParameters.Key<Long>(ShortcutsController.EXTRA_THREAD_ID)
    private val KEY_SCREEN = ActionParameters.Key<String>(ShortcutsController.EXTRA_SCREEN)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
        val settings = entryPoint.settingsStore()
        val repository = entryPoint.boardRepository()

        val state = when (val board = settings.widgetBoard.first()) {
            null -> WidgetState.NotConfigured
            else -> repository.threads(board, page = 1).fold(
                onSuccess = { threads -> WidgetState.Ready(board, threads.take(THREADS_ON_WIDGET)) },
                onFailure = { WidgetState.Error(it.userMessage()) },
            )
        }

        provideContent { WidgetContent(state) }
    }

    /** Updates every placed instance of this widget (used by Settings). */
    suspend fun refreshAll(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        manager.getGlanceIds(LatestThreadsWidget::class.java).forEach { glanceId ->
            update(context, glanceId)
        }
    }

    @Composable
    private fun WidgetContent(state: WidgetState) {
        GlanceTheme(colors = widgetColors()) {
            when (state) {
                WidgetState.NotConfigured -> NotConfiguredContent()
                is WidgetState.Error -> ErrorContent(state.message)
                is WidgetState.Ready -> ThreadsContent(state)
            }
        }
    }

    /** Wallpaper-derived palette on Android 12+, brand palette below. */
    @Composable
    private fun widgetColors() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        ColorProviders(dynamicLightColorScheme(context), dynamicDarkColorScheme(context))
    } else {
        ColorProviders(LightColors, DarkColors)
    }

    @Composable
    private fun NotConfiguredContent() {
        val context = LocalContext.current
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = context.getString(R.string.widget_not_configured),
                style = TextStyle(color = GlanceTheme.colors.onBackground),
            )
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = context.getString(R.string.widget_open_settings),
                style = TextStyle(color = GlanceTheme.colors.primary),
                modifier = GlanceModifier.clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(KEY_SCREEN to ShortcutsController.SCREEN_SETTINGS),
                    ),
                ),
            )
        }
    }

    @Composable
    private fun ErrorContent(message: String) {
        val context = LocalContext.current
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = TextStyle(color = GlanceTheme.colors.error),
                maxLines = 3,
            )
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = context.getString(R.string.widget_retry),
                style = TextStyle(color = GlanceTheme.colors.primary),
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshAction>()),
            )
        }
    }

    @Composable
    private fun ThreadsContent(state: WidgetState.Ready) {
        val context = LocalContext.current
        Column(modifier = GlanceModifier.fillMaxSize().padding(12.dp)) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "/${state.board}/",
                    style = TextStyle(
                        color = GlanceTheme.colors.onBackground,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Spacer(GlanceModifier.width(8.dp))
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = context.getString(R.string.widget_refresh),
                    modifier = GlanceModifier
                        .size(18.dp)
                        .clickable(actionRunCallback<RefreshAction>()),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onBackground),
                )
            }

            if (state.threads.isEmpty()) {
                Text(
                    text = context.getString(R.string.widget_no_threads),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                )
            } else {
                state.threads.forEach { thread ->
                    ThreadRow(state.board, thread)
                    Spacer(GlanceModifier.height(6.dp))
                }
            }
        }
    }

    @Composable
    private fun ThreadRow(board: String, thread: Thread) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(
                            KEY_BOARD to board,
                            KEY_THREAD_ID to thread.id,
                        ),
                    ),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = thread.subject ?: thread.excerpt ?: "…",
                style = TextStyle(color = GlanceTheme.colors.onBackground),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = thread.replyCount.toString(),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                maxLines = 1,
            )
        }
    }
}

/** Re-runs [LatestThreadsWidget.provideGlance] when the widget refresh is tapped. */
private class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        LatestThreadsWidget.update(context, glanceId)
    }
}
