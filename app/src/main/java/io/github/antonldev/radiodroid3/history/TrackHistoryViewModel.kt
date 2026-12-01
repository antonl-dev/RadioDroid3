package io.github.antonldev.radiodroid3.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.paging.PagedList
import io.github.antonldev.radiodroid3.RadioDroidApp

class TrackHistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: TrackHistoryRepository =
        (getApplication<Application>() as RadioDroidApp).trackHistoryRepository

    val allHistoryPaged: LiveData<PagedList<TrackHistoryEntry>>
        get() = repository.allHistoryPaged
}
