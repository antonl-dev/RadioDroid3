package io.github.antonldev.radiodroid3

import android.content.Context
import android.os.Bundle
import android.telephony.TelephonyManager
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import io.github.antonldev.radiodroid3.interfaces.IFragmentRefreshable
import io.github.antonldev.radiodroid3.interfaces.IFragmentSearchable
import io.github.antonldev.radiodroid3.station.FragmentStations
import io.github.antonldev.radiodroid3.station.SearchViewModel
import io.github.antonldev.radiodroid3.station.StationsFilter
import io.github.antonldev.radiodroid3.utils.LoadingState
import io.github.antonldev.radiodroid3.station.StationsTab
import io.github.antonldev.radiodroid3.station.StationsTabConfig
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

    private var queuedSearchQuery: String? = null // Search may be requested before onCreateView
    private var queuedSearchStyle: StationsFilter.SearchStyle = StationsFilter.SearchStyle.ByName
    private var previousTabBeforeSearch: Int = -1

    private val fragments = arrayOfNulls<Fragment>(9)
    private var activeFragments: List<Fragment> = emptyList()
    private var localAdapterIndex: Int = -1
    private var searchAdapterIndex: Int = -1
    private val addresses = arrayOf(
        itsAdressWWWLocal,
        itsAdressWWWTopClick,
        itsAdressWWWTopVote,
        itsAdressWWWChangedLately,
        itsAdressWWWCurrentlyHeard,
        itsAdressWWWTags,
        itsAdressWWWCountries,
        itsAdressWWWLanguages,
        ""
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val x = inflater.inflate(R.layout.layout_tabs, container, false)
        val tabLayout = requireActivity().findViewById<TabLayout>(R.id.tabs)
        val pager = x.findViewById<ViewPager>(R.id.viewpager)
        viewPager = pager

        setupViewPager(pager)

        val searchViewModel = ViewModelProvider(requireActivity())[SearchViewModel::class.java]
        val queuedQuery = queuedSearchQuery
        if (queuedQuery != null) {
            Log.d("TABS", "do queued search by name:$queuedQuery")
            Search(queuedSearchStyle, queuedQuery)
            queuedSearchQuery = null
            queuedSearchStyle = StationsFilter.SearchStyle.ByName
        } else {
            val savedTab = searchViewModel.selectedTabIndex
            val count = pager.adapter?.count ?: 0
            if (savedTab in 0 until count) {
                pager.setCurrentItem(savedTab, false)
            }
        }

        /*
         * Now , this is a workaround ,
         * The setupWithViewPager doesn't works without the runnable .
         * Maybe a Support Library Bug .
         */
        tabLayout.post {
            val ctx = context
            if (ctx != null) {
                tabLayout.isInlineLabel = true
                tabLayout.tabIconTint = null
                tabLayout.setupWithViewPager(pager)
                updateLocalTabFlag(tabLayout, ctx)
                val targetTab = searchViewModel.selectedTabIndex
                val count = pager.adapter?.count ?: 0
                if (queuedQuery == null && targetTab in 0 until count) {
                    pager.setCurrentItem(targetTab, false)
                    tabLayout.getTabAt(targetTab)?.select()
                }
            }
        }

        return x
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
        context?.let { updateLocalTabFlag(tabLayout, it) }
        syncCurrentTabLoading()
    }

    override fun onPause() {
        super.onPause()
        requireActivity().findViewById<TabLayout>(R.id.tabs).visibility = View.GONE
        LoadingState.setActive(KEY_TAB_DOWNLOAD, false)
    }

    private fun getAutoDetectedCountryCode(ctx: Context): String? {
        val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        if (tm != null) {
            var countryCode = tm.networkCountryIso
            Log.d("MAIN", "Network country code: '$countryCode'")
            if (!countryCode.isNullOrEmpty() && countryCode.length == 2) {
                return countryCode
            }
            countryCode = tm.simCountryIso
            Log.d("MAIN", "Sim country code: '$countryCode'")
            if (!countryCode.isNullOrEmpty() && countryCode.length == 2) {
                return countryCode
            }
        }
        val localeCountry = androidx.core.os.ConfigurationCompat.getLocales(ctx.resources.configuration)[0]?.country.orEmpty()
        Log.d("MAIN", "Locale: '$localeCountry'")
        return if (localeCountry.length == 2) localeCountry else null
    }

    private fun getCountryCode(): String? {
        val ctx = context ?: return null
        addresses[IDX_LOCAL] = "json/stations/bycountrycodeexact/?order=clickcount&reverse=true"
        val prefValue = PreferenceManager.getDefaultSharedPreferences(ctx)
            .getString(LocalCountryHelper.PREF_KEY, LocalCountryHelper.VALUE_AUTO)
        return LocalCountryHelper.resolveCountryCode(prefValue, getAutoDetectedCountryCode(ctx))
    }

    private fun setupViewPager(pager: ViewPager) {
        val countryCode = getCountryCode()
        if (countryCode != null) {
            addresses[IDX_LOCAL] =
                "json/stations/bycountrycodeexact/$countryCode?order=clickcount&reverse=true"
        }

        fragments[IDX_LOCAL] = FragmentStations()
        fragments[IDX_TOP_CLICK] = FragmentStations()
        fragments[IDX_TOP_VOTE] = FragmentStations()
        fragments[IDX_CHANGED_LATELY] = FragmentStations()
        fragments[IDX_CURRENTLY_HEARD] = FragmentStations()
        fragments[IDX_TAGS] = FragmentCategories()
        fragments[IDX_COUNTRIES] = FragmentCategories()
        fragments[IDX_LANGUAGES] = FragmentCategories()
        fragments[IDX_SEARCH] = FragmentStations()

        val ctx = context
        val isTv = ctx != null && Utils.isRunningOnTV(ctx)

        for (i in fragments.indices) {
            val bundle = Bundle().apply {
                putString("url", addresses[i])
                if (i == IDX_SEARCH) {
                    putBoolean(FragmentStations.KEY_SEARCH_ENABLED, true)
                } else if (fragments[i] is FragmentStations && isTv) {
                    putBoolean(FragmentStations.KEY_SEARCH_ENABLED, true)
                }
            }
            fragments[i]?.arguments = bundle
        }

        (fragments[IDX_TAGS] as FragmentCategories).apply {
            EnableSingleUseFilter(true)
            SetBaseSearchLink(StationsFilter.SearchStyle.ByTagExact)
        }
        (fragments[IDX_COUNTRIES] as FragmentCategories)
            .SetBaseSearchLink(StationsFilter.SearchStyle.ByCountryCodeExact)
        (fragments[IDX_LANGUAGES] as FragmentCategories)
            .SetBaseSearchLink(StationsFilter.SearchStyle.ByLanguageExact)

        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val enabledTabs = StationsTabConfig.activeTabs(prefs, countryCode != null)
        val tabToSlot = mapOf(
            StationsTab.LOCAL to IDX_LOCAL,
            StationsTab.TOP_CLICK to IDX_TOP_CLICK,
            StationsTab.TOP_VOTE to IDX_TOP_VOTE,
            StationsTab.CHANGED_LATELY to IDX_CHANGED_LATELY,
            StationsTab.CURRENTLY_HEARD to IDX_CURRENTLY_HEARD,
            StationsTab.TAGS to IDX_TAGS,
            StationsTab.COUNTRIES to IDX_COUNTRIES,
            StationsTab.LANGUAGES to IDX_LANGUAGES,
            StationsTab.SEARCH to IDX_SEARCH
        )

        val adapter = ViewPagerAdapter(childFragmentManager)
        val orderedFragments = ArrayList<Fragment>(enabledTabs.size)
        for (tab in enabledTabs) {
            val slot = tabToSlot[tab] ?: continue
            val fragment = fragments[slot] ?: continue
            adapter.addFragment(fragment, tab.titleRes)
            orderedFragments.add(fragment)
        }
        activeFragments = orderedFragments
        localAdapterIndex = enabledTabs.indexOf(StationsTab.LOCAL)
        searchAdapterIndex = enabledTabs.indexOf(StationsTab.SEARCH)

        pager.adapter = adapter
        pager.addOnPageChangeListener(object : androidx.viewpager.widget.ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                if (isAdded) {
                    ViewModelProvider(requireActivity())[SearchViewModel::class.java].selectedTabIndex = position
                }
                if (position != searchAdapterIndex) {
                    previousTabBeforeSearch = -1
                }
                (activity as? ActivityMain)?.updateBackPressedCallbackState()
                syncCurrentTabLoading()
            }
        })
    }

    override fun Search(searchStyle: StationsFilter.SearchStyle, query: String?) {
        Log.d("TABS", "Search = $query searchStyle=$searchStyle")
        val pager = viewPager
        if (pager != null && searchAdapterIndex >= 0) {
            Log.d("TABS", "a Search = $query")
            if (pager.currentItem != searchAdapterIndex) {
                previousTabBeforeSearch = pager.currentItem
            }
            pager.setCurrentItem(searchAdapterIndex, false)
            (activeFragments.getOrNull(searchAdapterIndex) as? IFragmentSearchable)?.Search(searchStyle, query)
            (activity as? ActivityMain)?.updateBackPressedCallbackState()
        } else {
            Log.d("TABS", "b Search = $query")
            queuedSearchQuery = query
            queuedSearchStyle = searchStyle
        }
    }

    fun canNavigateBackFromSearch(): Boolean {
        val pager = viewPager ?: return false
        return searchAdapterIndex >= 0 &&
            pager.currentItem == searchAdapterIndex &&
            previousTabBeforeSearch in activeFragments.indices
    }

    fun navigateBackFromSearch(): Boolean {
        val pager = viewPager ?: return false
        if (searchAdapterIndex >= 0 &&
            pager.currentItem == searchAdapterIndex &&
            previousTabBeforeSearch in activeFragments.indices
        ) {
            val target = previousTabBeforeSearch
            previousTabBeforeSearch = -1
            pager.setCurrentItem(target, true)
            return true
        }
        return false
    }

    override fun Refresh() {
        val pager = viewPager ?: return
        val fragment = activeFragments.getOrNull(pager.currentItem)
        if (fragment is FragmentBase) {
            fragment.DownloadUrl(true)
        }
    }

    /**
     * Get the currently visible fragment for TV remote navigation.
     */
    fun getCurrentFragment(): Fragment? {
        val pager = viewPager ?: return null
        return activeFragments.getOrNull(pager.currentItem)
    }

    fun syncCurrentTabLoading() {
        val loading = (getCurrentFragment() as? FragmentBase)?.isDownloading == true
        LoadingState.setActive(KEY_TAB_DOWNLOAD, loading)
    }

    inner class ViewPagerAdapter(manager: FragmentManager) :
        FragmentPagerAdapter(manager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        private val mFragmentList = ArrayList<Fragment>()
        private val mFragmentTitleList = ArrayList<Int>()

        override fun getItem(position: Int): Fragment = mFragmentList[position]

        override fun getCount(): Int = mFragmentList.size

        fun addFragment(fragment: Fragment, title: Int) {
            mFragmentList.add(fragment)
            mFragmentTitleList.add(title)
        }

        override fun getPageTitle(position: Int): CharSequence =
            resources.getString(mFragmentTitleList[position])
    }

    companion object {
        private const val KEY_TAB_DOWNLOAD = "tabs_current_download"
        private const val IDX_LOCAL = 0
        private const val IDX_TOP_CLICK = 1
        private const val IDX_TOP_VOTE = 2
        private const val IDX_CHANGED_LATELY = 3
        private const val IDX_CURRENTLY_HEARD = 4
        private const val IDX_TAGS = 5
        private const val IDX_COUNTRIES = 6
        private const val IDX_LANGUAGES = 7
        private const val IDX_SEARCH = 8

        @JvmField
        var viewPager: ViewPager? = null
    }
}
