package io.github.antonldev.radiodroid3.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/**
 * Tracks whether a collapsible header above a [LazyListState] should be visible:
 * hides on downward scroll and reappears on upward scroll or at the top of the list.
 */
@Composable
fun rememberScrollHeaderVisibility(
    listState: LazyListState,
    thresholdPx: Int = 24
): Boolean {
    var visible by remember(listState) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                if (index == 0 && offset == 0) {
                    visible = true
                } else if (index > prevIndex || (index == prevIndex && offset > prevOffset + thresholdPx)) {
                    visible = false
                } else if (index < prevIndex || (index == prevIndex && offset < prevOffset - thresholdPx)) {
                    visible = true
                }
                prevIndex = index
                prevOffset = offset
            }
    }
    return visible
}

/**
 * Smoothly fades and expands/collapses a header above a scrollable list.
 */
@Composable
fun CollapsibleHeader(
    visible: Boolean,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 260)) +
            expandVertically(animationSpec = tween(durationMillis = 260)),
        exit = fadeOut(animationSpec = tween(durationMillis = 200)) +
            shrinkVertically(animationSpec = tween(durationMillis = 200)),
        content = content
    )
}
