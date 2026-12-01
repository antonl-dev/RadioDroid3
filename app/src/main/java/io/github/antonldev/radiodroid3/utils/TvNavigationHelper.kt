package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.util.Log
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.widget.SearchView
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.navigation.NavigationView
import io.github.antonldev.radiodroid3.FragmentHistory
import io.github.antonldev.radiodroid3.FragmentSettings
import io.github.antonldev.radiodroid3.FragmentStarred
import io.github.antonldev.radiodroid3.FragmentTabs
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.alarm.FragmentAlarm
import io.github.antonldev.radiodroid3.station.FragmentStations
import kotlin.math.min

/**
 * Handles Android TV D-pad drawer focus and channel up/down list navigation.
 */
object TvNavigationHelper {
    private const val TAG = "TvNavigationHelper"

    fun navigateInCurrentList(fragmentManager: FragmentManager, direction: Int): Boolean {
        return when (val currentFragment = fragmentManager.fragments.lastOrNull()) {
            is FragmentStarred -> navigateInRecyclerView(currentFragment.getRecyclerView(), direction)
            is FragmentHistory -> navigateInRecyclerView(currentFragment.getRecyclerView(), direction)
            is FragmentTabs -> {
                val activeTabFragment = currentFragment.getCurrentFragment()
                if (activeTabFragment is FragmentStations) {
                    navigateInRecyclerView(activeTabFragment.getRecyclerView(), direction)
                } else {
                    false
                }
            }
            is FragmentStations -> navigateInRecyclerView(currentFragment.getRecyclerView(), direction)
            else -> false
        }
    }

    fun selectCurrentDrawerItemForSettings(
        context: Context,
        navigationView: NavigationView,
        searchView: SearchView?
    ) {
        hideKeyboard(context, searchView)
        try {
            val menu = navigationView.menu
            for (i in 0 until menu.size()) {
                menu.getItem(i)?.isChecked = false
            }
            menu.findItem(R.id.nav_item_settings)?.isChecked = true
            focusLastNavigationItem(navigationView)
        } catch (e: Exception) {
            Log.e(TAG, "Error focusing settings in drawer", e)
        }
    }

    fun selectCurrentDrawerItem(
        context: Context,
        fragmentManager: FragmentManager,
        navigationView: NavigationView,
        searchView: SearchView?
    ) {
        hideKeyboard(context, searchView)
        val currentMenuItemId = getCurrentFragmentMenuItemId(fragmentManager)
        val menu = navigationView.menu
        for (i in 0 until menu.size()) {
            menu.getItem(i)?.isChecked = false
        }
        menu.findItem(currentMenuItemId)?.isChecked = true
        focusNavigationMenuItemByFragment(navigationView, currentMenuItemId)
    }

    private fun hideKeyboard(context: Context, searchView: SearchView?) {
        searchView?.let { sv ->
            sv.clearFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(sv.windowToken, 0)
        }
    }

    private fun focusLastNavigationItem(navigationView: NavigationView) {
        for (i in 0 until navigationView.childCount) {
            val child = navigationView.getChildAt(i)
            if (child is RecyclerView) {
                val adapter = child.adapter
                if (adapter != null) {
                    val lastPosition = adapter.itemCount - 1
                    if (lastPosition >= 0) {
                        child.scrollToPosition(lastPosition)
                        child.post {
                            child.findViewHolderForAdapterPosition(lastPosition)?.itemView?.requestFocus()
                        }
                    }
                }
                break
            }
        }
    }

    private fun getCurrentFragmentMenuItemId(fragmentManager: FragmentManager): Int {
        return try {
            val fragments = fragmentManager.fragments
            if (fragments.isEmpty()) {
                return R.id.nav_item_stations
            }
            when (fragments.lastOrNull()) {
                is FragmentStarred -> R.id.nav_item_starred
                is FragmentHistory -> R.id.nav_item_history
                is FragmentAlarm -> R.id.nav_item_alarm
                is FragmentSettings -> R.id.nav_item_settings
                is FragmentTabs -> R.id.nav_item_stations
                else -> R.id.nav_item_stations
            }
        } catch (_: Exception) {
            R.id.nav_item_stations
        }
    }

    private fun focusNavigationMenuItemByFragment(navigationView: NavigationView, menuItemId: Int) {
        for (i in 0 until navigationView.childCount) {
            val child = navigationView.getChildAt(i)
            if (child is RecyclerView) {
                val menu = navigationView.menu
                var targetPosition = -1
                for (j in 0 until menu.size()) {
                    if (menu.getItem(j).itemId == menuItemId) {
                        targetPosition = j
                        break
                    }
                }

                if (targetPosition >= 0) {
                    val adjustedPosition = targetPosition + 1
                    val adapterItemCount = child.adapter?.itemCount ?: 0
                    val finalTargetPosition = min(adjustedPosition, adapterItemCount - 1)
                    val originalTargetPosition = targetPosition

                    val viewHolder = child.findViewHolderForAdapterPosition(finalTargetPosition)
                    if (viewHolder != null) {
                        viewHolder.itemView.requestFocus()
                    } else {
                        child.scrollToPosition(finalTargetPosition)
                        child.post {
                            val vh = child.findViewHolderForAdapterPosition(finalTargetPosition)
                            if (vh != null) {
                                vh.itemView.requestFocus()
                            } else {
                                child.findViewHolderForAdapterPosition(originalTargetPosition)?.itemView?.requestFocus()
                            }
                        }
                    }
                }
                break
            }
        }
    }

    private fun navigateInRecyclerView(recyclerView: RecyclerView?, direction: Int): Boolean {
        val adapter = recyclerView?.adapter ?: return false
        val layoutManager = recyclerView.layoutManager ?: return false

        val focusedView = recyclerView.focusedChild
        val currentPosition = if (focusedView != null) {
            recyclerView.getChildAdapterPosition(focusedView)
        } else {
            when (layoutManager) {
                is LinearLayoutManager -> layoutManager.findFirstVisibleItemPosition()
                is GridLayoutManager -> layoutManager.findFirstVisibleItemPosition()
                else -> 0
            }
        }

        val itemCount = adapter.itemCount
        val newPosition = (currentPosition + direction).coerceIn(0, (itemCount - 1).coerceAtLeast(0))

        if (newPosition != currentPosition && newPosition in 0 until itemCount) {
            recyclerView.scrollToPosition(newPosition)
            recyclerView.post {
                recyclerView.findViewHolderForAdapterPosition(newPosition)?.itemView?.requestFocus()
            }
            return true
        }

        return false
    }
}
