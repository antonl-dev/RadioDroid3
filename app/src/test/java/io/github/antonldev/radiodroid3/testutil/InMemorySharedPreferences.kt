package io.github.antonldev.radiodroid3.testutil

import android.content.SharedPreferences

/** SharedPreferences kept in a map, for unit tests; listeners are not notified. */
class InMemorySharedPreferences : SharedPreferences {
    private val data = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = data.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) { /* No-op */ }
    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) { /* No-op */ }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?) = apply { if (key != null) data[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { /* No-op */ }
        override fun putInt(key: String?, value: Int) = apply { if (key != null) data[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) data[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) data[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) data[key] = value }
        override fun remove(key: String?) = apply { data.remove(key) }
        override fun clear() = apply { data.clear() }
        override fun commit(): Boolean = true
        override fun apply() { /* No-op */ }
    }
}
