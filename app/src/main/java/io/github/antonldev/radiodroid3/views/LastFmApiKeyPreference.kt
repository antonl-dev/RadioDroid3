package io.github.antonldev.radiodroid3.views

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceViewHolder
import io.github.antonldev.radiodroid3.R

/**
 * EditTextPreference for the Last.fm API key that displays verification status,
 * a shimmer indicator while checking, and a refresh button to re-verify.
 */
class LastFmApiKeyPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.editTextPreferenceStyle
) : EditTextPreference(context, attrs, defStyleAttr) {

    sealed class VerificationState {
        data object Empty : VerificationState()
        data object Checking : VerificationState()
        data object Valid : VerificationState()
        data class Error(val message: String) : VerificationState()
    }

    var verificationState: VerificationState = VerificationState.Empty
        set(value) {
            field = value
            summary = when (value) {
                VerificationState.Empty -> context.getString(R.string.settings_lastfm_api_key_desc)
                VerificationState.Checking -> context.getString(R.string.settings_lastfm_verifying)
                VerificationState.Valid -> context.getString(R.string.settings_lastfm_valid)
                is VerificationState.Error -> value.message
            }
            notifyChanged()
        }

    var onRefreshClick: (() -> Unit)? = null

    private var defaultSummaryColors: ColorStateList? = null
    private var shimmerAnimator: ObjectAnimator? = null

    init {
        widgetLayoutResource = R.layout.preference_widget_lastfm_status
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        val summaryView = holder.findViewById(android.R.id.summary) as? TextView
        if (summaryView != null) {
            if (defaultSummaryColors == null) {
                defaultSummaryColors = summaryView.textColors
            }
            when (verificationState) {
                VerificationState.Valid -> summaryView.setTextColor(validGreenColor())
                is VerificationState.Error -> summaryView.setTextColor(errorColor())
                VerificationState.Empty, VerificationState.Checking -> {
                    defaultSummaryColors?.let(summaryView::setTextColor)
                }
            }
        }

        val shimmerView = holder.findViewById(R.id.lastfm_shimmer)
        val statusIcon = holder.findViewById(R.id.lastfm_status_icon) as? ImageView
        val refreshButton = holder.findViewById(R.id.lastfm_refresh_button) as? ImageButton

        shimmerAnimator?.cancel()
        shimmerAnimator = null

        when (verificationState) {
            VerificationState.Empty -> {
                shimmerView?.visibility = View.GONE
                statusIcon?.visibility = View.GONE
                refreshButton?.visibility = View.GONE
            }
            VerificationState.Checking -> {
                shimmerView?.visibility = View.VISIBLE
                shimmerView?.let { startShimmer(it) }
                statusIcon?.visibility = View.GONE
                refreshButton?.visibility = View.GONE
            }
            VerificationState.Valid -> {
                shimmerView?.visibility = View.GONE
                statusIcon?.apply {
                    visibility = View.VISIBLE
                    setImageResource(R.drawable.ic_check_circle_24dp)
                    imageTintList = ColorStateList.valueOf(validGreenColor())
                }
                bindRefreshButton(refreshButton)
            }
            is VerificationState.Error -> {
                shimmerView?.visibility = View.GONE
                statusIcon?.apply {
                    visibility = View.VISIBLE
                    setImageResource(R.drawable.ic_error_outline_24dp)
                    imageTintList = ColorStateList.valueOf(errorColor())
                }
                bindRefreshButton(refreshButton)
            }
        }
    }

    private fun bindRefreshButton(button: ImageButton?) {
        if (button == null) return
        button.visibility = View.VISIBLE
        button.imageTintList = ColorStateList.valueOf(resolveThemeColor(androidx.appcompat.R.attr.colorControlNormal))
        button.setOnClickListener { onRefreshClick?.invoke() }
    }

    private fun startShimmer(view: View) {
        shimmerAnimator = ObjectAnimator.ofFloat(view, View.ALPHA, SHIMMER_MIN_ALPHA, 1f).apply {
            duration = SHIMMER_DURATION_MS
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun validGreenColor(): Int {
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (isNight) Color.parseColor("#81C784") else Color.parseColor("#2E7D32")
    }

    private fun errorColor(): Int {
        val tv = TypedValue()
        return if (context.theme.resolveAttribute(androidx.appcompat.R.attr.colorError, tv, true)) {
            tv.data
        } else {
            Color.parseColor("#D32F2F")
        }
    }

    private fun resolveThemeColor(attr: Int): Int {
        val tv = TypedValue()
        return if (context.theme.resolveAttribute(attr, tv, true)) {
            tv.data
        } else {
            Color.GRAY
        }
    }

    companion object {
        private const val SHIMMER_MIN_ALPHA = 0.25f
        private const val SHIMMER_DURATION_MS = 550L
    }
}
