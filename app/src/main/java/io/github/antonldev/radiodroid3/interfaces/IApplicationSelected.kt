package io.github.antonldev.radiodroid3.interfaces

fun interface IApplicationSelected {
    fun onAppSelected(packageName: String, activityName: String)
}
