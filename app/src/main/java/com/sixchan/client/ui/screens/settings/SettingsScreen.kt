package com.sixchan.client.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sixchan.client.BuildConfig
import com.sixchan.client.R
import com.sixchan.client.data.settings.SettingsStore
import com.sixchan.client.util.toFileSizeLabel
import com.sixchan.client.widget.LatestThreadsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Settings: the API base URL the client talks to (with a live connection
 * check), the demo-data switch, content options, the storage card with the
 * in-app cache cleaner, the board pinned to the home-screen widget, and an
 * about card leading to the About page and the AGPL v3 license.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenLicense: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Reset the input whenever the saved URL changes (after a save).
    var urlInput by remember(state.baseUrl) { mutableStateOf(state.baseUrl) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard(title = stringResource(R.string.settings_connection)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.settings_base_url)) },
                    supportingText = {
                        Text(
                            stringResource(R.string.settings_base_url_help, SettingsStore.DEFAULT_BASE_URL),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.saveBaseUrl(urlInput) }) {
                        Text(stringResource(R.string.action_save))
                    }
                    OutlinedButton(onClick = { viewModel.saveAndTest(urlInput) }) {
                        Text(stringResource(R.string.action_test))
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_demo)) {
                Text(
                    text = stringResource(R.string.settings_demo_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_demo_toggle),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Switch(
                        checked = state.demoMode,
                        onCheckedChange = viewModel::setDemoMode,
                    )
                }
            }

            SectionCard(title = stringResource(R.string.settings_content)) {
                Text(
                    text = stringResource(R.string.settings_content_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SwitchRow(
                    label = stringResource(R.string.settings_blur_nsfw),
                    checked = state.prefs.blurNsfw,
                    onCheckedChange = viewModel::setBlurNsfw,
                )
                SwitchRow(
                    label = stringResource(R.string.settings_data_saver),
                    checked = state.prefs.dataSaver,
                    onCheckedChange = viewModel::setDataSaver,
                )
                SwitchRow(
                    label = stringResource(R.string.settings_show_flags),
                    checked = state.prefs.showFlags,
                    onCheckedChange = viewModel::setShowFlags,
                )
            }

            SectionCard(title = stringResource(R.string.settings_storage)) {
                Text(
                    text = stringResource(R.string.settings_cache_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(
                            R.string.settings_cache_size,
                            state.cacheBytes.toFileSizeLabel(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = viewModel::clearCache,
                        enabled = state.cacheBytes > 0L,
                    ) {
                        Text(stringResource(R.string.settings_clear_cache))
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_widget)) {
                Text(
                    text = stringResource(R.string.settings_widget_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    state.boardsLoading && state.boards.isEmpty() -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    }

                    state.boards.isNotEmpty() -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.widgetBoard == null,
                                onClick = {
                                    viewModel.setWidgetBoard(null)
                                    refreshWidget(context, scope)
                                },
                                label = { Text(stringResource(R.string.settings_widget_none)) },
                            )
                            state.boards.forEach { board ->
                                FilterChip(
                                    selected = state.widgetBoard == board.slug,
                                    onClick = {
                                        viewModel.setWidgetBoard(board.slug)
                                        refreshWidget(context, scope)
                                    },
                                    label = { Text("/${board.slug}/") },
                                )
                            }
                        }
                    }

                    else -> Text(
                        text = stringResource(R.string.settings_widget_no_boards),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionCard(title = stringResource(R.string.settings_about)) {
                Text(
                    text = stringResource(R.string.settings_about_text),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenAbout) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_open_about))
                }
                TextButton(onClick = onOpenLicense) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.settings_license))
                }
            }

            state.message?.let { message ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** Picking a board in Settings immediately refreshes every placed widget. */
private fun refreshWidget(context: Context, scope: CoroutineScope) {
    scope.launch { LatestThreadsWidget.refreshAll(context.applicationContext) }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

/** Label + switch row used by the content options. */
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
