package net.programmierecke.radiodroid2.proxy

import android.content.SharedPreferences
import com.google.gson.Gson
import java.net.Proxy

class ProxySettings {
    @JvmField var host: String? = null
    @JvmField var port: Int = 0
    @JvmField var login: String? = null
    @JvmField var password: String? = null
    @JvmField var type: Proxy.Type? = null

    fun toPreferences(sharedPrefEditor: SharedPreferences.Editor) {
        val gson = Gson()
        val jsonStr = gson.toJson(this)
        sharedPrefEditor.putString(PREFERENCES_KEY, jsonStr)
    }

    companion object {
        private const val PREFERENCES_KEY = "proxySettings"

        @JvmStatic
        fun fromPreferences(sharedPref: SharedPreferences): ProxySettings? {
            val gson = Gson()
            val jsonStr = sharedPref.getString(PREFERENCES_KEY, "")
            return gson.fromJson(jsonStr, ProxySettings::class.java)
        }
    }
}
