package net.programmierecke.radiodroid2

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.programmierecke.radiodroid2.adapters.ItemAdapterStatistics
import net.programmierecke.radiodroid2.data.DataStatistics
import net.programmierecke.radiodroid2.interfaces.IFragmentRefreshable

class FragmentServerInfo : Fragment(), IFragmentRefreshable {
    private var itemAdapterStatistics: ItemAdapterStatistics? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.layout_statistics, container, false)

        val adapter = itemAdapterStatistics ?: ItemAdapterStatistics(
            requireActivity(),
            R.layout.list_item_statistic
        ).also { itemAdapterStatistics = it }

        val lv = view.findViewById<ListView>(R.id.listViewStatistics)
        lv.adapter = adapter

        Download(false)

        return view
    }

    internal fun Download(forceUpdate: Boolean) {
        val ctx = context ?: return
        val act = activity ?: return
        LocalBroadcastManager.getInstance(ctx).sendBroadcast(Intent(ActivityMain.ACTION_SHOW_LOADING))

        val radioDroidApp = act.application as RadioDroidApp
        val httpClient = radioDroidApp.httpClient

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Utils.downloadFeedRelative(httpClient, act, "json/stats", forceUpdate, null)
            }

            context?.let { currentCtx ->
                LocalBroadcastManager.getInstance(currentCtx)
                    .sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))
            }

            if (result != null) {
                val adapter = itemAdapterStatistics
                if (adapter != null) {
                    adapter.clear()
                    val items = DataStatistics.DecodeJson(result)
                    for (item in items) {
                        adapter.add(item)
                    }
                }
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

    override fun Refresh() {
        Download(true)
    }
}
