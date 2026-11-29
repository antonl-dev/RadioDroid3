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
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.ItemAdapterStation
import net.programmierecke.radiodroid2.station.StationsFilter

class FragmentHistory : Fragment(), IAdapterRefreshable {

    private var rvStations: RecyclerView? = null
    private var swipeRefreshLayout: SwipeRefreshLayout? = null
    private var refreshJob: Job? = null
    private lateinit var historyManager: HistoryManager

    internal fun onStationClick(theStation: DataRadioStation) {
        val act = activity ?: return
        val radioDroidApp = act.application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, act.supportFragmentManager)

        RefreshListGui()
        rvStations?.smoothScrollToPosition(0)
    }

    override fun RefreshListGui() {
        val recyclerView = rvStations ?: return
        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")

        val adapter = recyclerView.adapter as? ItemAdapterStation
        val stations = historyManager.getList()
        if (BuildConfig.DEBUG) Log.d(TAG, "stations count:${stations.size}")

        adapter?.updateList(null, stations)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val act = requireActivity()
        val radioDroidApp = act.application as RadioDroidApp
        historyManager = radioDroidApp.historyManager

        val adapter = ItemAdapterStation(
            act,
            R.layout.list_item_station,
            StationsFilter.FilterType.LOCAL
        )
        adapter.setStationActionsListener(object : ItemAdapterStation.StationActionsListener {
            override fun onStationClick(station: DataRadioStation, pos: Int) {
                this@FragmentHistory.onStationClick(station)
            }

            override fun onStationSwiped(station: DataRadioStation) {
                val removedIdx = historyManager.remove(station.StationUuid)
                RefreshListGui()

                val recyclerView = rvStations ?: return
                val snackbar = Snackbar.make(
                    recyclerView,
                    R.string.notify_station_removed_from_list,
                    6000
                )
                view?.rootView?.findViewById<View>(R.id.bottom_sheet)?.let { anchor ->
                    snackbar.anchorView = anchor
                }
                snackbar.setAction(R.string.action_station_removed_from_list_undo) {
                    historyManager.restore(station, removedIdx)
                    RefreshListGui()
                }
                snackbar.show()
            }

            override fun onStationMoved(from: Int, to: Int) {
            }

            override fun onStationMoveFinished() {
            }
        })

        val view = inflater.inflate(R.layout.fragment_stations, container, false)

        val llm = LinearLayoutManager(context).apply {
            orientation = LinearLayoutManager.VERTICAL
        }

        val recyclerView = view.findViewById<RecyclerView>(R.id.recyclerViewStations).apply {
            this.adapter = adapter
            layoutManager = llm
            addItemDecoration(DividerItemDecoration(context, llm.orientation))
        }
        rvStations = recyclerView

        adapter.enableItemRemoval(recyclerView)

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
        val listUuids = historyManager.getList().map { it.StationUuid }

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
        for (stationCurrent in historyManager.getList()) {
            val found = listNew.any { it.StationUuid == stationCurrent.StationUuid }
            if (!found) {
                Log.d(TAG, "Remove station: ${stationCurrent.StationUuid} - ${stationCurrent.Name}")
                toRemove.add(stationCurrent.StationUuid)
                stationCurrent.DeletedOnServer = true
            }
        }
        Log.d(TAG, "replace items")
        historyManager.replaceList(listNew)
        Log.d(TAG, "fin save")

        if (toRemove.isNotEmpty()) {
            Toast.makeText(
                context,
                resources.getString(
                    R.string.notify_sync_list_deleted_entries,
                    toRemove.size,
                    historyManager.size()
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
    }

    /**
     * Get the RecyclerView for TV remote navigation.
     */
    fun getRecyclerView(): RecyclerView? = rvStations

    companion object {
        private const val TAG = "FragmentHistory"
    }
}
