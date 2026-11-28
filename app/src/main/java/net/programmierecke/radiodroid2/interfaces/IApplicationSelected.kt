package net.programmierecke.radiodroid2.interfaces

fun interface IApplicationSelected {
    fun onAppSelected(packageName: String, activityName: String)
}
