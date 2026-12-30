package com.anytypeio.anytype.ui.sets

import android.content.Context
import android.util.AttributeSet
import android.view.View.MeasureSpec
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import com.anytypeio.anytype.R
import kotlin.math.roundToInt

/** Keeps the editable heading full width and reflows the inline context when it cannot fit beside it. */
class InlineDataviewHeading(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val title = getChildAt(0)
        val caption = getChildAt(1)
        val hasCaption = caption.visibility != GONE
        val horizontalGap = resources.getDimensionPixelSize(R.dimen.dp_12)
        val verticalGap = (4 * resources.displayMetrics.density).roundToInt()
        val available = MeasureSpec.getSize(widthMeasureSpec) - paddingStart - paddingEnd
        val sideBySide = hasCaption && available > 0 && fitsOneRow(available, horizontalGap)

        orientation = if (sideBySide) HORIZONTAL else VERTICAL
        (title.layoutParams as LayoutParams).width = if (sideBySide) WRAP_CONTENT else MATCH_PARENT
        (caption.layoutParams as LayoutParams).apply {
            width = if (sideBySide) WRAP_CONTENT else MATCH_PARENT
            setMarginsRelative(
                if (sideBySide) horizontalGap else 0,
                if (hasCaption && !sideBySide) verticalGap else 0,
                0,
                0
            )
            // This row changes during measurement, after the parent resolved relative margins.
            resolveLayoutDirection(this@InlineDataviewHeading.layoutDirection)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun fitsOneRow(available: Int, gap: Int): Boolean {
        val width = MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST)
        val height = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val title = getChildAt(0) as TextView
        val caption = getChildAt(1) as TextView
        title.measure(width, height)
        caption.measure(width, height)
        return title.lineCount == 1 && caption.lineCount == 1 &&
            title.measuredWidth + gap + caption.measuredWidth <= available
    }
}
