package io.github.antonldev.radiodroid3

import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import io.github.antonldev.radiodroid3.data.DataCategory
import io.github.antonldev.radiodroid3.station.StationFilterHelpers
import io.github.antonldev.radiodroid3.station.StationsFilter
import io.github.antonldev.radiodroid3.ui.components.CollapsibleHeader
import io.github.antonldev.radiodroid3.ui.components.TvAwarePullToRefreshBox
import io.github.antonldev.radiodroid3.ui.components.dismissFocusOnTapOutside
import io.github.antonldev.radiodroid3.ui.components.rememberScrollHeaderVisibility
import io.github.antonldev.radiodroid3.ui.components.rememberTvSearchFieldState
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

private enum class CategorySortOrder(val label: String) {
    COUNT_DESC("Count ↓"),
    COUNT_ASC("Count ↑"),
    NAME_ASC("A–Z")
}

class FragmentCategories : FragmentBase() {
    private data class CategoriesUiState(
        val categories: List<DataCategory> = emptyList(),
        val isRefreshing: Boolean = false,
        val sortOrder: CategorySortOrder = CategorySortOrder.NAME_ASC,
        val filterQuery: String = ""
    )

    private val uiState = MutableStateFlow(CategoriesUiState())
    private var rawCategories: List<DataCategory> = emptyList()
    private var parsedRawResult: String? = null
    private var parsedCategories: List<DataCategory> = emptyList()
    private var parsedSortedCategories: List<DataCategory> = emptyList()
    private var searchStyle = StationsFilter.SearchStyle.ByName
    private var singleUseFilter = false
    private var sharedPref: SharedPreferences? = null

    fun setBaseSearchLink(searchStyle: StationsFilter.SearchStyle) {
        this.searchStyle = searchStyle
        val defaultSort = if (searchStyle == StationsFilter.SearchStyle.ByTagExact) {
            CategorySortOrder.COUNT_DESC
        } else {
            CategorySortOrder.NAME_ASC
        }
        uiState.update { it.copy(sortOrder = defaultSort) }
    }

    private fun clickOnItem(theData: DataCategory) {
        val m = activity as? ActivityMain ?: return
        m.search(searchStyle, theData.name)
    }

