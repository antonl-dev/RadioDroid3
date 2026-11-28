package net.programmierecke.radiodroid2.station

import android.util.TypedValue
import android.view.ContextMenu
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.github.zawadz88.materialpopupmenu.MaterialPopupMenu
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.utils.RecyclerItemMoveAndSwipeHelper
import net.programmierecke.radiodroid2.utils.SwipeableViewHolder

class ItemAdapterIconOnlyStation(
    fragmentActivity: FragmentActivity,
    resourceId: Int,
    filterType: StationsFilter.FilterType
) : ItemAdapaterContextMenuStation(fragmentActivity, resourceId, filterType),
    RecyclerItemMoveAndSwipeHelper.MoveAndSwipeCallback<ItemAdapterStation.StationViewHolder> {

    inner class StationViewHolder(itemView: View) :
        ItemAdapterStation.StationViewHolder(itemView),
        View.OnClickListener,
        View.OnCreateContextMenuListener,
        SwipeableViewHolder {

        @JvmField
        var contextMenu: MaterialPopupMenu? = null

        init {
            viewForeground = itemView.findViewById(R.id.station_icon_foreground)
            frameLayout = itemView.findViewById(R.id.stationIconFrameLayout)
            imageViewIcon = itemView.findViewById(R.id.iconImageViewIcon)
            transparentImageView = itemView.findViewById(R.id.iconTransparentCircle)
            itemView.setOnCreateContextMenuListener(this)
        }

        fun dismissContextMenu() {
            contextMenu?.dismiss()
            contextMenu = null
        }

        override fun onCreateContextMenu(
            menu: ContextMenu?,
            v: View,
            menuInfo: ContextMenu.ContextMenuInfo?
        ) {
            if (contextMenu != null) return
            val pos = bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) return

            val station = filteredStationsList[pos]
            val openedMenu = StationPopupMenu.open(
                v,
                getContext(),
                activity,
                station,
                this@ItemAdapterIconOnlyStation
            )
            openedMenu.setOnDismissListener {
                dismissContextMenu()
            }
            contextMenu = openedMenu
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StationViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val v = inflater.inflate(resourceId, parent, false)
        return StationViewHolder(v)
    }

    override fun onBindViewHolder(holder: ItemAdapterStation.StationViewHolder, position: Int) {
        val station = filteredStationsList[position]
        val useCircularIcons = Utils.useCircularIcons(getContext())

        if (station.hasIcon()) {
            setupIcon(useCircularIcons, holder.imageViewIcon, holder.transparentImageView)
            holder.imageViewIcon?.let { PlayerServiceUtil.getStationIcon(it, station.IconUrl) }
        } else {
            holder.imageViewIcon?.setImageDrawable(stationImagePlaceholder)
        }

        val tv = TypedValue()
        if (playingStationPosition == position) {
            getContext().theme.resolveAttribute(R.attr.colorAccentMy, tv, true)
            holder.frameLayout?.setBackgroundColor(tv.data)
            holder.transparentImageView?.setColorFilter(tv.data)
        } else {
            getContext().theme.resolveAttribute(R.attr.boxBackgroundColor, tv, true)
            holder.frameLayout?.setBackgroundColor(tv.data)
        }
    }

    fun enableItemMove(recyclerView: RecyclerView) {
        val swipeAndMoveHelper = RecyclerItemMoveAndSwipeHelper(
            getContext(),
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0,
            this
        )
        ItemTouchHelper(swipeAndMoveHelper).attachToRecyclerView(recyclerView)
    }
}
