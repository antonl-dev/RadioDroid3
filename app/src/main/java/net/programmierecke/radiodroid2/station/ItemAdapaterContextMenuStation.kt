package net.programmierecke.radiodroid2.station

import android.util.Log
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import com.github.zawadz88.materialpopupmenu.MaterialPopupMenu
import net.programmierecke.radiodroid2.utils.RecyclerItemMoveAndSwipeHelper
import net.programmierecke.radiodroid2.utils.SwipeableViewHolder
import kotlin.math.abs

open class ItemAdapaterContextMenuStation internal constructor(
    fragmentActivity: FragmentActivity,
    resourceId: Int,
    filterType: StationsFilter.FilterType
) : ItemAdapterStation(fragmentActivity, resourceId, filterType),
    RecyclerItemMoveAndSwipeHelper.MoveAndSwipeCallback<ItemAdapterStation.StationViewHolder> {

    @JvmField
    var contextMenu: MaterialPopupMenu? = null
    private var timeLastDragEnded: Long = 0

    override fun onDragged(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Double,
        dY: Double
    ) {
        val foregroundView = (viewHolder as SwipeableViewHolder).foregroundView ?: return
        val stationViewHolder = viewHolder as ItemAdapterIconOnlyStation.StationViewHolder

        if (abs(dX) > foregroundView.width * DISMISS_MENU_DRAG_THRESHOLD ||
            abs(dY) > foregroundView.height * DISMISS_MENU_DRAG_THRESHOLD
        ) {
            stationViewHolder.dismissContextMenu()
        } else if (stationViewHolder.contextMenu == null) {
            // long-press inside distance tolerance but menu is not yet created
            if (System.currentTimeMillis() > timeLastDragEnded + MIN_INTERVAL_BETWEEN_DRAG_AND_MENU_OPEN) {
                Log.d(TAG, "Creating contextMenu from onDragged")
                stationViewHolder.onCreateContextMenu(null, foregroundView, null)
            }
        } else {
            timeLastDragEnded = NEVER_IN_THE_FUTURE
        }
    }

    override fun onMoveEnded(viewHolder: StationViewHolder) {
        timeLastDragEnded = System.currentTimeMillis()
        super.onMoveEnded(viewHolder)
    }

    companion object {
        private const val TAG = "IconOnlyStation"
        private const val MIN_INTERVAL_BETWEEN_DRAG_AND_MENU_OPEN = 200L
        private const val DISMISS_MENU_DRAG_THRESHOLD = 0.15
        private const val NEVER_IN_THE_FUTURE = Long.MAX_VALUE / 2
    }
}
