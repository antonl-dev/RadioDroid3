package io.github.antonldev.radiodroid3.data

import android.text.TextUtils
import org.json.JSONException
import org.json.JSONObject

data class DataStatistics(
    @JvmField var Name: String = "",
    @JvmField var Value: String = ""
) {
    companion object {
        @JvmStatic
        fun DecodeJson(result: String?): Array<DataStatistics> {
            val list = ArrayList<DataStatistics>()
            if (result != null && TextUtils.isGraphic(result)) {
                try {
                    val jsonObject = JSONObject(result)
                    val keys = jsonObject.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val aData = DataStatistics(
                            Name = key,
                            Value = jsonObject.getString(key)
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
