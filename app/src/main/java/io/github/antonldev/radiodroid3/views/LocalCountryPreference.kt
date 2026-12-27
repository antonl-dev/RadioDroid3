package io.github.antonldev.radiodroid3.views

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import androidx.preference.ListPreference
import androidx.preference.PreferenceViewHolder
import io.github.antonldev.radiodroid3.CountryFlagsLoader
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.utils.LocalCountryHelper

/**
 * ListPreference for Local stations country that previews the active flag (or globe for Auto).
 */
class LocalCountryPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.dialogPreferenceStyle
) : ListPreference(context, attrs, defStyleAttr) {

    init {
        widgetLayoutResource = R.layout.preference_widget_local_country
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val preview = holder.findViewById(R.id.local_country_flag_preview) as? ImageView ?: return
        val current = value
        when {
            current == LocalCountryHelper.VALUE_NONE -> {
                preview.visibility = View.GONE
            }
            current.isNullOrBlank() || current == LocalCountryHelper.VALUE_AUTO -> {
                preview.visibility = View.VISIBLE
                preview.scaleType = ImageView.ScaleType.CENTER_INSIDE
                preview.setImageResource(R.drawable.ic_public_24dp)
                preview.imageTintList = ColorStateList.valueOf(
                    resolveThemeColor(androidx.appcompat.R.attr.colorControlNormal)
                )
            }
            else -> {
                val flagDrawable = CountryFlagsLoader.instance.getFlag(context, current)
                if (flagDrawable != null) {
                    preview.visibility = View.VISIBLE
                    preview.scaleType = ImageView.ScaleType.CENTER_CROP
                    preview.imageTintList = null
                    preview.setImageDrawable(flagDrawable)
                } else {
                    preview.visibility = View.GONE
                }
            }
        }
    }

    private fun resolveThemeColor(attr: Int): Int {
        val tv = TypedValue()
        return if (context.theme.resolveAttribute(attr, tv, true)) tv.data else Color.GRAY
    }
}
