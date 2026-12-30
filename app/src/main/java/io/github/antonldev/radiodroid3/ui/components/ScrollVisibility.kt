package io.github.antonldev.radiodroid3.ui.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import io.github.antonldev.radiodroid3.Utils

/**
 * Tracks whether a collapsible header above a [LazyListState] should be visible:
 * hides on downward scroll and reappears on upward scroll or at the top of the list.
 */
@Composable
fun rememberScrollHeaderVisibility(
    listState: LazyListState,
    thresholdPx: Int = 24
): Boolean {
    DismissFocusOnScrollEffect(key = listState, isScrollingProvider = { listState.isScrollInProgress })
    return rememberScrollHeaderVisibility(
        key = listState,
        thresholdPx = thresholdPx,
        positionProvider = { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
    )
}

@Composable
fun rememberScrollHeaderVisibility(
    gridState: LazyGridState,
    thresholdPx: Int = 24
): Boolean {
    DismissFocusOnScrollEffect(key = gridState, isScrollingProvider = { gridState.isScrollInProgress })
    return rememberScrollHeaderVisibility(
        key = gridState,
        thresholdPx = thresholdPx,
        positionProvider = { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
    )
}

@Composable
private fun DismissFocusOnScrollEffect(
    key: Any,
    isScrollingProvider: () -> Boolean
) {
    val context = LocalContext.current
    val isTv = remember(context) { Utils.isRunningOnTV(context) }
    if (isTv) return

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottom by rememberUpdatedState(WindowInsets.ime.getBottom(density))
    LaunchedEffect(key) {
        snapshotFlow(isScrollingProvider)
            .collect { scrolling ->
                if (scrolling && imeBottom > 0) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }
    }
}

@Composable
private fun rememberScrollHeaderVisibility(
    key: Any,
    thresholdPx: Int,
    positionProvider: () -> Pair<Int, Int>
): Boolean {
    val context = LocalContext.current
    if (remember(context) { Utils.isRunningOnTV(context) }) return true

    var visible by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) {
        var (prevIndex, prevOffset) = positionProvider()
        snapshotFlow(positionProvider)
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
 * Keeps a search bar pinned in portrait, and in landscape keeps it visible only while
 * scrolling up/at top, while the software keyboard is open, or while [extraPin] is true.
 * Clears any lingering text-field focus when collapsing.
 */
@Composable
fun rememberLandscapeSearchBarVisible(
    scrollVisible: Boolean,
    extraPin: Boolean = false
): Boolean {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (!isLandscape) return true
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val visible = scrollVisible || imeVisible || extraPin
    val focusManager = LocalFocusManager.current
    LaunchedEffect(visible) {
        if (!visible) {
            focusManager.clearFocus()
        }
    }
    return visible
}

/**
 * Clears focus and hides the soft keyboard when touching anywhere inside this modifier's bounds
 * without consuming child tap/scroll events.
 */
fun Modifier.dismissFocusOnTapOutside(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottom by rememberUpdatedState(WindowInsets.ime.getBottom(density))
    pointerInput(focusManager, keyboardController) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (imeBottom > 0) {
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        }
    }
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

/**
 * Uses [PullToRefreshBox] on touch devices and a plain [Box] on Android TV so D-pad Up
 * overscroll never pulls down the refresh spinner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvAwarePullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    if (remember(context) { Utils.isRunningOnTV(context) }) {
        Box(modifier = modifier, content = content)
    } else {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier,
            content = content
        )
    }
}
