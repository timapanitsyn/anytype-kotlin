package com.anytypeio.anytype.features.sets.dv

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.espresso.action.GeneralClickAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Tap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.CURRENT_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.NEXT_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.PREVIOUS_TASK
import com.anytypeio.anytype.localization.R as Strings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataviewWeekHarnessTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation by lazy { instrumentation.uiAutomation }

    @Test
    fun navigateWeeksAndCaptureCurrentWeek() {
        val scenario = launchFragmentInContainer<DataviewWeekHarnessFragment>(themeResId = R.style.AppTheme)
        try {
            lateinit var fixture: DataviewWeekHarnessFragment
            scenario.onFragment { fixture = it }
            awaitVisible(CURRENT_TASK)

            tap(fixture, Strings.string.dataview_calendar_previous_week)
            awaitVisible(PREVIOUS_TASK)

            tap(fixture, Strings.string.dataview_calendar_next_week)
            awaitVisible(CURRENT_TASK)

            tap(fixture, Strings.string.dataview_calendar_next_week)
            awaitVisible(NEXT_TASK)

            tap(fixture, Strings.string.dataview_calendar_today)
            awaitVisible(CURRENT_TASK)

            scenario.onFragment { assertEquals(listOf(-1, 1, 1, 0), it.navigation) }
            captureScreen()
        } finally {
            scenario.close()
        }
    }

    private fun tap(fixture: DataviewWeekHarnessFragment, labelId: Int) {
        val label = checkDataviewMain { fixture.board.context.getString(labelId) }
        // The icon may be a separate accessibility node inside the clickable toolbar button.
        val bounds = awaitVisible(label)
        performDataviewNativeAction(fixture.board, GeneralClickAction(
            Tap.SINGLE,
            { floatArrayOf(bounds.exactCenterX(), bounds.exactCenterY()) },
            Press.FINGER
        ))
    }

    private fun awaitVisible(label: String): Rect {
        fun find(node: AccessibilityNodeInfo?): Rect? {
            if (node == null) return null
            val matches = label in node.text?.toString().orEmpty().lines() ||
                label in node.contentDescription?.toString().orEmpty().lines()
            if (matches && node.refresh() && node.isVisibleToUser) {
                val bounds = Rect().also(node::getBoundsInScreen)
                if (!bounds.isEmpty) return bounds
            }
            for (index in 0 until node.childCount) {
                find(node.getChild(index))?.let { return it }
            }
            return null
        }

        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            find(automation.rootInActiveWindow)?.let { return it }
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Week did not expose a visible accessibility node for '$label'")
    }

    private fun captureScreen() {
        instrumentation.waitForIdleSync()
        val screenshot = requireNotNull(automation.takeScreenshot())
        try {
            val file = File(instrumentation.targetContext.filesDir, "dataview-week.png")
            file.outputStream().use { assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            screenshot.recycle()
        }
    }
}
