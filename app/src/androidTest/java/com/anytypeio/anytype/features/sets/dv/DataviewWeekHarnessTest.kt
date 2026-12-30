package com.anytypeio.anytype.features.sets.dv

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import android.view.accessibility.AccessibilityNodeInfo
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.espresso.action.GeneralClickAction
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.espresso.action.Tap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.ARG_DENSE_WEEK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.CURRENT_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.NEXT_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.PREVIOUS_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.TODAY_ID
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.UNDATED_ID
import com.anytypeio.anytype.localization.R as Strings
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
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

    @Test
    fun denseWeekKeepsHorizontalViewportDuringUpdatesAndNavigation() {
        val scenario = launchFragmentInContainer<DataviewWeekHarnessFragment>(
            fragmentArgs = Bundle().apply { putBoolean(ARG_DENSE_WEEK, true) },
            themeResId = R.style.AppTheme
        )
        val frames = WeekFrameMetrics()
        val samples = mutableListOf<String>()
        try {
            lateinit var fixture: DataviewWeekHarnessFragment
            scenario.onFragment {
                fixture = it
                frames.start(it.requireActivity().window)
            }
            fun measure(label: String, matches: (WeekViewport) -> Boolean = { true }): WeekViewport {
                val viewport = awaitViewport(fixture, label, matches)
                awaitVisible(checkDataviewMain { fixture.dayLabelsNear(viewport) })
                samples += "$label: $viewport; ${frames.takeSummary()}"
                return viewport
            }

            awaitVisible("Без даты")
            measure("initial No date") { it.columnId == UNDATED_ID && abs(it.offsetPx) <= 1 }

            // Deliver independent model updates while the user's swipe is in progress.
            scenario.onFragment {
                it.board.postDelayed({ it.publishNextBatch() }, 64)
                it.board.postDelayed({ it.publishNextBatch() }, 160)
            }
            val swiped = swipeAwayFromToday(fixture)
            measure("native swipes with record batches") { it == swiped }

            scenario.onFragment { it.publishNextBatch() }
            measure("stationary record batch") { it == swiped }

            tap(fixture, Strings.string.dataview_calendar_previous_week)
            measure("previous week") { it.columnId != swiped.columnId && sameSlot(it, swiped) }
            tap(fixture, Strings.string.dataview_calendar_next_week)
            measure("back to original week") { it.columnId == swiped.columnId && sameSlot(it, swiped) }
            tap(fixture, Strings.string.dataview_calendar_next_week)
            measure("next week") { it.columnId != swiped.columnId && sameSlot(it, swiped) }

            tap(fixture, Strings.string.dataview_calendar_today)
            measure("Today") { it.columnId == TODAY_ID && abs(it.offsetPx) <= 1 }
            val afterToday = swipeAwayFromToday(fixture)
            measure("native swipe after Today") { it == afterToday }
            scenario.onFragment { it.publishNextBatch() }
            measure("record batch after Today") { it == afterToday }

            scenario.onFragment { assertEquals(listOf(-1, 1, 1, 0), it.navigation) }
        } finally {
            try {
                samples += "remaining frames: ${frames.takeSummary()}"
                val report = samples.joinToString("\n", postfix = "\n")
                Log.i("DataviewWeekHarness", report)
                File(instrumentation.targetContext.filesDir, "dataview-week-performance.txt").writeText(report)
            } finally {
                try { scenario.onFragment { frames.stop() } } finally { scenario.close() }
            }
        }
    }

    private fun sameSlot(actual: WeekViewport, expected: WeekViewport): Boolean =
        actual.index == expected.index && abs(actual.offsetPx - expected.offsetPx) <= 2

    private fun swipeAwayFromToday(fixture: DataviewWeekHarnessFragment): WeekViewport {
        repeat(3) {
            val viewport = checkDataviewMain { Rect().also { assertTrue(fixture.board.getGlobalVisibleRect(it)) } }
            val y = viewport.top + viewport.height() * 0.33f
            performDataviewNativeAction(fixture.board, GeneralSwipeAction(
                Swipe.SLOW,
                { floatArrayOf(viewport.left + viewport.width() * 0.9f, y) },
                { floatArrayOf(viewport.left + viewport.width() * 0.1f, y) },
                Press.FINGER
            ))
            val position = awaitViewport(fixture, "native horizontal swipe")
            if (position.index > 1) return position
        }
        throw AssertionError("Horizontal swipes must pass the No date and Today columns")
    }

    private fun awaitViewport(fixture: DataviewWeekHarnessFragment, description: String,
        matches: (WeekViewport) -> Boolean = { true }): WeekViewport {
        var previous: WeekViewport? = null
        var stableSince = SystemClock.uptimeMillis()
        val deadline = stableSince + 5_000
        do {
            val current = checkDataviewMain { fixture.rowViewport() }
            val now = SystemClock.uptimeMillis()
            if (current != previous) stableSince = now
            if (current != null && now - stableSince >= 200 && matches(current)) return current
            previous = current
            SystemClock.sleep(32)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Week viewport did not settle on $description; observed $previous")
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

    private fun awaitVisible(label: String): Rect = awaitVisible(setOf(label))

    private fun awaitVisible(labels: Set<String>): Rect {
        fun find(node: AccessibilityNodeInfo?): Rect? {
            if (node == null) return null
            val matches = node.text?.toString().orEmpty().lines().any(labels::contains) ||
                node.contentDescription?.toString().orEmpty().lines().any(labels::contains)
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
        throw AssertionError("Week did not expose a visible accessibility node for $labels")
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

/** Observations only. Emulator frame times depend on the host load and display refresh rate. */
private class WeekFrameMetrics {
    private val worker = HandlerThread("week-frame-metrics")
    private val durations = mutableListOf<Long>()
    private var dropped = 0
    private var missedDeadlines = 0
    private var window: Window? = null
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, droppedSinceLast ->
        val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val deadline = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) metrics.getMetric(FrameMetrics.DEADLINE) else -1L
        synchronized(durations) {
            if (duration >= 0) durations += duration
            dropped += droppedSinceLast
            if (deadline > 0 && duration > deadline) missedDeadlines++
        }
    }

    fun start(window: Window) {
        worker.start()
        this.window = window
        window.addOnFrameMetricsAvailableListener(listener, Handler(worker.looper))
    }

    fun stop() {
        window?.removeOnFrameMetricsAvailableListener(listener)
        worker.quitSafely()
    }

    fun takeSummary(): String = synchronized(durations) {
        val sorted = durations.sorted()
        fun millis(percentile: Double): Double? =
            sorted.getOrNull(ceil(sorted.size * percentile).toInt() - 1)?.let { it / 1e6 }
        val summary = "frames=${sorted.size}, p50ms=${millis(0.5)}, p95ms=${millis(0.95)}, maxMs=${millis(1.0)}, " +
            "missedDeadlines=$missedDeadlines, droppedReports=$dropped"
        durations.clear()
        missedDeadlines = 0
        dropped = 0
        summary
    }
}
