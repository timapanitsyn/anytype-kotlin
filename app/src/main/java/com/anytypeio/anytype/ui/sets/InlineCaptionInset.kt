package com.anytypeio.anytype.ui.sets

import android.content.Context
import android.util.AttributeSet
import android.view.View.MeasureSpec
import android.widget.FrameLayout

/** Keeps the title gutter fixed and suppresses a caption that cannot fit vertically. */
class InlineCaptionInset(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val caption = getChildAt(0)
        if (caption != null && caption.visibility != GONE) {
            val unconstrainedHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            measureChildWithMargins(caption, widthMeasureSpec, 0, unconstrainedHeight, 0)
            val margins = caption.layoutParams as LayoutParams
            val occupied = caption.measuredHeight + margins.topMargin + margins.bottomMargin + paddingTop + paddingBottom
            caption.visibility = if (occupied <= MeasureSpec.getSize(heightMeasureSpec)) VISIBLE else INVISIBLE
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
