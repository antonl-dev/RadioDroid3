package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.util.Log
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.widget.SearchView
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.navigation.NavigationView
import io.github.antonldev.radiodroid3.FragmentHistory
import io.github.antonldev.radiodroid3.FragmentSettings
import io.github.antonldev.radiodroid3.FragmentStarred
import io.github.antonldev.radiodroid3.FragmentTabs
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.alarm.FragmentAlarm
import kotlin.math.min

/**
 * Handles Android TV D-pad drawer focus navigation.
 */
object TvNavigationHelper {
    private const val TAG = "TvNavigationHelper"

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

    private fun findNavigationRecyclerView(navigationView: NavigationView): RecyclerView? {
        for (i in 0 until navigationView.childCount) {
            val child = navigationView.getChildAt(i)
            if (child is RecyclerView) return child
        }
        return null
    }

    private fun focusLastNavigationItem(navigationView: NavigationView) {
        val rv = findNavigationRecyclerView(navigationView) ?: return
        val adapter = rv.adapter ?: return
        val lastPosition = adapter.itemCount - 1
        if (lastPosition < 0) return
        rv.scrollToPosition(lastPosition)
        rv.post {
            rv.findViewHolderForAdapterPosition(lastPosition)?.itemView?.requestFocus()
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
        val rv = findNavigationRecyclerView(navigationView) ?: return
        val menu = navigationView.menu
        val targetPosition = (0 until menu.size()).firstOrNull { menu.getItem(it).itemId == menuItemId } ?: return

        val adjustedPosition = targetPosition + 1
        val adapterItemCount = rv.adapter?.itemCount ?: 0
        val finalTargetPosition = min(adjustedPosition, adapterItemCount - 1)

        val viewHolder = rv.findViewHolderForAdapterPosition(finalTargetPosition)
        if (viewHolder != null) {
            viewHolder.itemView.requestFocus()
            return
        }
        rv.scrollToPosition(finalTargetPosition)
        rv.post {
            val vh = rv.findViewHolderForAdapterPosition(finalTargetPosition)
                ?: rv.findViewHolderForAdapterPosition(targetPosition)
            vh?.itemView?.requestFocus()
        }
    }
}
