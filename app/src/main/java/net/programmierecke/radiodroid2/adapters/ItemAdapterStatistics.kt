package net.programmierecke.radiodroid2.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.data.DataStatistics

class ItemAdapterStatistics(context: Context, private val resourceId: Int) :
    ArrayAdapter<DataStatistics>(context, resourceId) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val aData = getItem(position)

        var v = convertView
        if (v == null) {
            val vi = LayoutInflater.from(context)
            v = vi.inflate(resourceId, parent, false)
        }

        val aTextViewTop = v!!.findViewById<TextView>(R.id.stats_name)
        val aTextViewBottom = v.findViewById<TextView>(R.id.stats_value)
        if (aData != null) {
            aTextViewTop?.text = aData.Name
            aTextViewBottom?.text = aData.Value
        }

        return v
    }
}
