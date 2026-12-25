package io.github.antonldev.radiodroid3.data

import android.text.TextUtils
import android.util.Log
import org.json.JSONException
import org.json.JSONObject

data class DataStatistics(
    @JvmField var name: String = "",
    @JvmField var value: String = ""
) {
    companion object {
        private const val TAG = "DataStatistics"

        @JvmStatic
        fun decodeJson(result: String?): Array<DataStatistics> {
            val list = ArrayList<DataStatistics>()
            if (result != null && TextUtils.isGraphic(result)) {
                try {
                    val jsonObject = JSONObject(result)
                    val keys = jsonObject.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val aData = DataStatistics(
                            name = key,
                            value = jsonObject.getString(key)
                        )
                        list.add(aData)
                    }
                } catch (e: JSONException) {
                    Log.e(TAG, "Failed to decode statistics JSON", e)
                }
            }
            return list.toTypedArray()
        }
    }
}
