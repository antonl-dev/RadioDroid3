package io.github.antonldev.radiodroid3

import android.util.Log
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.FragmentManager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.navigation.NavigationView
import io.github.antonldev.radiodroid3.utils.TvNavigationHelper

/**
 * Navigation drawer, player bottom-sheet, and predictive-back callback builders
 * extracted from [ActivityMain].
 */
internal object MainPlayerSheetHelper {

    private const val TAG = "MainPlayerSheetHelper"

    data class PlayerSheetHost(
        val fragmentManager: FragmentManager,
        val smallPlayerProvider: () -> FragmentPlayerSmall,
        val fullPlayerProvider: () -> FragmentPlayerFull,
        val onStateChanged: () -> Unit
    )

    fun createDrawerListener(
        activity: ActivityMain,
        fragmentManager: FragmentManager,
        navigationView: NavigationView
    ): DrawerLayout.DrawerListener = object : DrawerLayout.DrawerListener {
        override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
            // No-op
        }

        override fun onDrawerOpened(drawerView: View) {
            try {
                val currentFragment = fragmentManager.fragments.lastOrNull()
                if (currentFragment is FragmentSettings) {
                    TvNavigationHelper.selectCurrentDrawerItemForSettings(
                        activity,
                        navigationView,
                        null
                    )
                } else {
                    TvNavigationHelper.selectCurrentDrawerItem(
                        activity,
                        fragmentManager,
                        navigationView,
                        null
                    )
                }
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Error in drawer auto-selection", e)
            }
        }

        override fun onDrawerClosed(drawerView: View) {
            // No-op
        }

