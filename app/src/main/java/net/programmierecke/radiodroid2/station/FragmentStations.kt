package net.programmierecke.radiodroid2.station

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.button.MaterialButton
import net.programmierecke.radiodroid2.ActivityMain
import net.programmierecke.radiodroid2.BuildConfig
import net.programmierecke.radiodroid2.FragmentBase
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.StationSaveManager
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.interfaces.IFragmentSearchable
import net.programmierecke.radiodroid2.utils.CustomFilter

class FragmentStations : FragmentBase(), IFragmentSearchable {
    private var rvStations: RecyclerView? = null
    private var layoutError: ViewGroup? = null
    private var btnRetry: MaterialButton? = null
    private var swipeRefreshLayout: SwipeRefreshLayout? = null

    private var sharedPref: SharedPreferences? = null

    private var searchEnabled = false

    private var stationsFilter: StationsFilter? = null
    private var lastSearchStyle = StationsFilter.SearchStyle.ByName
    private var lastQuery: String? = ""
    private lateinit var queue: StationSaveManager

    fun onStationClick(theStation: DataRadioStation, @Suppress("UNUSED_PARAMETER") pos: Int) {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, requireActivity().supportFragmentManager)
    }

    override fun RefreshListGui() {
        val rv = rvStations ?: return
        if (!hasUrl()) {
            return
        }

        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")

        val ctx = context ?: return
        if (sharedPref == null) {
            sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        }

        val showBroken = sharedPref?.getBoolean("show_broken", false) ?: false

        val filteredStationsList = ArrayList<DataRadioStation>()
        val radioStations = DataRadioStation.DecodeJson(getUrlResult())
        queue.clear()
        queue.addAll(radioStations)

        if (BuildConfig.DEBUG) Log.d(TAG, "station count:${radioStations.size}")

        for (station in radioStations) {
            if (showBroken || station.Working) {
                filteredStationsList.add(station)
            }
        }

        val adapter = rv.adapter as? ItemAdapterStation
        if (adapter != null) {
            adapter.updateList(null, filteredStationsList)
            if (searchEnabled) {
                stationsFilter?.filter("")
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        Log.d("STATIONS", "onCreateView()")
        queue = StationSaveManager(requireContext())
        arguments?.let { bundle ->
            searchEnabled = bundle.getBoolean(KEY_SEARCH_ENABLED, false)
        }

        // Inflate the layout for this fragment
        val view = inflater.inflate(R.layout.fragment_stations_remote, container, false)
        val rv = view.findViewById<RecyclerView>(R.id.recyclerViewStations).also { rvStations = it }
        layoutError = view.findViewById(R.id.layoutError)
        btnRetry = view.findViewById(R.id.btnRefresh)

        val adapter = ItemAdapterStation(requireActivity(), R.layout.list_item_station, StationsFilter.FilterType.GLOBAL)
        adapter.setStationActionsListener(object : ItemAdapterStation.StationActionsListener {
            override fun onStationClick(station: DataRadioStation, pos: Int) {
                this@FragmentStations.onStationClick(station, pos)
            }

            override fun onStationSwiped(station: DataRadioStation) {}
            override fun onStationMoved(from: Int, to: Int) {}
            override fun onStationMoveFinished() {}
        })

        if (searchEnabled) {
            val filter = adapter.getFilter()
            stationsFilter = filter

            filter.setDelayer(object : CustomFilter.Delayer {
                private var previousLength = 0

                override fun getPostingDelay(constraint: CharSequence?): Long {
                    if (constraint == null) {
                        return 0
                    }

                    var delay = 0L
                    if (constraint.length < previousLength) {
                        delay = 500L
                    }
                    previousLength = constraint.length

                    return delay
                }
            })

            adapter.setFilterListener { searchStatus ->
                layoutError?.visibility =
                    if (searchStatus == StationsFilter.SearchStatus.ERROR) View.VISIBLE else View.GONE
                context?.let {
                    LocalBroadcastManager.getInstance(it).sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))
                }
                swipeRefreshLayout?.isRefreshing = false
            }

            btnRetry?.setOnClickListener { Search(lastSearchStyle, lastQuery) }
        }

        val llm = LinearLayoutManager(context).apply {
            orientation = LinearLayoutManager.VERTICAL
        }

        rv.layoutManager = llm
        rv.adapter = adapter

        val dividerItemDecoration = DividerItemDecoration(rv.context, llm.orientation)
        rv.addItemDecoration(dividerItemDecoration)

        swipeRefreshLayout = view.findViewById(R.id.swiperefresh)
        swipeRefreshLayout?.setOnRefreshListener {
            if (hasUrl()) {
                DownloadUrl(true, false)
            } else if (searchEnabled) {
                // force refresh
                stationsFilter?.clearList()
                Search(lastSearchStyle, lastQuery)
            }
        }

        RefreshListGui()

        if (stationsFilter != null) {
            Log.d("STATIONS", "do queued search for: $lastQuery style=$lastSearchStyle")
            stationsFilter?.clearList()
            Search(lastSearchStyle, lastQuery)
        }

        // Auto-focus search field on Android TV devices will be handled in onResume()
        return view
    }

    override fun onResume() {
        super.onResume()

        val ctx = context
        val isTv = ctx != null && Utils.isRunningOnTV(ctx)
        Log.d("STATIONS", "onResume: searchEnabled=$searchEnabled, isTV=$isTv, context=${ctx != null}")

        // Auto-focus search field on Android TV devices
        if (searchEnabled && isTv) {
            Log.d("STATIONS", "onResume: TV detected, will attempt to auto-focus search after delay")
            // Use a longer delay to ensure the activity and search view are fully ready
            Handler(Looper.getMainLooper()).postDelayed({
                val act = activity
                Log.d("STATIONS", "Delayed runnable executing for TV auto-focus, activity=$act, isAdded=$isAdded")
                if (act is ActivityMain && isAdded) {
                    Log.d("STATIONS", "Calling focusSearchView on ActivityMain")
                    act.focusSearchView()
                } else {
                    Log.d("STATIONS", "Cannot call focusSearchView - activity not ready or fragment not added")
                }
            }, 500)
        } else {
            Log.d("STATIONS", "NOT attempting TV auto-focus: searchEnabled=$searchEnabled, isTV=$isTv")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        rvStations?.adapter = null
    }

    override fun Search(searchStyle: StationsFilter.SearchStyle, query: String?) {
        Log.d("STATIONS", "query = $query searchStyle=$searchStyle")
        lastQuery = query
        lastSearchStyle = searchStyle

        if (rvStations != null && searchEnabled) {
            Log.d("STATIONS", "query a = $query")
            if (!query.isNullOrEmpty()) {
                context?.let {
                    LocalBroadcastManager.getInstance(it).sendBroadcast(Intent(ActivityMain.ACTION_SHOW_LOADING))
                }
            }

            stationsFilter?.setSearchStyle(searchStyle)
            stationsFilter?.filter(query)
        } else {
            Log.d("STATIONS", "query b = $query $searchEnabled ")
        }
    }

    override fun DownloadFinished() {
        swipeRefreshLayout?.isRefreshing = false
    }

    /**
     * Get the RecyclerView for TV remote navigation
     * @return the RecyclerView containing the stations list
     */
    fun getRecyclerView(): RecyclerView? = rvStations

    companion object {
        private const val TAG = "FragmentStations"
        const val KEY_SEARCH_ENABLED = "SEARCH_ENABLED"
    }
}
