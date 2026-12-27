package dev.hyperears.hook

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isGone
import kotlin.math.ceil
import kotlin.math.roundToInt

internal fun stackModeToggles(width: Int, visibleCount: Int, widest: Int): Boolean =
    visibleCount > 1 && width / visibleCount < widest

/** Measure translated labels and the actual host switches before choosing one or two rows. */
internal class ModeToggleFooter(context: Context) : LinearLayout(context) {
    init {
        val dp = resources.displayMetrics.density
        val inset = (6 * dp).roundToInt()
        setPaddingRelative(inset, 0, inset, 0)
        visibility = View.GONE
        isBaselineAligned = false
    }

    fun applyTint(textColor: Int) {
        background = GradientDrawable().apply {
            setColor((textColor and 0x00ffffff) or 0x10000000)
            cornerRadius = 16 * resources.displayMetrics.density
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var count = 0
        var widest = 0
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (i in 0 until childCount) {
            val group = getChildAt(i) as LinearLayout
            if (group.isGone) continue
            val label = group.getChildAt(0) as TextView
            val toggle = group.getChildAt(1)
            toggle.measure(free, free)
            val text = ceil(label.paint.measureText(label.text.toString())).toInt()
            widest = maxOf(widest, text + label.paddingStart + label.paddingEnd +
                group.paddingStart + group.paddingEnd + toggle.measuredWidth)
            count++
        }
        val available = MeasureSpec.getSize(widthMeasureSpec) - paddingStart - paddingEnd
        val stack = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED ||
            stackModeToggles(available, count, widest)
        val target = if (stack) VERTICAL else HORIZONTAL
        if (orientation != target) orientation = target
        for (i in 0 until childCount) {
            val params = getChildAt(i).layoutParams as LayoutParams
            params.width = if (stack) LayoutParams.MATCH_PARENT else 0
            params.weight = if (stack) 0f else 1f
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
