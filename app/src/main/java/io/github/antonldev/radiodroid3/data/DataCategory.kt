package io.github.antonldev.radiodroid3.data

import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.Log
import org.json.JSONArray
import org.json.JSONException

data class DataCategory(
    @JvmField var Name: String = "",
    @JvmField var UsedCount: Int = 0,
    @JvmField var Label: String? = null,
    @JvmField var Icon: Drawable? = null
) : Comparable<DataCategory> {

    fun getSortField(): String {
        return Label ?: Name
    }

    override fun compareTo(other: DataCategory): Int {
        return getSortField().compareTo(other.getSortField(), ignoreCase = true)
    }

    companion object {
        private const val TAG = "DataCategory"

        @JvmStatic
        fun DecodeJson(result: String?): Array<DataCategory> {
            val list = ArrayList<DataCategory>()
            if (result != null && TextUtils.isGraphic(result)) {
                try {
                    val jsonArray = JSONArray(result)
                    for (i in 0 until jsonArray.length()) {
                        val anObject = jsonArray.getJSONObject(i)
                        val aData = DataCategory(
                            Name = anObject.getString("name"),
                            UsedCount = anObject.getInt("stationcount")
                        )
                        list.add(aData)
                    }
                } catch (e: JSONException) {
                    Log.e(TAG, "Failed to decode category JSON", e)
                }
            }
            return list.toTypedArray()
        }
    }
}
