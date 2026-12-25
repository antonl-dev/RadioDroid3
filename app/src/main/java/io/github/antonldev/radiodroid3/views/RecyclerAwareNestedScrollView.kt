package io.github.antonldev.radiodroid3.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.OverScroller
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

class RecyclerAwareNestedScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : NestedScrollView(context, attrs, defStyleAttr) {

    private val mScroller: OverScroller? = fetchOverScroller()
    @JvmField
    var isFling: Boolean = false

    override fun fling(velocityY: Int) {
        super.fling(velocityY)

        if (childCount > 0) {
            postInvalidateOnAnimation()
            isFling = true
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)

        if (isFling) {
            val atBottom = t == (getChildAt(0).measuredHeight - measuredHeight)
            if (abs(t - oldt) <= FLING_STOP_DELTA_PX || t == 0 || atBottom) {
                isFling = false
                mScroller?.abortAnimation()
            }
        }
    }

    private fun shouldInterceptNestedScroll(rv: RecyclerView, delta: Float): Boolean {
        return (delta < 0f && isRvScrolledToTop(rv)) || (delta > 0f && !isNsvScrolledToBottom(this))
    }

    override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray, type: Int) {
        val rv = target as RecyclerView
        if (shouldInterceptNestedScroll(rv, dy.toFloat())) {
            scrollBy(0, dy)
            consumed[1] = dy
            return
        }
        super.onNestedPreScroll(target, dx, dy, consumed, type)
    }

    override fun onNestedPreFling(target: View, velX: Float, velY: Float): Boolean {
        val rv = target as RecyclerView
        if (shouldInterceptNestedScroll(rv, velY)) {
            fling(velY.toInt())
            return true
        }
        return super.onNestedPreFling(target, velX, velY)
    }

    private fun fetchOverScroller(): OverScroller? {
        return try {
            val fs = this.javaClass.superclass?.getDeclaredField("mScroller") ?: return null
            fs.isAccessible = true
            fs.get(this) as? OverScroller
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val FLING_STOP_DELTA_PX = 3

        private fun isNsvScrolledToBottom(nsv: NestedScrollView): Boolean {
            return !nsv.canScrollVertically(1)
        }

        private fun isRvScrolledToTop(rv: RecyclerView): Boolean {
            val lm = rv.layoutManager as LinearLayoutManager
            return lm.findFirstVisibleItemPosition() == 0 &&
                (lm.findViewByPosition(0)?.top == 0)
        }
    }
}
