package io.github.antonldev.radiodroid3

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import io.github.antonldev.radiodroid3.ui.components.TvAwarePullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.antonldev.radiodroid3.utils.LoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.data.DataStatistics
import io.github.antonldev.radiodroid3.interfaces.IFragmentRefreshable
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

class FragmentServerInfo : Fragment(), IFragmentRefreshable {
    private data class ServerInfoUiState(
        val isLoading: Boolean = false,
        val items: List<DataStatistics> = emptyList(),
        val hasError: Boolean = false
    )

    private val uiState = MutableStateFlow(ServerInfoUiState(isLoading = true))

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        download(false)

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    ServerInfoScreen(
                        isLoading = state.isLoading,
                        items = state.items,
                        hasError = state.hasError,
                        onRefresh = { download(true) }
                    )
                }
            }
        }
    }

    private fun download(forceUpdate: Boolean) {
        val act = activity ?: return
        uiState.update { it.copy(isLoading = true, hasError = false) }
        LoadingState.setActive(KEY_SERVER_INFO, true)

        val radioDroidApp = act.application as RadioDroidApp
        val httpClient = radioDroidApp.httpClient

        lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    Utils.downloadFeedRelative(httpClient, act, "json/stats", forceUpdate, null)
                }
            } finally {
                LoadingState.setActive(KEY_SERVER_INFO, false)
            }

            if (result != null) {
                val items = DataStatistics.decodeJson(result).toList()
                uiState.update { it.copy(isLoading = false, items = items, hasError = false) }
            } else {
                uiState.update { it.copy(isLoading = false, hasError = it.items.isEmpty()) }
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        ctx.getText(R.string.error_list_update),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun refresh() {
        download(true)
    }

    companion object {
        private const val KEY_SERVER_INFO = "server_info"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerInfoScreen(
    isLoading: Boolean,
    items: List<DataStatistics>,
    hasError: Boolean,
    onRefresh: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        TvAwarePullToRefreshBox(
            isRefreshing = isLoading && items.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                isLoading && items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                hasError && items.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.error_list_update),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onRefresh) {
                            Text(text = stringResource(R.string.refresh))
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        item {
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    items.forEachIndexed { index, stat ->
                                        ServerStatRow(stat)
                                        if (index < items.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val LONG_STAT_VALUE_THRESHOLD = 16

@Composable
private fun ServerStatRow(stat: DataStatistics) {
    if (stat.value.length > LONG_STAT_VALUE_THRESHOLD) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stat.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stat.value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stat.value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