    private fun applyFilterAndSort(
        list: List<DataCategory>,
        query: String,
        order: CategorySortOrder
    ): List<DataCategory> {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            list
        } else {
            list.filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    (it.label?.contains(trimmed, ignoreCase = true) == true)
            }
        }
        return when (order) {
            CategorySortOrder.COUNT_DESC -> filtered.sortedWith(
                compareByDescending<DataCategory> { it.usedCount }
                    .thenBy { it.getSortField().lowercase() }
            )
            CategorySortOrder.COUNT_ASC -> filtered.sortedWith(
                compareBy<DataCategory> { it.usedCount }
                    .thenBy { it.getSortField().lowercase() }
            )
            CategorySortOrder.NAME_ASC -> filtered.sorted()
        }
    }

    private fun decodeAndFilterCategories(
        ctx: android.content.Context,
        raw: String?
    ): List<DataCategory> {
        val prefs = sharedPref ?: PreferenceManager.getDefaultSharedPreferences(ctx).also {
            sharedPref = it
        }
        val showSingleUseTags = prefs.getBoolean("single_use_tags", false)
        val filteredCategoriesList = ArrayList<DataCategory>()
        val data = DataCategory.decodeJson(raw)

        if (BuildConfig.DEBUG) Log.d(TAG, "categories count:${data.size}")
        val countryDict = CountryCodeDictionary.instance
        val flagsDict = CountryFlagsLoader.instance

        for (aData in data) {
            if (singleUseFilter && StationFilterHelpers.isTrashTag(aData.name)) continue

            if (!singleUseFilter || showSingleUseTags || aData.usedCount > 1) {
                if (searchStyle == StationsFilter.SearchStyle.ByCountryCodeExact) {
                    aData.label = countryDict.getCountryByCode(aData.name)
                    aData.icon = flagsDict.getFlag(ctx, aData.name)
                }
                filteredCategoriesList.add(aData)
            }
        }
        return filteredCategoriesList
    }

    override suspend fun processResultInBackground(rawResult: String) {
        val ctx = context ?: return
        val filtered = decodeAndFilterCategories(ctx, rawResult)
        val state = uiState.value
        val sorted = applyFilterAndSort(filtered, state.filterQuery, state.sortOrder)
        parsedCategories = filtered
        parsedSortedCategories = sorted
        parsedRawResult = rawResult
    }

    override fun refreshListGui() {
        val ctx = context ?: return
        val raw = getUrlResult() ?: return

        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the categories list.")

        if (parsedRawResult === raw) {
            rawCategories = parsedCategories
            uiState.update { it.copy(categories = parsedSortedCategories) }
        } else {
            val filtered = decodeAndFilterCategories(ctx, raw)
            rawCategories = filtered
            uiState.update { state ->
                state.copy(categories = applyFilterAndSort(rawCategories, state.filterQuery, state.sortOrder))
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        refreshListGui()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    CategoriesScreen(
                        categories = state.categories,
                        isRefreshing = state.isRefreshing,
                        sortOrder = state.sortOrder,
                        filterQuery = state.filterQuery,
                        onFilterQueryChange = { query ->
                            uiState.update {
                                it.copy(
                                    filterQuery = query,
                                    categories = applyFilterAndSort(rawCategories, query, it.sortOrder)
                                )
                            }
                        },
                        onSortOrderChange = { newOrder ->
                            uiState.update {
                                it.copy(
                                    sortOrder = newOrder,
                                    categories = applyFilterAndSort(rawCategories, it.filterQuery, newOrder)
                                )
                            }
                        },
                        onRefresh = {
                            if (BuildConfig.DEBUG) {
                                Log.d(TAG, "onRefresh called from PullToRefreshBox")
                            }
                            uiState.update { it.copy(isRefreshing = true) }
                            downloadUrl(true, false)
                        },
                        onCategoryClick = { category -> clickOnItem(category) }
                    )
                }
            }
        }
    }

    fun enableSingleUseFilter(b: Boolean) {
        this.singleUseFilter = b
    }

    override fun downloadFinished() {
        uiState.update { it.copy(isRefreshing = false) }
    }

    companion object {
        private const val TAG = "FragmentCategories"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoriesScreen(
    categories: List<DataCategory>,
    isRefreshing: Boolean,
    sortOrder: CategorySortOrder,
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit,
    onSortOrderChange: (CategorySortOrder) -> Unit,
    onRefresh: () -> Unit,
    onCategoryClick: (DataCategory) -> Unit
) {
    val listState = rememberLazyListState()
    val headerVisible = rememberScrollHeaderVisibility(listState)
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CollapsibleHeader(
                visible = headerVisible || filterQuery.isNotEmpty()
            ) {
                CategoriesHeaderContent(
                    isLandscape = isLandscape,
                    sortOrder = sortOrder,
                    filterQuery = filterQuery,
                    onFilterQueryChange = onFilterQueryChange,
                    onSortOrderChange = onSortOrderChange
                )
            }

            TvAwarePullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).dismissFocusOnTapOutside()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = categories,
                        key = { index, item -> "${item.name}_${item.usedCount}_$index" }
                    ) { _, category ->
                        CategoryRowCard(
                            category = category,
                            modifier = Modifier.animateItem(),
                            onClick = { onCategoryClick(category) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriesHeaderContent(
    isLandscape: Boolean,
    sortOrder: CategorySortOrder,
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit,
    onSortOrderChange: (CategorySortOrder) -> Unit
) {
    val tvSearch = rememberTvSearchFieldState()
    val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        OutlinedTextField(
            value = filterQuery,
            onValueChange = onFilterQueryChange,
            readOnly = tvSearch.readOnly,
            placeholder = { Text(stringResource(R.string.action_search)) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            trailingIcon = if (filterQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onFilterQueryChange("") }) {
                        Text("✕")
                    }
                }
            } else {
                null
            },
            modifier = fieldModifier.then(tvSearch.modifier)
        )
    }
    val sortChips: @Composable () -> Unit = {
        CategorySortOrder.entries.forEach { order ->
            FilterChip(
                selected = sortOrder == order,
                onClick = { onSortOrderChange(order) },
                label = { Text(order.label) }
            )
        }
    }
    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            searchField(Modifier.weight(1f))
            sortChips()
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            searchField(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sortChips()
            }
        }
    }
}

private const val PILL_CORNER_PERCENT = 50

@Composable
private fun CategoryRowCard(
    category: DataCategory,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val displayTitle = if (!category.label.isNullOrEmpty()) category.label else category.name

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (category.icon != null) {
                AndroidView(
                    modifier = Modifier.size(32.dp),
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                        }
                    },
                    update = { iv ->
                        iv.setImageDrawable(category.icon)
                    }
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(PILL_CORNER_PERCENT),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = category.usedCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
