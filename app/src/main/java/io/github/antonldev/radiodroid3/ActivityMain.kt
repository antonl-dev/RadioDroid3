package io.github.antonldev.radiodroid3

import android.app.TimePickerDialog
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.SeekBar
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.IntentCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import com.bytehamster.lib.preferencesearch.SearchPreferenceResult
import com.bytehamster.lib.preferencesearch.SearchPreferenceResultListener
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.color.DynamicColors
import com.google.android.material.navigation.NavigationBarView
import com.google.android.material.navigation.NavigationView
import com.google.android.material.tabs.TabLayout
import com.mikepenz.iconics.Iconics
import com.rustamg.filedialogs.FileDialog
import com.rustamg.filedialogs.OpenFileDialog
import com.rustamg.filedialogs.SaveFileDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.alarm.FragmentAlarm
import io.github.antonldev.radiodroid3.alarm.TimePickerFragment
import io.github.antonldev.radiodroid3.cast.CastAwareActivity
import io.github.antonldev.radiodroid3.interfaces.IFragmentSearchable
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.PlayStationTask
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.service.MediaSessionCallback
import io.github.antonldev.radiodroid3.service.MediaSessionCallback.Companion.EXTRA_STATION_UUID
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.FragmentStations
import io.github.antonldev.radiodroid3.station.StationsFilter
import io.github.antonldev.radiodroid3.ui.components.showMaterialSleepTimerDialog
import io.github.antonldev.radiodroid3.utils.TvNavigationHelper
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Date

