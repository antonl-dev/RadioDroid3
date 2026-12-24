package io.github.antonldev.radiodroid3.utils

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reference-counted global loading state keyed by operation ID.
 * Prevents concurrent or cancelled tasks from hiding another task's spinner.
 */
object LoadingState {
    private val activeKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun setActive(key: String, active: Boolean) {
        synchronized(this) {
            val current = activeKeys.value
            val next = if (active) current + key else current - key
            if (next != current) {
                activeKeys.value = next
                _isLoading.value = next.isNotEmpty()
            }
        }
    }
}
