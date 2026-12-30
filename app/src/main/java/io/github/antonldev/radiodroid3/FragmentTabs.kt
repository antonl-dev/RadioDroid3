package io.github.antonldev.radiodroid3

import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.telephony.TelephonyManager
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import io.github.antonldev.radiodroid3.interfaces.IFragmentRefreshable
import io.github.antonldev.radiodroid3.interfaces.IFragmentSearchable
import io.github.antonldev.radiodroid3.station.FragmentStations
import io.github.antonldev.radiodroid3.station.SearchViewModel
import io.github.antonldev.radiodroid3.station.StationsFilter
import io.github.antonldev.radiodroid3.station.StationsTab
import io.github.antonldev.radiodroid3.station.StationsTabConfig
import io.github.antonldev.radiodroid3.utils.LoadingState
import io.github.antonldev.radiodroid3.utils.LocalCountryHelper

class FragmentTabs : Fragment(), IFragmentRefreshable, IFragmentSearchable {
    private val itsAdressWWWLocal = "json/stations/bycountryexact/internet?order=clickcount&reverse=true"
    private val itsAdressWWWTopClick = "json/stations/topclick/100"
    private val itsAdressWWWTopVote = "json/stations/topvote/100"
    private val itsAdressWWWChangedLately = "json/stations/lastchange/100"
    private val itsAdressWWWCurrentlyHeard = "json/stations/lastclick/100"
    private val itsAdressWWWTags = "json/tags?order=stationcount&reverse=true&limit=1000&hidebroken=true"
    private val itsAdressWWWCountries = "json/countrycodes"
    private val itsAdressWWWLanguages = "json/languages"

    // Search may be requested before onCreateView or before Search tab is created
    private var queuedSearchQuery: String? = null
    private var queuedSearchStyle: StationsFilter.SearchStyle = StationsFilter.SearchStyle.ByName
    private var hasQueuedSearch = false
    private var previousTabBeforeSearch: Int = -1

    private var viewPager: ViewPager2? = null
    private var tabLayoutMediator: TabLayoutMediator? = null
    private var pageChangeCallback: ViewPager2.OnPageChangeCallback? = null
    private var activeTabs: List<StationsTab> = emptyList()
    private var localAdapterIndex: Int = -1
    private var searchAdapterIndex: Int = -1
    private var loadedCountryCode: String? = null
    private var localTabUrl: String = itsAdressWWWLocal

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val x = inflater.inflate(R.layout.layout_tabs, container, false)
        val tabLayout = requireActivity().findViewById<TabLayout>(R.id.tabs)
        val pager = x.findViewById<ViewPager2>(R.id.viewpager)
        viewPager = pager

        setupViewPager(pager, tabLayout)

        val searchViewModel = ViewModelProvider(requireActivity())[SearchViewModel::class.java]
        if (hasQueuedSearch) {
            Log.d("TABS", "do queued search by name:$queuedSearchQuery")
            search(queuedSearchStyle, queuedSearchQuery)
        } else {
            val savedTab = searchViewModel.selectedTabIndex
            if (savedTab in activeTabs.indices) {
                pager.setCurrentItem(savedTab, false)
            }
        }

        context?.let { ctx ->
            tabLayout.isInlineLabel = true
            tabLayout.tabIconTint = null
            updateLocalTabFlag(tabLayout, ctx)
        }