class ActivityMain : AppCompatActivity(),
    SearchView.OnQueryTextListener,
    NavigationView.OnNavigationItemSelectedListener,
    NavigationBarView.OnItemSelectedListener,
    FileDialog.OnFileSelectedListener,
    TimePickerDialog.OnTimeSetListener,
    SearchPreferenceResultListener,
    CastAwareActivity {

    private lateinit var mDrawerLayout: DrawerLayout
    private lateinit var mNavigationView: NavigationView
    private lateinit var mBottomNavigationView: BottomNavigationView
    private lateinit var mFragmentManager: FragmentManager
    private var broadcastReceiver: BroadcastReceiver? = null

    private var menuItemSearch: MenuItem? = null
    private var menuItemDelete: MenuItem? = null
    private var menuItemSleepTimer: MenuItem? = null
    private var menuItemSave: MenuItem? = null
    private var menuItemLoad: MenuItem? = null
    private var menuItemIconsView: MenuItem? = null
    private var menuItemListView: MenuItem? = null
    private var menuItemAddAlarm: MenuItem? = null
    private var menuItemMpd: MenuItem? = null

    private var mSearchView: SearchView? = null
    private var backPressedCallback: OnBackPressedCallback? = null
    private lateinit var appBarLayout: AppBarLayout
    private lateinit var tabsView: TabLayout
    private lateinit var playerBottomSheet: BottomSheetBehavior<View>
    private lateinit var smallPlayerFragment: FragmentPlayerSmall
    private lateinit var fullPlayerFragment: FragmentPlayerFull
    private lateinit var sharedPref: SharedPreferences

    private var selectedMenuItem = 0
    private var instanceStateWasSaved = false
    private var lastExitTry: Date? = null
    private var meteredConnectionAlertDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        Iconics.init(this)

        super.onCreate(savedInstanceState)

        PreferenceManager.setDefaultValues(this, R.xml.preferences, false)
        sharedPref = PreferenceManager.getDefaultSharedPreferences(this)
        setTheme(Utils.getThemeResId(this))
        DynamicColors.applyToActivityIfAvailable(this)
        setContentView(R.layout.layout_main)

        Log.d(TAG, "FilesDir: ${filesDir.absolutePath}")
        Log.d(TAG, "CacheDir: ${cacheDir.absolutePath}")
        try {
            val dir = File(filesDir.absolutePath)
            if (dir.isDirectory) {
                dir.list()?.forEach { child ->
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "delete file:$child")
                    }
                    try {
                        File(dir, child).delete()
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Exception) {
        }

        val myToolbar = findViewById<Toolbar>(R.id.my_awesome_toolbar)
        setSupportActionBar(myToolbar)

        PlayerServiceUtil.startService(applicationContext)

        selectedMenuItem = sharedPref.getInt("last_selectedMenuItem", -1)
        instanceStateWasSaved = savedInstanceState != null
        mFragmentManager = supportFragmentManager

        appBarLayout = findViewById(R.id.app_bar_layout)
        tabsView = findViewById(R.id.tabs)
        mDrawerLayout = findViewById(R.id.drawerLayout)
        mNavigationView = findViewById(R.id.my_navigation_view)
        mBottomNavigationView = findViewById(R.id.bottom_navigation)

        if (useBottomNavigation()) {
            mBottomNavigationView.setOnItemSelectedListener(this)
            mNavigationView.visibility = View.GONE
            mNavigationView.layoutParams.width = 0
        } else {
            mNavigationView.setNavigationItemSelectedListener(this)
            mBottomNavigationView.visibility = View.GONE

            val mDrawerToggle = ActionBarDrawerToggle(this, mDrawerLayout, R.string.app_name, R.string.app_name)
            mDrawerLayout.addDrawerListener(mDrawerToggle)

            // Add custom drawer listener for Android TV auto-selection
            mDrawerLayout.addDrawerListener(object : DrawerLayout.DrawerListener {
                override fun onDrawerSlide(drawerView: View, slideOffset: Float) {}

                override fun onDrawerOpened(drawerView: View) {
                    try {
                        val fragments = mFragmentManager.fragments
                        val currentFragment = fragments.lastOrNull()
                        if (currentFragment is FragmentSettings) {
                            TvNavigationHelper.selectCurrentDrawerItemForSettings(
                                this@ActivityMain,
                                mNavigationView,
                                mSearchView
                            )
                        } else {
                            TvNavigationHelper.selectCurrentDrawerItem(
                                this@ActivityMain,
                                mFragmentManager,
                                mNavigationView,
                                mSearchView
                            )
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error in drawer auto-selection", e)
                    }
                }

                override fun onDrawerClosed(drawerView: View) {}
                override fun onDrawerStateChanged(newState: Int) {}
            })

            mDrawerToggle.syncState()

            supportActionBar?.setDisplayHomeAsUpEnabled(true)
            supportActionBar?.setHomeButtonEnabled(true)
        }

        val existingSmall = mFragmentManager.findFragmentById(R.id.fragment_player_small) as? FragmentPlayerSmall
        val existingFull = mFragmentManager.findFragmentById(R.id.fragment_player_full) as? FragmentPlayerFull

        if (existingSmall == null || existingFull == null) {
            smallPlayerFragment = FragmentPlayerSmall()
            fullPlayerFragment = FragmentPlayerFull()

            mFragmentManager.beginTransaction()
                // Hide it at start to make .onHiddenChanged be called on first show
                .hide(fullPlayerFragment)
                .replace(R.id.fragment_player_small, smallPlayerFragment)
                .replace(R.id.fragment_player_full, fullPlayerFragment)
                .commit()
        } else {
            smallPlayerFragment = existingSmall
            fullPlayerFragment = existingFull
        }

        smallPlayerFragment.setCallback { toggleBottomSheetState() }
        fullPlayerFragment.setTouchInterceptListener { disallow ->
            findViewById<View>(R.id.bottom_sheet).parent.requestDisallowInterceptTouchEvent(disallow)
        }

        // Disable ability of ToolBar to follow bottom sheet because it doesn't work well with
        // our custom RecyclerAwareNestedScrollView
        val coordinatorLayoutParams = appBarLayout.layoutParams as CoordinatorLayout.LayoutParams
        val appBarLayoutBehavior = object : AppBarLayout.Behavior() {
            override fun onStartNestedScroll(
                parent: CoordinatorLayout,
                child: AppBarLayout,
                directTargetChild: View,
                target: View,
                nestedScrollAxes: Int,
                type: Int
            ): Boolean {
                return playerBottomSheet.state == BottomSheetBehavior.STATE_COLLAPSED
            }
        }
        coordinatorLayoutParams.behavior = appBarLayoutBehavior

        val bottomSheetView = findViewById<View>(R.id.bottom_sheet)
        var statusBarTopInset = 0
        ViewCompat.setOnApplyWindowInsetsListener(bottomSheetView) { v, insets ->
            statusBarTopInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            val topPad = if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) statusBarTopInset else 0
            v.setPadding(v.paddingLeft, topPad, v.paddingRight, v.paddingBottom)
            insets
        }

        playerBottomSheet = BottomSheetBehavior.from(bottomSheetView)
        playerBottomSheet.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            private var oldState = BottomSheetBehavior.STATE_COLLAPSED

            override fun onStateChanged(bottomSheet: View, newState: Int) {
                // Prevent bottom sheet from minimizing if its content isn't scrolled to the top
                // Essentially this is a cheap hack to prevent bottom sheet from being dragged by non-scrolling elements.
                if (newState == BottomSheetBehavior.STATE_DRAGGING && oldState == BottomSheetBehavior.STATE_EXPANDED) {
                    if (fullPlayerFragment.isScrolled) {
                        playerBottomSheet.state = BottomSheetBehavior.STATE_EXPANDED
                        return
                    }
                }

                // Small player should serve as header if full screen player is expanded.
                // Hide full screen player's fragment if it is not visible to reduce resource usage.
                if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                    if (smallPlayerFragment.context == null) return

                    bottomSheet.setPadding(bottomSheet.paddingLeft, statusBarTopInset, bottomSheet.paddingRight, bottomSheet.paddingBottom)
                    appBarLayout.setExpanded(false)
                    smallPlayerFragment.setRole(FragmentPlayerSmall.Role.HEADER)

                    mFragmentManager.findFragmentById(R.id.containerView)?.let { containerFragment ->
                        mFragmentManager.beginTransaction().hide(containerFragment).commit()
                    }
                } else if (newState == BottomSheetBehavior.STATE_COLLAPSED) {
                    bottomSheet.setPadding(bottomSheet.paddingLeft, 0, bottomSheet.paddingRight, bottomSheet.paddingBottom)
                    appBarLayout.setExpanded(true)
                    smallPlayerFragment.setRole(FragmentPlayerSmall.Role.PLAYER)
                    fullPlayerFragment.resetScroll()

                    mFragmentManager.beginTransaction().hide(fullPlayerFragment).commit()
                }

                if (oldState == BottomSheetBehavior.STATE_EXPANDED && newState != BottomSheetBehavior.STATE_EXPANDED) {
                    mFragmentManager.findFragmentById(R.id.containerView)?.let { containerFragment ->
                        mFragmentManager.beginTransaction().show(containerFragment).commit()
                    }
                }

                if (oldState == BottomSheetBehavior.STATE_COLLAPSED && newState != oldState) {
                    fullPlayerFragment.init()
                    mFragmentManager.beginTransaction().show(fullPlayerFragment).commit()
                }

                oldState = newState
                updateBackPressedCallbackState()
            }

            override fun onSlide(bottomSheet: View, slideOffset: Float) {
                if (statusBarTopInset > 0) {
                    val topPad = (statusBarTopInset - bottomSheet.top).coerceIn(0, statusBarTopInset)
                    if (bottomSheet.paddingTop != topPad) {
                        bottomSheet.setPadding(bottomSheet.paddingLeft, topPad, bottomSheet.paddingRight, bottomSheet.paddingBottom)
                    }
                }
            }
        })

        (application as RadioDroidApp).castHandler.onCreate(this)

        setupBackPressedCallback()
        setupStartUpFragment()
    }

    override fun onNavigationItemSelected(menuItem: MenuItem): Boolean {
        return handleNavigationItemSelected(menuItem)
    }

    private fun handleNavigationItemSelected(menuItem: MenuItem?): Boolean {
        // If menuItem == null method was executed manually
        if (menuItem != null) {
            selectedMenuItem = menuItem.itemId
        }

        if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
            playerBottomSheet.state = BottomSheetBehavior.STATE_COLLAPSED
        }

        mSearchView?.let { sv ->
            sv.clearFocus()
            sv.isFocusableInTouchMode = true
        }

        mDrawerLayout.closeDrawers()
        val f: Fragment? = when (selectedMenuItem) {
            R.id.nav_item_stations -> FragmentTabs()
            R.id.nav_item_starred -> FragmentStarred()
            R.id.nav_item_history -> FragmentHistory()
            R.id.nav_item_alarm -> FragmentAlarm()
            R.id.nav_item_settings -> FragmentSettings()
            else -> null
        }
        val backStackTag = selectedMenuItem.toString()

        // Without "Immediate", "Settings" fragment may become forever stuck in limbo receiving onResume.
        mFragmentManager.popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        if (f != null) {
            val fragmentTransaction = mFragmentManager.beginTransaction()
            if (useBottomNavigation()) {
                fragmentTransaction.replace(R.id.containerView, f).commit()
            } else {
                fragmentTransaction.replace(R.id.containerView, f).addToBackStack(backStackTag).commit()
            }
        }

        // User selected a menuItem. Let's hide progressBar
        LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(ACTION_HIDE_LOADING))
        invalidateOptionsMenu()
        checkMenuItems()

        appBarLayout.setExpanded(true)

        return false
    }

    fun updateBackPressedCallbackState() {
        val playerExpanded = ::playerBottomSheet.isInitialized &&
            playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED
        val canReturnFromSearch =
            (mFragmentManager.findFragmentById(R.id.containerView) as? FragmentTabs)
                ?.canNavigateBackFromSearch() == true
        val hasBackStack = mFragmentManager.backStackEntryCount > 0
        backPressedCallback?.isEnabled = playerExpanded || canReturnFromSearch || hasBackStack
    }

    private fun setupBackPressedCallback() {
        val callback = object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                    playerBottomSheet.startBackProgress(backEvent)
                }
            }

            override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                    playerBottomSheet.updateBackProgress(backEvent)
                }
            }

            override fun handleOnBackCancelled() {
                if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                    playerBottomSheet.cancelBackProgress()
                }
            }

            override fun handleOnBackPressed() {
                if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
                    playerBottomSheet.handleBackInvoked()
                    return
                }

                val currentTabs = mFragmentManager.findFragmentById(R.id.containerView) as? FragmentTabs
                if (currentTabs?.navigateBackFromSearch() == true) {
                    updateBackPressedCallbackState()
                    return
                }

                val backStackCount = mFragmentManager.backStackEntryCount
                if (backStackCount > 0) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    invalidateOptionsMenu()
                    updateBackPressedCallbackState()
                    return
                }

                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }

        backPressedCallback = callback
        onBackPressedDispatcher.addCallback(this, callback)
        mFragmentManager.addOnBackStackChangedListener { updateBackPressedCallbackState() }
        updateBackPressedCallbackState()
    }

    val isRunningOnTV: Boolean
        get() {
            val uiModeManager = getSystemService(UI_MODE_SERVICE) as UiModeManager
            return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        }

    private fun useBottomNavigation(): Boolean {
        // Always use drawer navigation on Android TV for better remote control navigation
        if (isRunningOnTV) {
            return false
        }
        return Utils.bottomNavigationEnabled(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "on request permissions result:$requestCode")
        }

        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        when (requestCode) {
            PERM_REQ_STORAGE_FAV_LOAD -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    LoadFavourites()
                } else {
                    Log.w(TAG, "permission not granted -> simple load")
                    LoadFavouritesSimple()
                }
            }
            PERM_REQ_STORAGE_FAV_SAVE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    SaveFavourites()
                } else {
                    Log.w(TAG, "permission not granted -> simple save")
                    SaveFavouritesSimple()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        if (!PlayerServiceUtil.isNotificationActive()) {
            /* If at this point if for whatever reason we have the service without a notification,
             * we must shut it down because user doesn't have a way to interact with it.
             * This is a safeguard since such service should have been destroyed in onPause()
             */
            PlayerServiceUtil.shutdownService()
        }
    }

    override fun onPause() {
        sharedPref.edit().putInt("last_selectedMenuItem", selectedMenuItem).apply()

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "PAUSED")
        }

        broadcastReceiver?.let {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(it)
        }

        super.onPause()

        if (PlayerServiceUtil.getPlayerState() == PlayState.Idle) {
            PlayerServiceUtil.shutdownService()
        }

        val castHandler = (application as RadioDroidApp).castHandler
        castHandler.onPause()
        castHandler.setActivity(null)
    }

    private fun handleIntent(intent: Intent) {
        val action = intent.action
        val extras = intent.extras ?: return

        if (MediaSessionCallback.ACTION_PLAY_STATION_BY_UUID == action) {
            val context = applicationContext
            val stationUUID = extras.getString(EXTRA_STATION_UUID)
            if (stationUUID.isNullOrEmpty()) return
            intent.removeExtra(EXTRA_STATION_UUID) // mark intent as consumed
            val radioDroidApp = application as RadioDroidApp
            val httpClient = radioDroidApp.httpClient

            lifecycleScope.launch {
                val station = withContext(Dispatchers.IO) {
                    Utils.getStationByUuid(httpClient, context, stationUUID)
                }
                if (!isFinishing && station != null) {
                    Utils.showPlaySelection(radioDroidApp, station, supportFragmentManager)

                    val currentFragment = mFragmentManager.fragments.lastOrNull()
                    if (currentFragment is FragmentHistory) {
                        currentFragment.RefreshListGui()
                    }
                }
            }
        } else {
            val searchTag = extras.getString(EXTRA_SEARCH_TAG)
            Log.d("MAIN", "received search request for tag 1: $searchTag")
            if (searchTag != null) {
                Log.d("MAIN", "received search request for tag 2: $searchTag")
                Search(StationsFilter.SearchStyle.ByTagExact, searchTag)
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "RESUMED")
        }

        setupBroadcastReceiver()

        PlayerServiceUtil.startService(applicationContext)
        val castHandler = (application as RadioDroidApp).castHandler
        castHandler.onResume()
        castHandler.setActivity(this)

        if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
            appBarLayout.setExpanded(false)
        }

        val currentIntent = intent
        if (currentIntent != null) {
            handleIntent(currentIntent)
            setIntent(null)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        super.onCreateOptionsMenu(menu)
        // Inflate the menu; this adds items to the action bar if it is present.
        menuInflater.inflate(R.menu.menu_main, menu)

        val myToolbar = findViewById<Toolbar>(R.id.my_awesome_toolbar)
        menuItemSleepTimer = menu.findItem(R.id.action_set_sleep_timer)
        menuItemSearch = menu.findItem(R.id.action_search)
        menuItemDelete = menu.findItem(R.id.action_delete)
        menuItemSave = menu.findItem(R.id.action_save)
        menuItemLoad = menu.findItem(R.id.action_load)
        menuItemListView = menu.findItem(R.id.action_list_view)
        menuItemIconsView = menu.findItem(R.id.action_icons_view)
        menuItemAddAlarm = menu.findItem(R.id.action_add_alarm)
        menuItemMpd = menu.findItem(R.id.action_mpd)

        val searchView = menuItemSearch?.actionView as? SearchView
        mSearchView = searchView
        if (searchView != null) {
            searchView.setOnQueryTextListener(this)
            searchView.isFocusableInTouchMode = true
            searchView.setOnQueryTextFocusChangeListener(object : View.OnFocusChangeListener {
                private var prevTabsVisibility = View.GONE

                override fun onFocusChange(v: View, hasFocus: Boolean) {
                    if (hasFocus) {
                        Log.d(TAG, "SearchView has focus")
                        prevTabsVisibility = tabsView.visibility
                        tabsView.visibility = View.GONE
                        appBarLayout.setExpanded(true, false)
                        if (isRunningOnTV) {
                            showSoftKeyboard(searchView)
                        }
                    } else {
                        tabsView.visibility = prevTabsVisibility
                    }
                }
            })
        }

        menuItemSleepTimer?.isVisible = false
        menuItemSearch?.isVisible = false
        menuItemDelete?.isVisible = false
        menuItemSave?.isVisible = false
        menuItemLoad?.isVisible = false
        menuItemListView?.isVisible = false
        menuItemIconsView?.isVisible = false
        menuItemAddAlarm?.isVisible = false

        var mpdIsVisible = false
        val radioDroidApp = application as? RadioDroidApp
        if (radioDroidApp != null) {
            val mpdClient = radioDroidApp.mpdClient
            val repository = mpdClient.mpdServersRepository
            mpdIsVisible = !repository.isEmpty
        }
        menuItemMpd?.isVisible = mpdIsVisible

        when (selectedMenuItem) {
            R.id.nav_item_stations -> {
                menuItemSleepTimer?.isVisible = true
                menuItemSearch?.isVisible = true
                menuItemSearch?.actionView?.isActivated = true
                menuItemSearch?.actionView?.isFocusable = true
                (menuItemSearch?.actionView as? SearchView)?.setIconifiedByDefault(false)
                myToolbar.setTitle(R.string.nav_item_stations)
            }
            R.id.nav_item_starred -> {
                menuItemSleepTimer?.isVisible = true
                menuItemSave?.isVisible = true
                menuItemLoad?.isVisible = true
                menuItemSave?.setTitle(R.string.nav_item_save_playlist)

                if (sharedPref.getBoolean("icons_only_favorites_style", false)) {
                    menuItemListView?.isVisible = true
                } else if (sharedPref.getBoolean("load_icons", false)) {
                    menuItemIconsView?.isVisible = true
                }
                if (radioDroidApp?.favouriteManager?.isEmpty() != false) {
                    menuItemDelete?.isVisible = false
                } else {
                    menuItemDelete?.isVisible = true
                    menuItemDelete?.setTitle(R.string.action_delete_favorites)
                }
                myToolbar.setTitle(R.string.nav_item_starred)
            }
            R.id.nav_item_history -> {
                menuItemSleepTimer?.isVisible = true
                menuItemSave?.isVisible = true
                menuItemSave?.setTitle(R.string.nav_item_save_history_playlist)

                if (radioDroidApp?.historyManager?.isEmpty() == false) {
                    menuItemDelete?.isVisible = true
                    menuItemDelete?.setTitle(R.string.action_delete_history)
                }
                myToolbar.setTitle(R.string.nav_item_history)
            }
            R.id.nav_item_alarm -> {
                menuItemAddAlarm?.isVisible = true
                myToolbar.setTitle(R.string.nav_item_alarm)
            }
        }

        (application as RadioDroidApp).castHandler.getRouteItem(applicationContext, menu)

        return true
    }

    fun showSoftKeyboard(view: View) {
        view.requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && view.windowInsetsController != null) {
            view.windowInsetsController?.show(WindowInsets.Type.ime())
        } else {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, resultData)

        if (requestCode == ACTION_SAVE_FILE && resultCode == RESULT_OK) {
            val uri = resultData?.data
            if (uri != null) {
                Log.d(TAG, "Choosen save path: $uri")
                val radioDroidApp = application as RadioDroidApp
                val favouriteManager = radioDroidApp.favouriteManager
                val historyManager = radioDroidApp.historyManager
                try {
                    contentResolver.openOutputStream(uri)?.let { os ->
                        val writer = OutputStreamWriter(os)
                        if (selectedMenuItem == R.id.nav_item_starred) {
                            favouriteManager.SaveM3UWriter(writer)
                        } else if (selectedMenuItem == R.id.nav_item_history) {
                            historyManager.SaveM3UWriter(writer)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to write to file $e")
                }
            }
        }
        if (requestCode == ACTION_LOAD_FILE && resultCode == RESULT_OK) {
            val uri = resultData?.data
            if (uri != null) {
                Log.d(TAG, "Choosen load path: $uri")
                val radioDroidApp = application as RadioDroidApp
                val favouriteManager = radioDroidApp.favouriteManager
                try {
                    contentResolver.openInputStream(uri)?.let { isStream ->
                        val reader = InputStreamReader(isStream)
                        var displayName = ""
                        try {
                            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                    if (nameIndex >= 0) {
                                        displayName = cursor.getString(nameIndex) ?: ""
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Unable to get display name from SAF Uri", e)
                        }
                        favouriteManager.LoadM3USimple(reader, displayName)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to load to file $e")
                }
            }
        }
    }

    override fun onFileSelected(dialog: FileDialog, file: File) {
        try {
            Log.i("MAIN", "save to ${file.parent}/${file.name}")
            val radioDroidApp = application as RadioDroidApp
            val favouriteManager = radioDroidApp.favouriteManager
            val historyManager = radioDroidApp.historyManager

            val parentPath = file.parent ?: ""
            if (dialog is SaveFileDialog) {
                if (selectedMenuItem == R.id.nav_item_starred) {
                    favouriteManager.SaveM3U(parentPath, file.name)
                } else if (selectedMenuItem == R.id.nav_item_history) {
                    historyManager.SaveM3U(parentPath, file.name)
                }
            } else if (dialog is OpenFileDialog) {
                favouriteManager.LoadM3U(parentPath, file.name)
            }
        } catch (e: Exception) {
            Log.e("MAIN", e.toString())
        }
    }

    fun SaveFavourites() {
        val dialog = SaveFileDialog()
        dialog.setStyle(DialogFragment.STYLE_NO_TITLE, Utils.getThemeResId(this))
        val args = Bundle()
        args.putString(FileDialog.EXTENSION, ".m3u")
        dialog.arguments = args
        dialog.show(supportFragmentManager, SaveFileDialog::class.java.name)
    }

    fun SaveFavouritesSimple() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/x-mpegurl"
            putExtra(Intent.EXTRA_TITLE, "RadioDroid3_Favorites.m3u")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, ACTION_SAVE_FILE)
    }

    fun LoadFavourites() {
        LoadFavouritesSimple()
    }

    fun LoadFavouritesSimple() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/x-mpegurl"
            putExtra(Intent.EXTRA_TITLE, "RadioDroid3_Favorites.m3u")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, ACTION_LOAD_FILE)
    }

    override fun onOptionsItemSelected(menuItem: MenuItem): Boolean {
        when (menuItem.itemId) {
            android.R.id.home -> {
                mDrawerLayout.openDrawer(GravityCompat.START)
                return true
            }
            R.id.action_save -> {
                try {
                    if (Utils.verifyStoragePermissions(this, PERM_REQ_STORAGE_FAV_SAVE)) {
                        SaveFavourites()
                    }
                } catch (e: Exception) {
                    Log.e("MAIN", e.toString())
                }
                return true
            }
            R.id.action_load -> {
                try {
                    if (Utils.verifyStoragePermissions(this, PERM_REQ_STORAGE_FAV_LOAD)) {
                        LoadFavourites()
                    }
                } catch (e: Exception) {
                    Log.e("MAIN", e.toString())
                }
                return true
            }
            R.id.action_set_sleep_timer -> {
                changeTimer()
                return true
            }
            R.id.action_open_alarm -> {
                selectedMenuItem = R.id.nav_item_alarm
                val f = FragmentAlarm()
                val backStackTag = if (useBottomNavigation()) FRAGMENT_FROM_BACKSTACK.toString() else R.id.nav_item_alarm.toString()
                mFragmentManager.beginTransaction()
                    .replace(R.id.containerView, f)
                    .addToBackStack(backStackTag)
                    .commit()
                invalidateOptionsMenu()
                appBarLayout.setExpanded(true)
                return true
            }
            R.id.action_mpd -> {
                selectMPDServer()
                return true
            }
            R.id.action_delete -> {
                if (selectedMenuItem == R.id.nav_item_history) {
                    AlertDialog.Builder(this)
                        .setMessage(getString(R.string.alert_delete_history))
                        .setCancelable(true)
                        .setPositiveButton(getString(R.string.yes)) { _, _ ->
                            val radioDroidApp = application as RadioDroidApp
                            radioDroidApp.historyManager.clear()
                            Toast.makeText(
                                applicationContext,
                                getString(R.string.notify_deleted_history),
                                Toast.LENGTH_SHORT
                            ).show()
                            recreate()
                        }
                        .setNegativeButton(getString(R.string.no), null)
                        .show()
                }
                if (selectedMenuItem == R.id.nav_item_starred) {
                    AlertDialog.Builder(this)
                        .setMessage(getString(R.string.alert_delete_favorites))
                        .setCancelable(true)
                        .setPositiveButton(getString(R.string.yes)) { _, _ ->
                            val radioDroidApp = application as RadioDroidApp
                            radioDroidApp.favouriteManager.clear()
                            Toast.makeText(
                                applicationContext,
                                getString(R.string.notify_deleted_favorites),
                                Toast.LENGTH_SHORT
                            ).show()
                            recreate()
                        }
                        .setNegativeButton(getString(R.string.no), null)
                        .show()
                }
                return true
            }
            R.id.action_list_view -> {
                sharedPref.edit().putBoolean("icons_only_favorites_style", false).apply()
                recreate()
                return true
            }
            R.id.action_icons_view -> {
                sharedPref.edit().putBoolean("icons_only_favorites_style", true).apply()
                recreate()
                return true
            }
            R.id.action_add_alarm -> {
                val newFragment = TimePickerFragment()
                newFragment.setCallback(this)
                newFragment.show(supportFragmentManager, "timePicker")
                return true
            }
        }
        return super.onOptionsItemSelected(menuItem)
    }

    fun toggleBottomSheetState() {
        if (playerBottomSheet.state == BottomSheetBehavior.STATE_EXPANDED) {
            playerBottomSheet.state = BottomSheetBehavior.STATE_COLLAPSED
        } else {
            playerBottomSheet.state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    override fun onTimeSet(view: TimePicker, hourOfDay: Int, minute: Int) {
        val radioDroidApp = application as RadioDroidApp
        val historyManager = radioDroidApp.historyManager
        val fragments = mFragmentManager.fragments
        val currentFragment = fragments.getOrNull(fragments.size - 2)
        if (historyManager.size() > 0 && currentFragment is FragmentAlarm) {
            val station = historyManager.getList()[0]
            currentFragment.ram.add(station, hourOfDay, minute)
        }
    }

    private fun setupStartUpFragment() {
        // This will restore fragment that was shown before activity was recreated
        if (instanceStateWasSaved) {
            invalidateOptionsMenu()
            checkMenuItems()
            return
        }

        val radioDroidApp = application as RadioDroidApp
        val hm = radioDroidApp.historyManager
        val fm = radioDroidApp.favouriteManager

        val startupAction = sharedPref.getString(
            "startup_action",
            resources.getString(R.string.startup_show_history)
        )

        if (startupAction == resources.getString(R.string.startup_show_history) && hm.isEmpty()) {
            selectMenuItem(R.id.nav_item_stations)
            return
        }

        if (startupAction == resources.getString(R.string.startup_show_favorites) && fm.isEmpty()) {
            selectMenuItem(R.id.nav_item_stations)
            return
        }

        when {
            startupAction == resources.getString(R.string.startup_show_history) -> selectMenuItem(R.id.nav_item_history)
            startupAction == resources.getString(R.string.startup_show_favorites) -> selectMenuItem(R.id.nav_item_starred)
            startupAction == resources.getString(R.string.startup_show_all_stations) || selectedMenuItem < 0 ->
                selectMenuItem(R.id.nav_item_stations)
            else -> selectMenuItem(selectedMenuItem)
        }
    }

    private fun selectMenuItem(itemId: Int) {
        val item: MenuItem? = if (useBottomNavigation()) {
            mBottomNavigationView.menu.findItem(itemId)
        } else {
            mNavigationView.menu.findItem(itemId)
        }

        if (item != null) {
            handleNavigationItemSelected(item)
        } else {
            selectedMenuItem = R.id.nav_item_stations
            handleNavigationItemSelected(null)
        }
    }

    private fun checkMenuItems() {
        mBottomNavigationView.menu.findItem(selectedMenuItem)?.isChecked = true
        mNavigationView.menu.findItem(selectedMenuItem)?.isChecked = true
    }

    fun Search(searchStyle: StationsFilter.SearchStyle, query: String?) {
        Log.d("MAIN", "Search() searchstyle=$searchStyle query=$query")
        val currentFragment = mFragmentManager.fragments.lastOrNull()
        if (currentFragment is FragmentTabs) {
            currentFragment.Search(searchStyle, query)
        } else {
            val backStackTag = R.id.nav_item_stations.toString()
            val f = FragmentTabs()
            val fragmentTransaction = mFragmentManager.beginTransaction()
            if (useBottomNavigation()) {
                fragmentTransaction.replace(R.id.containerView, f).commit()
                mBottomNavigationView.menu.findItem(R.id.nav_item_stations)?.isChecked = true
            } else {
                fragmentTransaction.replace(R.id.containerView, f).addToBackStack(backStackTag).commit()
                mNavigationView.menu.findItem(R.id.nav_item_stations)?.isChecked = true
            }

            f.Search(searchStyle, query)
            selectedMenuItem = R.id.nav_item_stations
            invalidateOptionsMenu()
        }
    }

    fun SearchStations(query: String) {
        Log.d("MAIN", "SearchStations() $query")
        val currentFragment = mFragmentManager.fragments.lastOrNull()
        if (currentFragment is IFragmentSearchable) {
            currentFragment.Search(StationsFilter.SearchStyle.ByName, query)
        }
    }

    override fun onQueryTextSubmit(query: String): Boolean = true

    override fun onQueryTextChange(newText: String): Boolean {
        SearchStations(newText)
        return true
    }

    private fun showMeteredConnectionDialog(playFunc: Runnable) {
        val title = resources.getString(R.string.alert_metered_connection_title)
        val text = resources.getString(R.string.alert_metered_connection_message)
        meteredConnectionAlertDialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(text)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> playFunc.run() }
            .setOnDismissListener { meteredConnectionAlertDialog = null }
            .create()

        meteredConnectionAlertDialog?.show()
    }

    private fun setupBroadcastReceiver() {
        val filter = IntentFilter().apply {
            addAction(ACTION_HIDE_LOADING)
            addAction(ACTION_SHOW_LOADING)
            addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE)
            addAction(PlayerService.PLAYER_SERVICE_METERED_CONNECTION)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    ACTION_HIDE_LOADING -> hideLoadingIcon()
                    ACTION_SHOW_LOADING -> showLoadingIcon()
                    PlayerService.PLAYER_SERVICE_METERED_CONNECTION -> {
                        meteredConnectionAlertDialog?.cancel()
                        meteredConnectionAlertDialog = null

                        val playerType = IntentCompat.getParcelableExtra(
                            intent,
                            PlayerService.PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE,
                            PlayerType::class.java
                        )

                        when (playerType) {
                            PlayerType.RADIODROID -> showMeteredConnectionDialog {
                                PlayerServiceUtil.getCurrentStation()?.let {
                                    Utils.play(application as RadioDroidApp, it)
                                }
                            }
                            PlayerType.EXTERNAL -> {
                                val currentStation = PlayerServiceUtil.getCurrentStation()
                                if (currentStation != null) {
                                    showMeteredConnectionDialog {
                                        @Suppress("DEPRECATION")
                                        PlayStationTask.playExternal(currentStation, this@ActivityMain).execute()
                                    }
                                }
                            }
                            else -> Log.e(TAG, "broadcastReceiver unexpected PlayerType '$playerType'")
                        }
                    }
                    PlayerService.PLAYER_SERVICE_STATE_CHANGE -> {
                        if (PlayerServiceUtil.isPlaying()) {
                            meteredConnectionAlertDialog?.cancel()
                            meteredConnectionAlertDialog = null
                        }
                    }
                }
            }
        }
        broadcastReceiver = receiver
        LocalBroadcastManager.getInstance(this).registerReceiver(receiver, filter)
    }

    private fun showLoadingIcon() {
        findViewById<View>(R.id.progressBarLoading)?.visibility = View.VISIBLE
    }

    private fun hideLoadingIcon() {
        findViewById<View>(R.id.progressBarLoading)?.visibility = View.GONE
    }

    @JvmOverloads
    fun focusSearchView(tvOnly: Boolean = true) {
        val searchView = mSearchView
        Log.d(
            TAG,
            "focusSearchView called, mSearchView=${searchView != null}, isTV=$isRunningOnTV, menuItemSearch=${menuItemSearch != null}, tvOnly=$tvOnly"
        )

        if (searchView != null && (!tvOnly || isRunningOnTV)) {
            Log.d(TAG, "Attempting to focus search view${if (tvOnly) " on TV" else ""}")

            val searchItem = menuItemSearch
            if (searchItem != null) {
                Log.d(TAG, "Making search menu item visible and expanding action view")
                searchItem.isVisible = true

                val expanded = searchItem.expandActionView()
                Log.d(TAG, "Search menu item expansion result: $expanded")

                if (expanded) {
                    searchView.setIconifiedByDefault(false)
                    searchView.isIconified = false

                    val focused = searchView.requestFocus()
                    Log.d(TAG, "Search view focus result: $focused")

                    searchView.post {
                        showSoftKeyboard(searchView)
                        Log.d(TAG, "Delayed keyboard show attempt completed")
                    }

                    Log.d(TAG, "Search view setup completed")
                } else {
                    Log.d(TAG, "Failed to expand search action view")
                }
            } else {
                Log.d(TAG, "menuItemSearch is null")
            }
        } else {
            Log.d(TAG, "Cannot focus search view - mSearchView=${searchView != null}, isTV=$isRunningOnTV, tvOnly=$tvOnly")
        }
    }

    private fun changeTimer() {
        val currenTimerSeconds = PlayerServiceUtil.getTimerSeconds()
        val currentTimerMinutes = when {
            currenTimerSeconds <= 0 -> sharedPref.getInt("sleep_timer_default_minutes", 10)
            currenTimerSeconds < 60 -> 1
            else -> (currenTimerSeconds / 60).toInt()
        }

        showMaterialSleepTimerDialog(
            context = this,
            initialMinutes = currentTimerMinutes,
            onApply = { minutes ->
                PlayerServiceUtil.clearTimer()
                PlayerServiceUtil.addTimer(minutes * 60)
                sharedPref.edit().putInt("sleep_timer_default_minutes", minutes).apply()
            },
            onClear = {
                PlayerServiceUtil.clearTimer()
            }
        )
    }

    private fun selectMPDServer() {
        val radioDroidApp = application as RadioDroidApp
        Utils.showMpdServersDialog(radioDroidApp, supportFragmentManager, null)
    }

    val toolbar: Toolbar?
        get() = findViewById(R.id.my_awesome_toolbar)

    override fun onSearchResultClicked(result: SearchPreferenceResult) {
        result.closeSearchPage(this)
        supportFragmentManager.popBackStack()
        val f = FragmentSettings.openNewSettingsSubFragment(this, result.screen)
        result.highlight(f)
    }

    override fun invalidateOptionsMenuForCast() {
        invalidateOptionsMenu()
    }

    @Suppress("GestureBackNavigation")
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Handle TV remote control keys
        if (isRunningOnTV) {
            when (keyCode) {
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_TV_CONTENTS_MENU,
                KeyEvent.KEYCODE_0 -> {
                    if (!mDrawerLayout.isDrawerOpen(GravityCompat.START)) {
                        mDrawerLayout.openDrawer(GravityCompat.START)
                        return true
                    }
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (mDrawerLayout.isDrawerOpen(GravityCompat.START)) {
                        mDrawerLayout.closeDrawer(GravityCompat.START)
                        return true
                    }
                }
                KeyEvent.KEYCODE_CHANNEL_UP,
                KeyEvent.KEYCODE_PAGE_UP -> {
                    if (TvNavigationHelper.navigateInCurrentList(mFragmentManager, -1)) {
                        return true
                    }
                }
                KeyEvent.KEYCODE_CHANNEL_DOWN,
                KeyEvent.KEYCODE_PAGE_DOWN -> {
                    if (TvNavigationHelper.navigateInCurrentList(mFragmentManager, 1)) {
                        return true
                    }
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    PlayerServiceUtil.skipToNext()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    PlayerServiceUtil.skipToPrevious()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val EXTRA_SEARCH_TAG = "search_tag"
        const val LAUNCH_EQUALIZER_REQUEST = 1
        const val MAX_DYNAMIC_LAUNCHER_SHORTCUTS = 4
        const val FRAGMENT_FROM_BACKSTACK = 777
        const val ACTION_SHOW_LOADING = "io.github.antonldev.radiodroid3.show_loading"
        const val ACTION_HIDE_LOADING = "io.github.antonldev.radiodroid3.hide_loading"
        const val PERM_REQ_STORAGE_FAV_SAVE = 1
        const val PERM_REQ_STORAGE_FAV_LOAD = 2
        private const val TAG = "RadioDroid"
        private const val ACTION_SAVE_FILE = 1
        private const val ACTION_LOAD_FILE = 2
    }
}
