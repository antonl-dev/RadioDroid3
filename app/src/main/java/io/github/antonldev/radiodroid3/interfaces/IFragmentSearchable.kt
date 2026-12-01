package io.github.antonldev.radiodroid3.interfaces

import io.github.antonldev.radiodroid3.station.StationsFilter

fun interface IFragmentSearchable {
    fun Search(searchStyle: StationsFilter.SearchStyle, query: String?)
}
