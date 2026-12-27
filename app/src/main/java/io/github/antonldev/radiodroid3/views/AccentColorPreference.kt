package io.github.antonldev.radiodroid3.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.widget.ImageView
import androidx.compose.ui.graphics.toArgb
import androidx.preference.ListPreference
import androidx.preference.PreferenceViewHolder
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.AccentColorConfig
import io.github.antonldev.radiodroid3.ui.theme.accentSwatchColors

/**
 * ListPreference for accent color that previews the active light/dark two-tone swatch on the row.
 */
class AccentColorPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.preference.R.attr.dialogPreferenceStyle
) : ListPreference(context, attrs, defStyleAttr) {

    init {
        widgetLayoutResource = R.layout.preference_widget_accent_swatch
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val preview = holder.findViewById(R.id.accent_swatch_preview) as? ImageView ?: return
        val accent = AccentColorConfig.fromPrefValue(value)
        val (lightColor, darkColor) = accentSwatchColors(accent, context)
        preview.setImageDrawable(SplitSwatchDrawable(lightColor.toArgb(), darkColor.toArgb()))
    }

    private class SplitSwatchDrawable(
        private val leftColor: Int,
        private val rightColor: Int
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = BORDER_COLOR
        }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val b = bounds
            val stroke = b.width() * BORDER_FRACTION
            strokePaint.strokeWidth = stroke
            val inset = stroke / 2f
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)

            fillPaint.color = leftColor
            canvas.drawArc(rect, LEFT_START_ANGLE, HALF_SWEEP_ANGLE, true, fillPaint)

            fillPaint.color = rightColor
            canvas.drawArc(rect, RIGHT_START_ANGLE, HALF_SWEEP_ANGLE, true, fillPaint)

            canvas.drawOval(rect, strokePaint)
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            strokePaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            strokePaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        companion object {
            private const val BORDER_COLOR = 0x55888888
            private const val BORDER_FRACTION = 0.06f
            private const val LEFT_START_ANGLE = 90f
            private const val RIGHT_START_ANGLE = -90f
            private const val HALF_SWEEP_ANGLE = 180f
        }
    }
}
