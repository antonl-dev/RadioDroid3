package net.programmierecke.radiodroid2.data

import android.graphics.drawable.Drawable
import android.text.TextUtils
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
                    e.printStackTrace()
                }
            }
            return list.toTypedArray()
        }
    }
}
