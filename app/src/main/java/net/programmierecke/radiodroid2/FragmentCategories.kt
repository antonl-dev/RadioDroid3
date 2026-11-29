package net.programmierecke.radiodroid2

import android.content.SharedPreferences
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import net.programmierecke.radiodroid2.data.DataCategory
import net.programmierecke.radiodroid2.station.StationsFilter
import net.programmierecke.radiodroid2.ui.theme.RadioDroidTheme

private enum class CategorySortOrder(val label: String) {
    COUNT_DESC("Count ↓"),
    COUNT_ASC("Count ↑"),
    NAME_ASC("A–Z")
}

class FragmentCategories : FragmentBase() {
    private data class CategoriesUiState(
        val categories: List<DataCategory> = emptyList(),
        val isRefreshing: Boolean = false,
        val sortOrder: CategorySortOrder = CategorySortOrder.NAME_ASC
    )

    private val uiState = MutableStateFlow(CategoriesUiState())
    private var rawCategories: List<DataCategory> = emptyList()
    private var searchStyle = StationsFilter.SearchStyle.ByName
    private var singleUseFilter = false
    private var sharedPref: SharedPreferences? = null

    fun SetBaseSearchLink(searchStyle: StationsFilter.SearchStyle) {
        this.searchStyle = searchStyle
        val defaultSort = if (searchStyle == StationsFilter.SearchStyle.ByTagExact) {
            CategorySortOrder.COUNT_DESC
        } else {
            CategorySortOrder.NAME_ASC
        }
        uiState.update { it.copy(sortOrder = defaultSort) }
    }

    internal fun ClickOnItem(theData: DataCategory) {
        val m = activity as? ActivityMain ?: return
        m.Search(searchStyle, theData.Name)
    }

    private fun sortCategories(list: List<DataCategory>, order: CategorySortOrder): List<DataCategory> {
        return when (order) {
            CategorySortOrder.COUNT_DESC -> list.sortedWith(
                compareByDescending<DataCategory> { it.UsedCount }
                    .thenBy { it.getSortField().lowercase() }
            )
            CategorySortOrder.COUNT_ASC -> list.sortedWith(
                compareBy<DataCategory> { it.UsedCount }
                    .thenBy { it.getSortField().lowercase() }
            )
            CategorySortOrder.NAME_ASC -> list.sorted()
        }
    }

    override fun RefreshListGui() {
        val ctx = context ?: return

        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the categories list.")

        val prefs = sharedPref ?: PreferenceManager.getDefaultSharedPreferences(ctx).also {
            sharedPref = it
        }
        val showSingleUseTags = prefs.getBoolean("single_use_tags", false)

        val filteredCategoriesList = ArrayList<DataCategory>()
        val data = DataCategory.DecodeJson(getUrlResult())

        if (BuildConfig.DEBUG) Log.d(TAG, "categories count:${data.size}")
        val countryDict = CountryCodeDictionary.instance
        val flagsDict = CountryFlagsLoader.instance

        for (aData in data) {
            if (!singleUseFilter || showSingleUseTags || aData.UsedCount > 1) {
                if (searchStyle == StationsFilter.SearchStyle.ByCountryCodeExact) {
                    aData.Label = countryDict.getCountryByCode(aData.Name)
                    aData.Icon = flagsDict.getFlag(ctx, aData.Name)
                }
                filteredCategoriesList.add(aData)
            }
        }

        rawCategories = filteredCategoriesList
        uiState.update { state ->
            state.copy(categories = sortCategories(rawCategories, state.sortOrder))
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        RefreshListGui()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    CategoriesScreen(
                        categories = state.categories,
                        isRefreshing = state.isRefreshing,
                        sortOrder = state.sortOrder,
                        onSortOrderChange = { newOrder ->
                            uiState.update {
                                it.copy(
                                    sortOrder = newOrder,
                                    categories = sortCategories(rawCategories, newOrder)
                                )
                            }
                        },
                        onRefresh = {
                            if (BuildConfig.DEBUG) {
                                Log.d(TAG, "onRefresh called from PullToRefreshBox")
                            }
                            uiState.update { it.copy(isRefreshing = true) }
                            DownloadUrl(true, false)
                        },
                        onCategoryClick = { category -> ClickOnItem(category) }
                    )
                }
            }
        }
    }

    fun EnableSingleUseFilter(b: Boolean) {
        this.singleUseFilter = b
    }

    override fun DownloadFinished() {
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
    onSortOrderChange: (CategorySortOrder) -> Unit,
    onRefresh: () -> Unit,
    onCategoryClick: (DataCategory) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CategorySortOrder.entries.forEach { order ->
                    FilterChip(
                        selected = sortOrder == order,
                        onClick = { onSortOrderChange(order) },
                        label = { Text(order.label) }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = categories,
                        key = { index, item -> "${item.Name}_${item.UsedCount}_$index" }
                    ) { _, category ->
                        CategoryRowCard(
                            category = category,
                            onClick = { onCategoryClick(category) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRowCard(
    category: DataCategory,
    onClick: () -> Unit
) {
    val displayTitle = if (!category.Label.isNullOrEmpty()) category.Label else category.Name

    ElevatedCard(
        modifier = Modifier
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
            if (category.Icon != null) {
                AndroidView(
                    modifier = Modifier.size(32.dp),
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                        }
                    },
                    update = { iv ->
                        iv.setImageDrawable(category.Icon)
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
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = category.UsedCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
