package com.anytypeio.anytype.features.sets.dv

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.View.MeasureSpec
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_ui.widgets.text.TextInputWidget
import com.anytypeio.anytype.localization.R as Strings
import com.anytypeio.anytype.ui.sets.InlineDataviewHeading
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
    fun nativeHeaderFitsShortOriginStacksLongOriginAndRestoresStandaloneWidth() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val (short, long) = checkDataviewMain {
            val configuration = Configuration(target.resources.configuration).apply {
                setLocale(Locale.ENGLISH)
                fontScale = 1f
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            }
            val context = ContextThemeWrapper(target, R.style.AppTheme).apply {
                applyOverrideConfiguration(configuration)
            }
            val header = LayoutInflater.from(context).inflate(R.layout.layout_object_set_header, null)
            val heading = header.findViewById<InlineDataviewHeading>(R.id.dataviewHeading)
            val title = header.findViewById<TextInputWidget>(R.id.tvSetTitle)
            val caption = header.findViewById<TextView>(R.id.tvInlineParent)
            header.findViewById<View>(R.id.docEmojiIconContainer).visibility = View.GONE
            header.findViewById<View>(R.id.tvSetDescription).visibility = View.GONE
            header.findViewById<View>(R.id.featuredRelationsWidget).visibility = View.GONE

            val density = context.resources.displayMetrics.density
            val background = context.getColor(R.color.background_primary)
            val width = (360 * density).roundToInt()
            val horizontalGap = context.resources.getDimensionPixelSize(R.dimen.dp_12)
            val verticalGap = (4 * density).roundToInt()
            title.setText("Tasks")
            title.enableReadMode()
            title.isEnabled = false
            caption.visibility = View.VISIBLE
            val shortCaption = context.getString(Strings.string.dataview_inline_parent, "Sprint 01")
            val longCaption = context.getString(
                Strings.string.dataview_inline_parent,
                "Project delivery and contractor coordination for the renovation programme"
            )

            fun assertHorizontal(direction: Int) {
                caption.text = shortCaption
                header.layoutAt(width)
                assertEquals(LinearLayout.HORIZONTAL, heading.orientation)
                assertEquals(1, caption.lineCount)
                if (direction == View.LAYOUT_DIRECTION_RTL) {
                    assertEquals(caption.right + horizontalGap, title.left)
                } else {
                    assertEquals(title.right + horizontalGap, caption.left)
                }
                assertEquals(title.top + title.baseline, caption.top + caption.baseline)
                assertTrue(caption.left >= 0 && caption.right <= heading.width)
            }

            fun assertVertical() {
                caption.text = longCaption
                header.layoutAt(width)
                assertEquals(LinearLayout.VERTICAL, heading.orientation)
                assertEquals(2, caption.lineCount)
                assertEquals(heading.width, title.width)
                assertEquals(title.bottom + verticalGap, caption.top)
                assertEquals(title.left, caption.left)
                assertEquals(heading.width, caption.width)
            }

            heading.layoutDirection = View.LAYOUT_DIRECTION_LTR
            assertHorizontal(View.LAYOUT_DIRECTION_LTR)
            val shortHeader = header.capture(background)
            assertVertical()
            val longHeader = header.capture(background)
            assertHorizontal(View.LAYOUT_DIRECTION_LTR)

            heading.layoutDirection = View.LAYOUT_DIRECTION_RTL
            assertHorizontal(View.LAYOUT_DIRECTION_RTL)
            assertVertical()
            assertHorizontal(View.LAYOUT_DIRECTION_RTL)

            caption.visibility = View.GONE
            title.enableEditMode()
            title.isEnabled = true
            header.layoutAt(width)

            assertEquals(LinearLayout.VERTICAL, heading.orientation)
            assertEquals(View.GONE, caption.visibility)
            assertEquals(heading.width, title.width)
            assertEquals(title.height, heading.height)
            assertTrue(title.isEnabled)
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
