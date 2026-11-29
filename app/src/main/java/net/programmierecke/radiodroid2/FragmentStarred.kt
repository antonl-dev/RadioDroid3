package net.programmierecke.radiodroid2

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.ItemAdapterIconOnlyStation
import net.programmierecke.radiodroid2.station.ItemAdapterStation
import net.programmierecke.radiodroid2.station.StationActions
import net.programmierecke.radiodroid2.station.StationsFilter
import java.util.Observable
import java.util.Observer

@Suppress("DEPRECATION")
class FragmentStarred : Fragment(), IAdapterRefreshable, Observer {

    private var rvStations: RecyclerView? = null
    private var swipeRefreshLayout: SwipeRefreshLayout? = null
    private var refreshJob: Job? = null
    private lateinit var favouriteManager: FavouriteManager

    internal fun onStationClick(theStation: DataRadioStation) {
        val act = activity ?: return
        val radioDroidApp = act.application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, act.supportFragmentManager)
    }

    override fun RefreshListGui() {
        val recyclerView = rvStations ?: return
        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")

        val adapter = recyclerView.adapter as? ItemAdapterStation
        val stations = favouriteManager.getList()
        if (BuildConfig.DEBUG) Log.d(TAG, "stations count:${stations.size}")

        adapter?.updateList(this, stations)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val act = requireActivity()
        val radioDroidApp = act.application as RadioDroidApp
        favouriteManager = radioDroidApp.favouriteManager
        favouriteManager.addObserver(this)

        val view = inflater.inflate(R.layout.fragment_stations, container, false)
        val recyclerView = view.findViewById<RecyclerView>(R.id.recyclerViewStations)
        rvStations = recyclerView

        val ctx = requireContext()
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        val adapter: ItemAdapterStation = if (
            sharedPref.getBoolean("load_icons", false) &&
            sharedPref.getBoolean("icons_only_favorites_style", true)
        ) {
            val iconOnlyAdapter = ItemAdapterIconOnlyStation(
                act,
                R.layout.list_item_icon_only_station,
                StationsFilter.FilterType.LOCAL
            )
            val displayMetrics = ctx.resources.displayMetrics
            val itemWidth = ctx.resources.getDimension(R.dimen.regular_style_icon_container_width).toInt()
            val noOfColumns = (displayMetrics.widthPixels / itemWidth).coerceAtLeast(1)
            val glm = GridLayoutManager(ctx, noOfColumns)
            recyclerView.adapter = iconOnlyAdapter
            recyclerView.layoutManager = glm
            iconOnlyAdapter.enableItemMove(recyclerView)
            iconOnlyAdapter
        } else {
            val stationAdapter = ItemAdapterStation(
                act,
                R.layout.list_item_station,
                StationsFilter.FilterType.LOCAL
            )
            val llm = LinearLayoutManager(ctx).apply {
                orientation = RecyclerView.VERTICAL
            }
            recyclerView.adapter = stationAdapter
            recyclerView.layoutManager = llm
            recyclerView.addItemDecoration(DividerItemDecoration(recyclerView.context, llm.orientation))
            stationAdapter.enableItemMoveAndRemoval(recyclerView)
            stationAdapter
        }

        adapter.setStationActionsListener(object : ItemAdapterStation.StationActionsListener {
            override fun onStationClick(station: DataRadioStation, pos: Int) {
                this@FragmentStarred.onStationClick(station)
            }

            override fun onStationSwiped(station: DataRadioStation) {
                StationActions.removeFromFavourites(requireContext(), getView(), station)
            }

            override fun onStationMoved(from: Int, to: Int) {
                favouriteManager.moveWithoutNotify(from, to)
            }

            override fun onStationMoveFinished() {
                // We don't want to update RecyclerView during its layout process
                requireView().post {
                    favouriteManager.Save()
                    favouriteManager.notifyObservers()
                }
            }
        })

        swipeRefreshLayout = view.findViewById<SwipeRefreshLayout>(R.id.swiperefresh)?.apply {
            setOnRefreshListener {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "onRefresh called from SwipeRefreshLayout")
                }
                RefreshDownloadList()
            }
        }

        RefreshListGui()

        return view
    }

    internal fun RefreshDownloadList() {
        refreshJob?.cancel()

        val act = activity ?: return
        val radioDroidApp = act.application as RadioDroidApp
        val httpClient = radioDroidApp.httpClient
        val listUuids = favouriteManager.getList().map { it.StationUuid }

        Log.d(TAG, "Search for items: ${listUuids.size}")

        refreshJob = lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Utils.getStationsByUuid(httpClient, act, listUuids)
            }

            DownloadFinished()
            context?.let { ctx ->
                LocalBroadcastManager.getInstance(ctx)
                    .sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))
            }
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Download relativeUrl finished")
            }
            if (result != null) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Download relativeUrl OK")
                }
                Log.d(TAG, "Found items: ${result.size}")
                SyncList(result)
                RefreshListGui()
            } else {
                try {
                    Toast.makeText(
                        context,
                        resources.getText(R.string.error_list_update),
                        Toast.LENGTH_SHORT
                    ).show()
                } catch (e: Exception) {
                    Log.e("ERR", e.toString())
                }
            }
        }
    }

    private fun SyncList(listNew: List<DataRadioStation>) {
        val toRemove = ArrayList<String>()
        for (stationCurrent in favouriteManager.getList()) {
            val found = listNew.any { it.StationUuid == stationCurrent.StationUuid }
            if (!found) {
                Log.d(TAG, "Remove station: ${stationCurrent.StationUuid} - ${stationCurrent.Name}")
                toRemove.add(stationCurrent.StationUuid)
                stationCurrent.DeletedOnServer = true
            }
        }
        Log.d(TAG, "replace items")
        favouriteManager.replaceList(listNew)
        Log.d(TAG, "fin save")

        if (toRemove.isNotEmpty()) {
            Toast.makeText(
                context,
                resources.getString(
                    R.string.notify_sync_list_deleted_entries,
                    toRemove.size,
                    favouriteManager.size()
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    protected fun DownloadFinished() {
        swipeRefreshLayout?.isRefreshing = false
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        super.onDestroyView()

        rvStations?.adapter = null
        rvStations = null

        val radioDroidApp = requireActivity().application as RadioDroidApp
        favouriteManager = radioDroidApp.favouriteManager
        favouriteManager.deleteObserver(this)
    }

    override fun update(o: Observable?, arg: Any?) {
        RefreshListGui()
    }

    /**
     * Get the RecyclerView for TV remote navigation.
     */
    fun getRecyclerView(): RecyclerView? = rvStations

    companion object {
        private const val TAG = "FragmentStarred"
    }
}
