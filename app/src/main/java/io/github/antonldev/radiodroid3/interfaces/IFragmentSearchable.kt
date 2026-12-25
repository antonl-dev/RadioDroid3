package io.github.antonldev.radiodroid3.interfaces

import io.github.antonldev.radiodroid3.station.StationsFilter

fun interface IFragmentSearchable {
    fun search(searchStyle: StationsFilter.SearchStyle, query: String?)
}