        return x
    }

    override fun onDestroyView() {
        tabLayoutMediator?.detach()
        tabLayoutMediator = null
        pageChangeCallback?.let { viewPager?.unregisterOnPageChangeCallback(it) }
        pageChangeCallback = null
        viewPager = null
        super.onDestroyView()
    }

    private fun updateLocalTabFlag(tabLayout: TabLayout, ctx: Context) {
        if (localAdapterIndex < 0) return
        val showFlag = PreferenceManager.getDefaultSharedPreferences(ctx)
            .getBoolean("show_local_country_flag", true)
        val countryCode = if (showFlag) getCountryCode() else null
        val flag = if (countryCode != null) CountryFlagsLoader.instance.getFlag(ctx, countryCode) else null
        tabLayout.getTabAt(localAdapterIndex)?.icon = flag
    }

    override fun onResume() {
        super.onResume()
        val tabLayout = requireActivity().findViewById<TabLayout>(R.id.tabs)
        tabLayout.visibility = View.VISIBLE
        val pager = viewPager
        val ctx = context
        if (pager != null && ctx != null && getCountryCode() != loadedCountryCode) {
            setupViewPager(pager, tabLayout)
        }
        ctx?.let { updateLocalTabFlag(tabLayout, it) }
        syncCurrentTabLoading()
    }

    override fun onPause() {
        super.onPause()
        requireActivity().findViewById<TabLayout>(R.id.tabs).visibility = View.GONE
        LoadingState.setActive(KEY_TAB_DOWNLOAD, false)
    }

    private fun getAutoDetectedCountryCode(ctx: Context): String? {
        val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        var result: String? = null
        if (tm != null) {
            val networkCode = tm.networkCountryIso
            Log.d("MAIN", "Network country code: '$networkCode'")
            if (!networkCode.isNullOrEmpty() && networkCode.length == 2) {
                result = networkCode
            } else {
                val simCode = tm.simCountryIso
                Log.d("MAIN", "Sim country code: '$simCode'")
                if (!simCode.isNullOrEmpty() && simCode.length == 2) {
                    result = simCode
                }
            }
        }
        if (result == null) {
            val localeCountry = androidx.core.os.ConfigurationCompat
                .getLocales(ctx.resources.configuration)[0]?.country.orEmpty()
            Log.d("MAIN", "Locale: '$localeCountry'")
            if (localeCountry.length == 2) {
                result = localeCountry
            }
        }
        return result
    }

    private fun getCountryCode(): String? {
        val ctx = context ?: return null
        val prefValue = PreferenceManager.getDefaultSharedPreferences(ctx)
            .getString(LocalCountryHelper.PREF_KEY, LocalCountryHelper.VALUE_AUTO)
        return LocalCountryHelper.resolveCountryCode(prefValue, getAutoDetectedCountryCode(ctx))
    }

    private fun setupViewPager(pager: ViewPager2, tabLayout: TabLayout) {
        val countryCode = getCountryCode()
        loadedCountryCode = countryCode
        localTabUrl = if (countryCode != null) {
            "json/stations/bycountrycodeexact/$countryCode?order=clickcount&reverse=true"
        } else {
            itsAdressWWWLocal
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val enabledTabs = StationsTabConfig.activeTabs(prefs, countryCode != null)
        activeTabs = enabledTabs
        localAdapterIndex = enabledTabs.indexOf(StationsTab.LOCAL)
        searchAdapterIndex = enabledTabs.indexOf(StationsTab.SEARCH)

        pager.isSaveEnabled = false
        pager.adapter = TabsPagerAdapter(enabledTabs, countryCode)
        pager.post {
            pager.getChildAt(0)?.requestLayout()
            pager.requestLayout()
        }
        tabLayoutMediator = TabLayoutMediator(tabLayout, pager) { tab, position ->
            tab.setText(enabledTabs[position].titleRes)
        }.also { it.attach() }

        val callback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (isAdded) {
                    ViewModelProvider(requireActivity())[SearchViewModel::class.java].selectedTabIndex = position
                }
                if (position != searchAdapterIndex) {
                    previousTabBeforeSearch = -1
                } else if (hasQueuedSearch) {
                    val searchFrag = findFragmentAt(position) as? IFragmentSearchable
                    if (searchFrag != null) {
                        val query = queuedSearchQuery
                        val style = queuedSearchStyle
                        hasQueuedSearch = false
                        queuedSearchQuery = null
                        queuedSearchStyle = StationsFilter.SearchStyle.ByName
                        searchFrag.search(style, query)
                    }
                }
                (activity as? ActivityMain)?.updateBackPressedCallbackState()
                syncCurrentTabLoading()
            }
        }
        pageChangeCallback = callback
        pager.registerOnPageChangeCallback(callback)
        pager.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if ((bottom - top) != (oldBottom - oldTop)) {
                pager.post {
                    pager.getChildAt(0)?.requestLayout()
                    pager.requestLayout()
                }
            }
        }
    }

    private fun createTabFragment(tab: StationsTab): Fragment {
        val ctx = context
        val isTv = ctx != null && Utils.isRunningOnTV(ctx)

        return when (tab) {
            StationsTab.TAGS -> FragmentCategories().apply {
                arguments = Bundle().apply { putString("url", itsAdressWWWTags) }
                enableSingleUseFilter(true)
                setBaseSearchLink(StationsFilter.SearchStyle.ByTagExact)
            }
            StationsTab.COUNTRIES -> FragmentCategories().apply {
                arguments = Bundle().apply { putString("url", itsAdressWWWCountries) }
                setBaseSearchLink(StationsFilter.SearchStyle.ByCountryCodeExact)
            }
            StationsTab.LANGUAGES -> FragmentCategories().apply {
                arguments = Bundle().apply { putString("url", itsAdressWWWLanguages) }
                setBaseSearchLink(StationsFilter.SearchStyle.ByLanguageExact)
            }
            StationsTab.SEARCH -> createSearchTabFragment()
            else -> createStationsTabFragment(tabUrl(tab), isTv)
        }
    }

    private fun tabUrl(tab: StationsTab): String = when (tab) {
        StationsTab.LOCAL -> localTabUrl
        StationsTab.TOP_CLICK -> itsAdressWWWTopClick
        StationsTab.TOP_VOTE -> itsAdressWWWTopVote
        StationsTab.CHANGED_LATELY -> itsAdressWWWChangedLately
        StationsTab.CURRENTLY_HEARD -> itsAdressWWWCurrentlyHeard
        else -> ""
    }

    private fun createSearchTabFragment(): Fragment = createStationsTabFragment("", enableSearch = true).apply {
        if (!hasQueuedSearch) return@apply
        val query = queuedSearchQuery
        val style = queuedSearchStyle
        hasQueuedSearch = false
        queuedSearchQuery = null
        queuedSearchStyle = StationsFilter.SearchStyle.ByName
        search(style, query)
    }

    private fun createStationsTabFragment(url: String, enableSearch: Boolean): FragmentStations =
        FragmentStations().apply {
            arguments = Bundle().apply {
                putString("url", url)
                if (enableSearch) putBoolean(FragmentStations.KEY_SEARCH_ENABLED, true)
            }
        }

    private fun findFragmentAt(position: Int): Fragment? {
        if (!isAdded || position !in activeTabs.indices) return null
        val itemId = viewPager?.adapter?.getItemId(position) ?: position.toLong()
        return childFragmentManager.findFragmentByTag("f$itemId")
    }

    fun focusCurrentPage(): Boolean {
        val currentView = viewPager?.let { findFragmentAt(it.currentItem)?.view }
        val target = (currentView as? ViewGroup)?.getChildAt(0) ?: currentView
        return target?.requestFocus(
            View.FOCUS_DOWN,
            Rect(0, 0, currentView?.width?.coerceAtLeast(1) ?: 1, 1)
        ) == true
    }

    override fun search(searchStyle: StationsFilter.SearchStyle, query: String?) {
        Log.d("TABS", "Search = $query searchStyle=$searchStyle")
        val pager = viewPager
        if (pager != null && searchAdapterIndex >= 0) {
            Log.d("TABS", "a Search = $query")
            if (pager.currentItem != searchAdapterIndex) {
                previousTabBeforeSearch = pager.currentItem
            }
            pager.setCurrentItem(searchAdapterIndex, false)
            val searchFrag = findFragmentAt(searchAdapterIndex) as? IFragmentSearchable
            if (searchFrag != null) {
                hasQueuedSearch = false
                queuedSearchQuery = null
                searchFrag.search(searchStyle, query)
            } else {
                queuedSearchQuery = query
                queuedSearchStyle = searchStyle
                hasQueuedSearch = true
            }
            (activity as? ActivityMain)?.updateBackPressedCallbackState()
        } else {
            Log.d("TABS", "b Search = $query")
            queuedSearchQuery = query
            queuedSearchStyle = searchStyle
            hasQueuedSearch = true
        }
    }

    fun canNavigateBackFromSearch(): Boolean {
        val pager = viewPager ?: return false
        return searchAdapterIndex >= 0 &&
            pager.currentItem == searchAdapterIndex &&
            previousTabBeforeSearch in activeTabs.indices
    }

    fun navigateBackFromSearch(): Boolean {
        val pager = viewPager
        val canNavigate = pager != null &&
            searchAdapterIndex >= 0 &&
            pager.currentItem == searchAdapterIndex &&
            previousTabBeforeSearch in activeTabs.indices
        if (canNavigate) {
            val target = previousTabBeforeSearch
            previousTabBeforeSearch = -1
            pager.setCurrentItem(target, true)
        }
        return canNavigate
    }

    override fun refresh() {
        val fragment = getCurrentFragment()
        if (fragment is FragmentBase) {
            fragment.downloadUrl(true)
        }
    }

    /**
     * Get the currently visible fragment for TV remote navigation.
     */
    fun getCurrentFragment(): Fragment? {
        val pager = viewPager ?: return null
        return findFragmentAt(pager.currentItem)
    }

    fun syncCurrentTabLoading() {
        val loading = (getCurrentFragment() as? FragmentBase)?.isDownloading == true
        LoadingState.setActive(KEY_TAB_DOWNLOAD, loading)
    }

    private inner class TabsPagerAdapter(
        private val tabs: List<StationsTab>,
        private val localCountryCode: String?
    ) : FragmentStateAdapter(this) {
        override fun getItemCount(): Int = tabs.size
        override fun getItemId(position: Int): Long {
            val tab = tabs[position]
            return if (tab == StationsTab.LOCAL) {
                (tab.ordinal.toLong() shl COUNTRY_ID_SHIFT) or
                    ((localCountryCode?.hashCode()?.toLong() ?: 0L) and COUNTRY_HASH_MASK)
            } else {
                tab.ordinal.toLong()
            }
        }

        override fun containsItem(itemId: Long): Boolean = tabs.indices.any { getItemId(it) == itemId }

        override fun createFragment(position: Int): Fragment = createTabFragment(tabs[position])
    }

    companion object {
        private const val KEY_TAB_DOWNLOAD = "tabs_current_download"
        private const val COUNTRY_ID_SHIFT = 32
        private const val COUNTRY_HASH_MASK = 0xFFFFFFFFL
    }
}
