package com.anytypeio.anytype.features.sets.dv

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_ui.widgets.text.TextInputWidget
import com.anytypeio.anytype.localization.R as Strings
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InlineDataviewHeadingTest {

    @Test
    fun captionAboveTitleKeepsOrdinaryHeaderCoordinates() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val (short, long) = checkDataviewMain {
            val context = testContext(fontScale = 1f)
            val header = LayoutInflater.from(context).inflate(R.layout.layout_object_set_header, null) as ViewGroup
            val title = header.findViewById<TextInputWidget>(R.id.tvSetTitle)
            val caption = header.findViewById<TextView>(R.id.tvInlineParent)
            val description = header.findViewById<TextView>(R.id.tvSetDescription)
            header.findViewById<View>(R.id.docEmojiIconContainer).visibility = View.GONE
            header.findViewById<View>(R.id.featuredRelationsWidget).visibility = View.GONE

            val density = context.resources.displayMetrics.density
            val background = context.getColor(R.color.background_primary)
            val width = (360 * density).roundToInt()
            val captionGap = (4 * density).roundToInt()
            title.setText("Tasks")
            title.enableReadMode()
            title.isEnabled = false
            description.text = "Sprint tasks"
            description.isEnabled = false
            val shortCaption = context.getString(Strings.string.dataview_inline_parent, "Sprint 01")
            val longCaption = context.getString(
                Strings.string.dataview_inline_parent,
                "Project delivery and contractor coordination for the renovation programme"
            )

            fun verifyCaption(value: String, ellipsized: Boolean, initialTitle: Rect, initialDescription: Rect) {
                caption.text = value
                caption.visibility = View.VISIBLE
                header.layoutAt(width)
                val labelBounds = header.boundsOf(caption)
                assertEquals(1, caption.lineCount)
                assertEquals(ellipsized, caption.layout.getEllipsisCount(0) > 0)
                assertEquals(initialTitle, header.boundsOf(title))
                assertEquals(initialDescription, header.boundsOf(description))
                assertEquals(initialTitle.left, labelBounds.left)
                assertEquals(initialTitle.right, labelBounds.right)
                assertEquals(initialTitle.top, labelBounds.bottom + captionGap)
            }

            header.layoutAt(width)
            val initialTitle = header.boundsOf(title)
            val initialDescription = header.boundsOf(description)
            assertEquals(context.resources.getDimensionPixelSize(R.dimen.dp_32), initialTitle.top)
            verifyCaption(shortCaption, false, initialTitle, initialDescription)
            val shortHeader = header.capture(background)
            verifyCaption(longCaption, true, initialTitle, initialDescription)
            val longHeader = header.capture(background)
            verifyCaption(shortCaption, false, initialTitle, initialDescription)

            header.layoutDirection = View.LAYOUT_DIRECTION_RTL
            caption.visibility = View.GONE
            header.layoutAt(width)
            val rtlTitle = header.boundsOf(title)
            val rtlDescription = header.boundsOf(description)
            verifyCaption(shortCaption, false, rtlTitle, rtlDescription)
            verifyCaption(longCaption, true, rtlTitle, rtlDescription)
            caption.visibility = View.GONE
            title.enableEditMode()
            title.isEnabled = true
            header.layoutAt(width)
            assertEquals(View.GONE, caption.visibility)
            assertEquals(rtlTitle, header.boundsOf(title))
            assertEquals(rtlDescription, header.boundsOf(description))
            shortHeader to longHeader
        }

        val comparison = Bitmap.createBitmap(short.width, short.height + long.height, Bitmap.Config.ARGB_8888)
        Canvas(comparison).apply {
            drawBitmap(short, 0f, 0f, null)
            drawBitmap(long, 0f, short.height.toFloat(), null)
        }
        File(target.filesDir, "inline-headers.png").outputStream().use {
            assertTrue(comparison.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun captionHidesWithoutMovingTitleWhenCoverAndLargeFontLeaveNoRoom() = checkDataviewMain {
        val context = testContext(fontScale = 2f)
        val header = LayoutInflater.from(context).inflate(R.layout.layout_object_set_header, null) as ViewGroup
        val title = header.findViewById<TextInputWidget>(R.id.tvSetTitle)
        val caption = header.findViewById<TextView>(R.id.tvInlineParent)
        val coverAndIcon = header.findViewById<View>(R.id.coverAndIconContainer)
        val inset = header.findViewById<View>(R.id.dataviewTitleInset)
        header.findViewById<View>(R.id.cover).visibility = View.VISIBLE
        val insetHeight = context.resources.getDimensionPixelSize(R.dimen.dp_12)
        inset.layoutParams = inset.layoutParams.apply { height = insetHeight }
        val density = context.resources.displayMetrics.density
        val width = (360 * density).roundToInt()
        val description = header.findViewById<TextView>(R.id.tvSetDescription)
        title.setText("Tasks")
        description.text = "Sprint tasks"
        header.layoutAt(width)
        val initialTitle = header.boundsOf(title)
        val initialDescription = header.boundsOf(description)

        caption.text = context.getString(Strings.string.dataview_inline_parent, "Sprint 01")
        caption.visibility = View.VISIBLE
        header.layoutAt(width)

        assertEquals(View.INVISIBLE, caption.visibility)
        assertEquals(insetHeight, inset.height)
        assertEquals(initialTitle, header.boundsOf(title))
        assertEquals(initialDescription, header.boundsOf(description))
        assertEquals(initialTitle.top, header.boundsOf(coverAndIcon).bottom + insetHeight)
    }

    private fun testContext(fontScale: Float): ContextThemeWrapper {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(target.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
            this.fontScale = fontScale
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        return ContextThemeWrapper(target, R.style.AppTheme).apply {
            applyOverrideConfiguration(configuration)
        }
    }

    private fun ViewGroup.boundsOf(child: View) = Rect(0, 0, child.width, child.height).also {
        offsetDescendantRectToMyCoords(child, it)
    }

    private fun View.layoutAt(width: Int) {
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun View.capture(background: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(background)
            this@capture.draw(this)
        }
        return bitmap
    }
}