        override fun onDrawerStateChanged(newState: Int) {
            // No-op
        }
    }

    fun setupAppBarAndBottomSheet(
        appBarLayout: AppBarLayout,
        bottomSheetView: View,
        host: PlayerSheetHost
    ): BottomSheetBehavior<View> {
        lateinit var bottomSheetBehavior: BottomSheetBehavior<View>

        // Disable ability of ToolBar to follow bottom sheet because it doesn't work well with
        // our custom RecyclerAwareNestedScrollView
        val coordinatorLayoutParams = appBarLayout.layoutParams as CoordinatorLayout.LayoutParams
        coordinatorLayoutParams.behavior = object : AppBarLayout.Behavior() {
            override fun onStartNestedScroll(
                parent: CoordinatorLayout,
                child: AppBarLayout,
                directTargetChild: View,
                target: View,
                nestedScrollAxes: Int,
                type: Int
            ): Boolean = bottomSheetBehavior.state == BottomSheetBehavior.STATE_COLLAPSED
        }

        var statusBarTopInset = 0
        ViewCompat.setOnApplyWindowInsetsListener(bottomSheetView) { v, insets ->
            statusBarTopInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val topPad = if (bottomSheetBehavior.state == BottomSheetBehavior.STATE_EXPANDED) {
                statusBarTopInset
            } else {
                0
            }
            v.setPadding(v.paddingLeft, topPad, v.paddingRight, v.paddingBottom)
            insets
        }

        bottomSheetBehavior = BottomSheetBehavior.from(bottomSheetView)
        bottomSheetBehavior.addBottomSheetCallback(
            createBottomSheetCallback(
                bottomSheetBehavior = bottomSheetBehavior,
                host = host,
                statusBarTopInsetProvider = { statusBarTopInset }
            )
        )
        return bottomSheetBehavior
    }

    private fun createBottomSheetCallback(
        bottomSheetBehavior: BottomSheetBehavior<View>,
        host: PlayerSheetHost,
        statusBarTopInsetProvider: () -> Int
    ): BottomSheetBehavior.BottomSheetCallback = object : BottomSheetBehavior.BottomSheetCallback() {
        private var oldState = BottomSheetBehavior.STATE_COLLAPSED

        override fun onStateChanged(bottomSheet: View, newState: Int) {
            val smallPlayer = host.smallPlayerProvider()
            val fullPlayer = host.fullPlayerProvider()
            val fragmentManager = host.fragmentManager

            // Prevent bottom sheet from minimizing if its content isn't scrolled to the top.
            if (newState == BottomSheetBehavior.STATE_DRAGGING &&
                oldState == BottomSheetBehavior.STATE_EXPANDED &&
                fullPlayer.isScrolled
            ) {
                bottomSheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED
                return
            }

            if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                if (smallPlayer.context == null) return
                bottomSheet.setPadding(
                    bottomSheet.paddingLeft,
                    statusBarTopInsetProvider(),
                    bottomSheet.paddingRight,
                    bottomSheet.paddingBottom
                )
                smallPlayer.setRole(FragmentPlayerSmall.Role.HEADER)
                fragmentManager.findFragmentById(R.id.containerView)?.let { containerFragment ->
                    fragmentManager.beginTransaction().hide(containerFragment).commitAllowingStateLoss()
                }
            } else if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                bottomSheet.setPadding(
                    bottomSheet.paddingLeft,
                    0,
                    bottomSheet.paddingRight,
                    bottomSheet.paddingBottom
                )
                smallPlayer.setRole(FragmentPlayerSmall.Role.PLAYER)
                fullPlayer.resetScroll()
                fragmentManager.beginTransaction().hide(fullPlayer).commitAllowingStateLoss()
            }

            if (oldState == BottomSheetBehavior.STATE_EXPANDED && newState != BottomSheetBehavior.STATE_EXPANDED) {
                fragmentManager.findFragmentById(R.id.containerView)?.let { containerFragment ->
                    fragmentManager.beginTransaction().show(containerFragment).commitAllowingStateLoss()
                }
            }

            if (oldState == BottomSheetBehavior.STATE_COLLAPSED && newState != oldState) {
                fullPlayer.init()
                fragmentManager.beginTransaction().show(fullPlayer).commitAllowingStateLoss()
            }

            oldState = newState
            host.onStateChanged()
        }

        override fun onSlide(bottomSheet: View, slideOffset: Float) {
            val statusBarTopInset = statusBarTopInsetProvider()
            if (statusBarTopInset > 0) {
                val topPad = (statusBarTopInset - bottomSheet.top).coerceIn(0, statusBarTopInset)
                if (bottomSheet.paddingTop != topPad) {
                    bottomSheet.setPadding(
                        bottomSheet.paddingLeft,
                        topPad,
                        bottomSheet.paddingRight,
                        bottomSheet.paddingBottom
                    )
                }
            }
        }
    }

    fun createBackPressedCallback(
        activity: ActivityMain,
        fragmentManager: FragmentManager,
        playerBottomSheetProvider: () -> BottomSheetBehavior<View>,
        onStateChanged: () -> Unit
    ): OnBackPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            val sheet = playerBottomSheetProvider()
            if (sheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                sheet.startBackProgress(backEvent)
            }
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            val sheet = playerBottomSheetProvider()
            if (sheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                sheet.updateBackProgress(backEvent)
            }
        }

        override fun handleOnBackCancelled() {
            val sheet = playerBottomSheetProvider()
            if (sheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                sheet.cancelBackProgress()
            }
        }

        override fun handleOnBackPressed() {
            val sheet = playerBottomSheetProvider()
            when {
                sheet.state == BottomSheetBehavior.STATE_EXPANDED -> {
                    sheet.handleBackInvoked()
                }
                (fragmentManager.findFragmentById(R.id.containerView) as? FragmentTabs)
                    ?.navigateBackFromSearch() == true -> {
                    onStateChanged()
                }
                fragmentManager.backStackEntryCount > 0 -> {
                    isEnabled = false
                    activity.onBackPressedDispatcher.onBackPressed()
                    activity.invalidateOptionsMenu()
                    onStateChanged()
                }
                else -> {
                    isEnabled = false
                    activity.onBackPressedDispatcher.onBackPressed()
                }
            }
        }
    }
}
