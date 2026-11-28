package net.programmierecke.radiodroid2.station

import android.annotation.TargetApi
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.mikepenz.iconics.IconicsDrawable
import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial
import com.mikepenz.iconics.view.IconicsImageButton
import net.programmierecke.radiodroid2.ActivityMain
import net.programmierecke.radiodroid2.CountryFlagsLoader
import net.programmierecke.radiodroid2.FavouriteManager
import net.programmierecke.radiodroid2.FragmentStarred
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable
import net.programmierecke.radiodroid2.players.PlayStationTask
import net.programmierecke.radiodroid2.players.selector.PlayerType
import net.programmierecke.radiodroid2.service.PlayerService
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.utils.RecyclerItemMoveAndSwipeHelper
import net.programmierecke.radiodroid2.utils.RecyclerItemSwipeHelper
import net.programmierecke.radiodroid2.utils.SwipeableViewHolder
import net.programmierecke.radiodroid2.views.TagsView

open class ItemAdapterStation(
    @JvmField var activity: FragmentActivity,
    @JvmField var resourceId: Int,
    private var filterType: StationsFilter.FilterType = StationsFilter.FilterType.LOCAL
) : RecyclerView.Adapter<ItemAdapterStation.StationViewHolder>(),
    RecyclerItemMoveAndSwipeHelper.MoveAndSwipeCallback<ItemAdapterStation.StationViewHolder> {

    interface StationActionsListener {
        fun onStationClick(station: DataRadioStation, pos: Int)
        fun onStationMoved(from: Int, to: Int)
        fun onStationSwiped(station: DataRadioStation)
        fun onStationMoveFinished()
    }

    fun interface FilterListener {
        fun onSearchCompleted(searchStatus: StationsFilter.SearchStatus)
    }

    @JvmField
    var stationsList: List<DataRadioStation>? = null

    @JvmField
    var filteredStationsList: MutableList<DataRadioStation> = ArrayList()

    @JvmField
    var stationActionsListener: StationActionsListener? = null

    private var filterListener: FilterListener? = null
    private var supportsStationRemoval = false
    private var shouldLoadIcons = false
    private var refreshable: IAdapterRefreshable? = null

    private val updateUIReceiver: BroadcastReceiver

    private var expandedPosition = -1

    @JvmField
    var playingStationPosition = -1

    @JvmField
    var stationImagePlaceholder: Drawable?

    private val favouriteManager: FavouriteManager
    private var filter: StationsFilter? = null

    private val tagSelectionCallback = TagsView.TagSelectionCallback { tag ->
        val intent = Intent(getContext(), ActivityMain::class.java).apply {
            putExtra(ActivityMain.EXTRA_SEARCH_TAG, tag)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getContext().startActivity(intent)
    }

    open inner class StationViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView),
        View.OnClickListener,
        SwipeableViewHolder {

        @JvmField var viewForeground: View? = itemView.findViewById(R.id.station_foreground)
        @JvmField var layoutMain: LinearLayout? = itemView.findViewById(R.id.layoutMain)
        @JvmField var frameLayout: FrameLayout? = itemView.findViewById(R.id.frameLayout)

        @JvmField var imageViewIcon: ImageView? = itemView.findViewById(R.id.imageViewIcon)
        @JvmField var imageTrend: ImageView? = itemView.findViewById(R.id.trendStatusIcon)
        @JvmField var transparentImageView: ImageView? = itemView.findViewById(R.id.transparentCircle)
        @JvmField var starredStatusIcon: ImageView? = itemView.findViewById(R.id.starredStatusIcon)
        @JvmField var textViewTitle: TextView? = itemView.findViewById(R.id.textViewTitle)
        @JvmField var textViewShortDescription: TextView? = itemView.findViewById(R.id.textViewShortDescription)
        @JvmField var textViewTags: TextView? = itemView.findViewById(R.id.textViewTags)
        @JvmField var buttonMore: ImageButton? = itemView.findViewById(R.id.buttonMore)

        @JvmField var viewDetails: View? = null
        @JvmField var stubDetails: ViewStub? = itemView.findViewById(R.id.stubDetails)
        @JvmField var buttonVisitWebsite: IconicsImageButton? = null
        @JvmField var buttonBookmark: ImageButton? = null
        @JvmField var buttonShare: ImageButton? = null
        @JvmField var buttonAddAlarm: ImageButton? = null
        @JvmField var viewTags: TagsView? = null
        @JvmField var buttonCreateShortcut: ImageButton? = null
        @JvmField var buttonPlayInternalOrExternal: ImageButton? = null

        init {
            itemView.setOnClickListener(this)
        }

        override fun onClick(view: View) {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                stationActionsListener?.onStationClick(filteredStationsList[pos], pos)
            }
        }

        override val foregroundView: View?
            get() = viewForeground
    }

    init {
        stationImagePlaceholder = AppCompatResources.getDrawable(activity, R.drawable.ic_photo_24dp)

        val radioDroidApp = activity.application as RadioDroidApp
        favouriteManager = radioDroidApp.favouriteManager
        val intentFilter = IntentFilter().apply {
            addAction(PlayerService.PLAYER_SERVICE_META_UPDATE)
            addAction(DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED)
        }

        updateUIReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent == null) return

                when (intent.action) {
                    PlayerService.PLAYER_SERVICE_META_UPDATE -> highlightCurrentStation()
                    DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED -> {
                        val uuid = intent.getStringExtra(DataRadioStation.RADIO_STATION_UUID)
                        if (uuid != null) {
                            notifyChangedByStationUuid(uuid)
                        }
                    }
                }
            }
        }

        LocalBroadcastManager.getInstance(getContext()).registerReceiver(updateUIReceiver, intentFilter)
    }

    fun setStationActionsListener(stationActionsListener: StationActionsListener?) {
        this.stationActionsListener = stationActionsListener
    }

    fun setFilterListener(filterListener: FilterListener?) {
        this.filterListener = filterListener
    }

    fun enableItemRemoval(recyclerView: RecyclerView) {
        if (!supportsStationRemoval) {
            supportsStationRemoval = true
            val swipeHelper = RecyclerItemSwipeHelper(
                getContext(),
                0,
                ItemTouchHelper.LEFT + ItemTouchHelper.RIGHT,
                this
            )
            ItemTouchHelper(swipeHelper).attachToRecyclerView(recyclerView)
        }
    }

    fun enableItemMoveAndRemoval(recyclerView: RecyclerView) {
        if (!supportsStationRemoval) {
            supportsStationRemoval = true
            val swipeAndMoveHelper = RecyclerItemMoveAndSwipeHelper(
                getContext(),
                ItemTouchHelper.UP or ItemTouchHelper.DOWN,
                ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
                this
            )
            ItemTouchHelper(swipeAndMoveHelper).attachToRecyclerView(recyclerView)
        }
    }

    fun updateList(refreshableList: FragmentStarred?, stationsList: List<DataRadioStation>?) {
        this.refreshable = refreshableList
        this.stationsList = stationsList
        this.filteredStationsList = (stationsList ?: emptyList()).toMutableList()

        notifyStationsChanged()
    }

    private fun notifyStationsChanged() {
        expandedPosition = -1
        playingStationPosition = -1

        shouldLoadIcons = Utils.shouldLoadIcons(getContext())

        highlightCurrentStation()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StationViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val v = inflater.inflate(resourceId, parent, false)
        return StationViewHolder(v)
    }

    override fun onBindViewHolder(holder: StationViewHolder, position: Int) {
        val station = filteredStationsList[position]

        val prefs = PreferenceManager.getDefaultSharedPreferences(getContext().applicationContext)
        val useCircularIcons = Utils.useCircularIcons(getContext())

        when {
            station.DeletedOnServer -> holder.itemView.setBackgroundColor(0xFFFF0000.toInt())
            !station.Working -> holder.itemView.setBackgroundColor(0xFFFFFF00.toInt())
            else -> holder.itemView.setBackgroundColor(0x00000000)
        }

        val iconView = holder.imageViewIcon
        if (!shouldLoadIcons) {
            iconView?.visibility = View.GONE
        } else {
            if (iconView != null) {
                if (station.hasIcon()) {
                    setupIcon(useCircularIcons, iconView, holder.transparentImageView)
                    PlayerServiceUtil.getStationIcon(iconView, station.IconUrl)
                } else {
                    iconView.setImageDrawable(stationImagePlaceholder)
                }

                if (prefs.getBoolean("compact_style", false)) {
                    setupCompactStyle(holder)
                }

                if (prefs.getBoolean("icon_click_toggles_favorite", true)) {
                    val isInFavorites = favouriteManager.has(station.StationUuid)
                    iconView.contentDescription = getContext().applicationContext.getString(
                        if (isInFavorites) R.string.detail_unstar else R.string.detail_star
                    )
                    iconView.setOnClickListener { view ->
                        if (favouriteManager.has(station.StationUuid)) {
                            StationActions.removeFromFavourites(getContext(), view, station)
                        } else {
                            StationActions.markAsFavourite(getContext(), station)
                        }

                        val adapterPos = holder.bindingAdapterPosition
                        if (adapterPos != RecyclerView.NO_POSITION) {
                            notifyItemChanged(adapterPos)
                        }
                    }
                }
            }
        }

        val adapterPos = holder.bindingAdapterPosition
        val isExpanded = adapterPos == expandedPosition
        holder.textViewTags?.visibility = if (isExpanded) View.GONE else View.VISIBLE

        holder.buttonMore?.apply {
            setImageResource(
                if (isExpanded) R.drawable.ic_expand_less_black_24dp else R.drawable.ic_expand_more_black_24dp
            )
            contentDescription = getContext().applicationContext.getString(
                if (isExpanded) R.string.image_button_less else R.string.image_button_more
            )
            setOnClickListener {
                if (expandedPosition != -1) {
                    notifyItemChanged(expandedPosition)
                }

                val currentPos = holder.bindingAdapterPosition
                expandedPosition = if (isExpanded) -1 else currentPos

                if (expandedPosition != -1) {
                    notifyItemChanged(expandedPosition)
                }
            }
        }

        val tv = TypedValue()
        if (playingStationPosition == adapterPos) {
            getContext().theme.resolveAttribute(R.attr.colorAccentMy, tv, true)
            holder.textViewTitle?.setTextColor(tv.data)
            holder.textViewTitle?.setTypeface(null, Typeface.BOLD)

            if (Utils.isRunningOnTV(getContext())) {
                holder.itemView.background =
                    AppCompatResources.getDrawable(getContext(), R.drawable.selected_state)
            }
        } else {
            getContext().theme.resolveAttribute(R.attr.boxBackgroundColor, tv, true)
            holder.textViewTitle?.typeface = holder.textViewShortDescription?.typeface
            getContext().theme.resolveAttribute(R.attr.iconsInItemBackgroundColor, tv, true)
            holder.textViewTitle?.setTextColor(tv.data)

            if (Utils.isRunningOnTV(getContext())) {
                getContext().theme.resolveAttribute(R.attr.selectableItemBackground, tv, true)
                holder.itemView.setBackgroundResource(tv.resourceId)
            }
        }

        holder.textViewTitle?.text = station.Name
        holder.textViewShortDescription?.text = station.getShortDetails(getContext())
        holder.textViewTags?.text = station.TagsAll.replace(",", ", ")

        val inFavourites = favouriteManager.has(station.StationUuid)
        holder.starredStatusIcon?.apply {
            visibility = if (inFavourites) View.VISIBLE else View.GONE
            contentDescription = if (inFavourites) getContext().getString(R.string.action_favorite) else ""
        }

        if (prefs.getBoolean("click_trend_icon_visible", true)) {
            when {
                station.ClickTrend < 0 -> {
                    holder.imageTrend?.setImageResource(R.drawable.ic_trending_down_black_24dp)
                    holder.imageTrend?.contentDescription =
                        getContext().getString(R.string.icon_click_trend_decreasing)
                }
                station.ClickTrend > 0 -> {
                    holder.imageTrend?.setImageResource(R.drawable.ic_trending_up_black_24dp)
                    holder.imageTrend?.contentDescription =
                        getContext().getString(R.string.icon_click_trend_increasing)
                }
                else -> {
                    holder.imageTrend?.setImageResource(R.drawable.ic_trending_flat_black_24dp)
                    holder.imageTrend?.contentDescription =
                        getContext().getString(R.string.icon_click_trend_stable)
                }
            }
        } else {
            holder.imageTrend?.visibility = View.GONE
        }

        val flag = CountryFlagsLoader.instance.getFlag(activity, station.CountryCode)
        if (flag != null && holder.textViewShortDescription != null) {
            val k = flag.minimumWidth / flag.minimumHeight.toFloat()
            val viewHeight = holder.textViewShortDescription!!.textSize
            flag.setBounds(0, 0, (k * viewHeight).toInt(), viewHeight.toInt())
        }

        holder.textViewShortDescription?.setCompoundDrawablesRelative(flag, null, null, null)

        if (isExpanded) {
            holder.viewDetails = holder.stubDetails?.inflate() ?: holder.viewDetails
            holder.stubDetails = null
            holder.viewDetails?.let { details ->
                holder.viewTags = details.findViewById(R.id.viewTags)
                holder.buttonVisitWebsite = details.findViewById(R.id.buttonVisitWebsite)
                holder.buttonShare = details.findViewById(R.id.buttonShare)
                holder.buttonBookmark = details.findViewById(R.id.buttonBookmark)
                holder.buttonAddAlarm = details.findViewById(R.id.buttonAddAlarm)
                holder.buttonCreateShortcut = details.findViewById(R.id.buttonCreateShortcut)
                holder.buttonPlayInternalOrExternal = details.findViewById(R.id.buttonPlayInRadioDroid)
            }

            holder.buttonVisitWebsite?.setOnClickListener {
                StationActions.openStationHomeUrl(activity, station)
            }

            holder.buttonShare?.setOnClickListener {
                StationActions.share(activity, station)
            }

            if (favouriteManager.has(station.StationUuid)) {
                // favorite stations should only be removed in the favorites view
                holder.buttonBookmark?.visibility = View.GONE
            } else {
                holder.buttonBookmark?.setOnClickListener {
                    StationActions.markAsFavourite(getContext(), station)
                    val currentPos = holder.bindingAdapterPosition
                    if (currentPos != RecyclerView.NO_POSITION) {
                        notifyItemChanged(currentPos)
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 &&
                getContext().applicationContext.getSystemService(ShortcutManager::class.java)
                    ?.isRequestPinShortcutSupported == true
            ) {
                holder.buttonCreateShortcut?.visibility = View.VISIBLE
                holder.buttonCreateShortcut?.setOnClickListener {
                    station.prepareShortcut(getContext(), CreatePinShortcutListener())
                }
            } else {
                holder.buttonCreateShortcut?.visibility = View.INVISIBLE
            }

            holder.buttonAddAlarm?.setOnClickListener {
                StationActions.setAsAlarm(activity, station)
            }

            if (prefs.getBoolean("play_external", false)) {
                holder.buttonPlayInternalOrExternal?.setOnClickListener {
                    StationActions.playInRadioDroid(getContext(), station)
                }
            } else {
                val context = getContext()
                holder.buttonPlayInternalOrExternal?.apply {
                    contentDescription = context.getString(R.string.detail_play_in_external_player)
                    val drawable = IconicsDrawable(context, CommunityMaterial.Icon2.cmd_play_box_outline)
                    val density = context.resources.displayMetrics.density
                    drawable.sizeXPx = (24 * density).toInt()
                    drawable.sizeYPx = (24 * density).toInt()
                    setImageDrawable(drawable)
                    setOnClickListener {
                        Utils.playAndWarnIfMetered(
                            context.applicationContext as RadioDroidApp,
                            station,
                            PlayerType.EXTERNAL
                        ) {
                            PlayStationTask.playExternal(station, context).execute()
                        }
                    }
                }
            }

            val tags = station.TagsAll.split(",")
            holder.viewTags?.setTags(tags)
            holder.viewTags?.setTagSelectionCallback(tagSelectionCallback)
        }
        holder.viewDetails?.visibility = if (isExpanded) View.VISIBLE else View.GONE
    }

    @TargetApi(26)
    inner class CreatePinShortcutListener : DataRadioStation.ShortcutReadyListener {
        override fun onShortcutReadyListener(shortcutInfo: ShortcutInfo) {
            val shortcutManager =
                getContext().applicationContext.getSystemService(ShortcutManager::class.java)
            if (shortcutManager != null && shortcutManager.isRequestPinShortcutSupported) {
                shortcutManager.requestPinShortcut(shortcutInfo, null)
            }
        }
    }

    override fun getItemCount(): Int = filteredStationsList.size

    override fun onSwiped(viewHolder: StationViewHolder, direction: Int) {
        val pos = viewHolder.bindingAdapterPosition
        if (pos != RecyclerView.NO_POSITION) {
            stationActionsListener?.onStationSwiped(filteredStationsList[pos])
        }
    }

    override fun onDragged(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Double,
        dY: Double
    ) {
    }

    override fun onMoved(viewHolder: StationViewHolder, from: Int, to: Int) {
        stationActionsListener?.onStationMoved(from, to)
        notifyItemMoved(from, to)
    }

    override fun onMoveEnded(viewHolder: StationViewHolder) {
        stationActionsListener?.onStationMoveFinished()
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        LocalBroadcastManager.getInstance(getContext()).unregisterReceiver(updateUIReceiver)
    }

    fun getFilter(): StationsFilter {
        if (filter == null) {
            filter = StationsFilter(
                getContext(),
                filterType,
                object : StationsFilter.DataProvider {
                    override val originalStationList: List<DataRadioStation>
                        get() = stationsList ?: emptyList()

                    override fun notifyFilteredStationsChanged(
                        status: StationsFilter.SearchStatus,
                        filteredStations: List<DataRadioStation>?
                    ) {
                        filteredStationsList = (filteredStations ?: emptyList()).toMutableList()
                        notifyStationsChanged()
                        filterListener?.onSearchCompleted(status)
                    }
                }
            )
        }
        return filter!!
    }

    fun getContext(): Context = activity

    fun setupIcon(
        useCircularIcons: Boolean,
        imageView: ImageView?,
        transparentImageView: ImageView?
    ) {
        if (useCircularIcons) {
            transparentImageView?.visibility = View.VISIBLE
            imageView?.let {
                it.layoutParams.height = it.layoutParams.width
                it.setBackgroundColor(ContextCompat.getColor(getContext(), android.R.color.black))
            }
        }
    }

    private fun setupCompactStyle(holder: StationViewHolder) {
        holder.layoutMain?.minimumHeight =
            getContext().resources.getDimension(R.dimen.compact_style_item_minimum_height).toInt()
        holder.frameLayout?.layoutParams?.width =
            getContext().resources.getDimension(R.dimen.compact_style_icon_container_width).toInt()
        holder.imageViewIcon?.layoutParams?.width =
            getContext().resources.getDimension(R.dimen.compact_style_icon_width).toInt()

        holder.textViewShortDescription?.visibility = View.GONE
        if (holder.transparentImageView?.visibility == View.VISIBLE) {
            holder.transparentImageView?.layoutParams?.height =
                getContext().resources.getDimension(R.dimen.compact_style_icon_height).toInt()
            holder.transparentImageView?.layoutParams?.width =
                getContext().resources.getDimension(R.dimen.compact_style_icon_width).toInt()
            holder.imageViewIcon?.layoutParams?.height =
                getContext().resources.getDimension(R.dimen.compact_style_icon_height).toInt()
        }
    }

    private fun highlightCurrentStation() {
        if (!PlayerServiceUtil.isPlaying()) return

        val oldPlayingStationPosition = playingStationPosition
        val currentStationUuid = PlayerServiceUtil.getStationId()

        for (i in filteredStationsList.indices) {
            if (filteredStationsList[i].StationUuid == currentStationUuid) {
                playingStationPosition = i
                break
            }
        }

        if (playingStationPosition != oldPlayingStationPosition) {
            if (oldPlayingStationPosition > -1) {
                notifyItemChanged(oldPlayingStationPosition)
            }
            if (playingStationPosition > -1) {
                notifyItemChanged(playingStationPosition)
            }
        }
    }

    private fun notifyChangedByStationUuid(uuid: String) {
        // TODO: Iterate through view holders instead of whole collection
        for (i in filteredStationsList.indices) {
            if (filteredStationsList[i].StationUuid == uuid) {
                notifyItemChanged(i)
                break
            }
        }
    }

    companion object {
        private const val TAG = "AdapterStations"
    }
}
