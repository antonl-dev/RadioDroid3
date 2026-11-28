package net.programmierecke.radiodroid2.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.mikepenz.iconics.IconicsDrawable
import com.mikepenz.iconics.typeface.library.googlematerial.GoogleMaterial
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.Utils

open class RecyclerItemSwipeHelper<ViewHolderType : SwipeableViewHolder>(
    context: Context,
    dragDirs: Int,
    swipeDirs: Int,
    private val swipeListener: SwipeCallback<ViewHolderType>
) : ItemTouchHelper.SimpleCallback(dragDirs, swipeDirs) {

    fun interface SwipeCallback<ViewHolderType> {
        fun onSwiped(viewHolder: ViewHolderType, direction: Int)
    }

    private val swipeToDeleteIsEnabled: Boolean =
        ((swipeDirs and ItemTouchHelper.LEFT) > 0) || ((swipeDirs and ItemTouchHelper.RIGHT) > 0)
    private var icon: IconicsDrawable? = null
    private val background: ColorDrawable = ColorDrawable(
        Utils.themeAttributeToColor(R.attr.swipeDeleteBackgroundColor, context, Color.RED)
    )

    init {
        if (swipeToDeleteIsEnabled) {
            val sizePx = (48 * context.resources.displayMetrics.density).toInt()
            val colorList = ColorStateList.valueOf(
                Utils.themeAttributeToColor(R.attr.swipeDeleteIconColor, context, Color.WHITE)
            )
            icon = IconicsDrawable(context, GoogleMaterial.Icon.gmd_delete_sweep).apply {
                sizeXPx = sizePx
                sizeYPx = sizePx
                this.colorList = colorList
            }
        }
    }

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        if (viewHolder != null) {
            val foregroundView = (viewHolder as SwipeableViewHolder).foregroundView
            getDefaultUIUtil().onSelected(foregroundView)
        }
    }

    override fun onChildDrawOver(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        val foregroundView = (viewHolder as SwipeableViewHolder).foregroundView
        getDefaultUIUtil().onDrawOver(
            c, recyclerView, foregroundView, dX, dY, actionState, isCurrentlyActive
        )
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        val foregroundView = (viewHolder as SwipeableViewHolder).foregroundView
        getDefaultUIUtil().clearView(foregroundView)
    }

    private fun drawSwipeToDeleteBackground(
        c: Canvas,
        itemView: android.view.View,
        dX: Float
    ) {
        val iconDrawable = icon ?: return
        val iconMargin = (itemView.height - iconDrawable.intrinsicHeight) / 2
        val iconTop = itemView.top + (itemView.height - iconDrawable.intrinsicHeight) / 2
        val iconBottom = iconTop + iconDrawable.intrinsicHeight

        if (dX > 0) { // Swiping to the right
            var iconRight = itemView.left + iconMargin + iconDrawable.intrinsicWidth
            var iconLeft = itemView.left + iconMargin

            val magicConstraint = if (itemView.left + dX.toInt() < iconRight + iconMargin) {
                dX.toInt() - iconDrawable.intrinsicWidth - (iconMargin * 2)
            } else {
                0
            }
            iconLeft += magicConstraint
            iconRight += magicConstraint
            iconDrawable.setBounds(iconLeft, iconTop, iconRight, iconBottom)

            background.setBounds(
                itemView.left,
                itemView.top,
                itemView.left + dX.toInt(),
                itemView.bottom
            )
        } else if (dX < 0) { // Swiping to the left
            var iconRight = itemView.right - iconMargin
            var iconLeft = itemView.right - iconMargin - iconDrawable.intrinsicWidth

            val magicConstraint = if (itemView.right + dX.toInt() > iconLeft - iconMargin) {
                iconDrawable.intrinsicWidth + (iconMargin * 2) + dX.toInt()
            } else {
                0
            }
            iconLeft += magicConstraint
            iconRight += magicConstraint
            iconDrawable.setBounds(iconLeft, iconTop, iconRight, iconBottom)

            background.setBounds(
                itemView.right,
                itemView.top,
                itemView.right + dX.toInt(),
                itemView.bottom
            )
        } else { // view is unSwiped
            iconDrawable.setBounds(0, 0, 0, 0)
            background.setBounds(0, 0, 0, 0)
        }

        background.draw(c)
        iconDrawable.draw(c)
    }

    override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        val foregroundView = (viewHolder as SwipeableViewHolder).foregroundView

        if (swipeToDeleteIsEnabled) {
            drawSwipeToDeleteBackground(c, viewHolder.itemView, dX)
        }

        getDefaultUIUtil().onDraw(
            c, recyclerView, foregroundView, dX, dY, actionState, isCurrentlyActive
        )
    }

    override fun isLongPressDragEnabled(): Boolean = false

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean = false

    @Suppress("UNCHECKED_CAST")
    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
        swipeListener.onSwiped(viewHolder as ViewHolderType, direction)
    }

    override fun getSwipeVelocityThreshold(defaultValue: Float): Float {
        // Effectively disable flinging because it's too easy to accidentally perform it.
        return 1f
    }

    override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float {
        // Since flinging is disabled we reduce swipe threshold.
        return 0.35f
    }
}
