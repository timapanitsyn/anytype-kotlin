package com.anytypeio.anytype.features.sets.dv

import android.graphics.Bitmap
import android.graphics.Rect
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.Trace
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
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.ARG_NARROW_YEAR_BOUNDARY
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.ARG_PROFILE_WEEK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.CURRENT_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.NEXT_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.PREVIOUS_TASK
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.TODAY_ID
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.UNDATED_ID
import com.anytypeio.anytype.features.sets.dv.DataviewWeekHarnessFragment.Companion.YEAR_BOUNDARY
import com.anytypeio.anytype.localization.R as Strings
import java.io.File
import java.text.FieldPosition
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
            tap(fixture, CURRENT_TASK)

            tap(fixture, Strings.string.dataview_calendar_previous_week)
            tap(fixture, PREVIOUS_TASK)

            tap(fixture, Strings.string.dataview_calendar_next_week)
            tap(fixture, CURRENT_TASK)

            tap(fixture, Strings.string.dataview_calendar_next_week)
            tap(fixture, NEXT_TASK)

            tap(fixture, Strings.string.dataview_calendar_today)
            awaitVisible(CURRENT_TASK)

            scenario.onFragment {
                assertEquals(listOf(-1, 1, 1, 0), it.navigation)
                assertEquals(listOf("layouts", "survey", "layouts", "ceiling"), it.openedCards)
            }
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

    @Test
    fun profileWeekInteractionPhases() {
        val scenario = launchFragmentInContainer<DataviewWeekHarnessFragment>(
            fragmentArgs = Bundle().apply { putBoolean(ARG_PROFILE_WEEK, true) },
            themeResId = R.style.AppTheme
        )
        val frames = WeekFrameMetrics()
        val report = mutableListOf<String>()
        try {
            lateinit var fixture: DataviewWeekHarnessFragment
            scenario.onFragment {
                fixture = it
                frames.start(it.requireActivity().window)
            }
            fun phase(name: String, action: () -> Unit) {
                frames.takeSummary()
                val cookie = report.size
                val traceName = "DataviewWeek/$name"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Trace.beginAsyncSection(traceName, cookie)
                try {
                    action()
                    instrumentation.waitForIdleSync()
                    // Allow pending frame metric deliveries to reach the worker.
                    SystemClock.sleep(250)
                } finally {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Trace.endAsyncSection(traceName, cookie)
                    report += "$name: ${frames.takeSummary()}"
                }
            }

            phase("initial record batch") {
                scenario.onFragment { it.publishNextBatch() }
                awaitVisible("Поставка 0 · $UNDATED_ID")
                awaitViewport(fixture, "initial No date") { it.columnId == UNDATED_ID }
            }
            phase("vertical swipes in No date") {
                repeat(2) { profileSwipe(fixture, 0.26f, 0.78f, 0.26f, 0.30f) }
                assertTrue((checkDataviewMain { fixture.undatedCardIndex() } ?: 0) > 0)
            }
            phase("horizontal swipes across days") {
                repeat(3) { profileSwipe(fixture, 0.88f, 0.35f, 0.12f, 0.35f) }
                profileSwipe(fixture, 0.12f, 0.35f, 0.88f, 0.35f)
                awaitViewport(fixture, "dated column after swipes") { it.index > 0 }
            }
            phase("previous week") {
                tap(fixture, Strings.string.dataview_calendar_previous_week)
                scenario.onFragment { assertEquals(listOf(-1), it.navigation) }
            }
            phase("next week") {
                tap(fixture, Strings.string.dataview_calendar_next_week)
                scenario.onFragment { assertEquals(listOf(-1, 1), it.navigation) }
            }
            phase("Today") {
                tap(fixture, Strings.string.dataview_calendar_today)
                awaitViewport(fixture, "Today") { it.columnId == TODAY_ID && abs(it.offsetPx) <= 1 }
            }
            phase("card refresh at rest") {
                scenario.onFragment { it.publishNextBatch() }
                awaitVisible("Поставка 1 · $TODAY_ID")
            }
        } finally {
            try {
                val text = report.joinToString("\n", postfix = "\n")
                Log.i("DataviewWeekHarness", text)
                File(instrumentation.targetContext.filesDir, "dataview-week-phases.txt").writeText(text)
            } finally {
                try { scenario.onFragment { frames.stop() } } finally { scenario.close() }
            }
        }
    }

    @Test
    fun captureNarrowWeekAcrossYearBoundary() {
        val scenario = launchFragmentInContainer<DataviewWeekHarnessFragment>(
            fragmentArgs = Bundle().apply { putBoolean(ARG_NARROW_YEAR_BOUNDARY, true) },
            themeResId = R.style.AppTheme
        )
        try {
            lateinit var fixture: DataviewWeekHarnessFragment
            scenario.onFragment { fixture = it }
            val locale = checkDataviewMain { fixture.board.resources.configuration.locales[0] }
            val range = DateIntervalFormat.getInstance("yMMMd", locale).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(
                DateInterval(YEAR_BOUNDARY.toEpochDay() * 86_400_000, YEAR_BOUNDARY.plusDays(6).toEpochDay() * 86_400_000),
                StringBuffer(),
                FieldPosition(0)
            ).toString()
            val periodBounds = awaitVisible(range)
            val actions = listOf(
                Strings.string.dataview_calendar_previous_week,
                Strings.string.dataview_calendar_today,
                Strings.string.dataview_calendar_next_week
            ).map { id -> awaitVisible(checkDataviewMain { fixture.board.context.getString(id) }) }
            assertTrue(actions.none { Rect.intersects(periodBounds, it) })
            captureScreen("dataview-week-narrow-year.png")
        } finally {
            scenario.close()
        }
    }

    private fun profileSwipe(fixture: DataviewWeekHarnessFragment, x1: Float, y1: Float, x2: Float, y2: Float) {
        val bounds = checkDataviewMain { Rect().also { assertTrue(fixture.board.getGlobalVisibleRect(it)) } }
        performDataviewNativeAction(fixture.board, GeneralSwipeAction(
            Swipe.SLOW,
            { floatArrayOf(bounds.left + bounds.width() * x1, bounds.top + bounds.height() * y1) },
            { floatArrayOf(bounds.left + bounds.width() * x2, bounds.top + bounds.height() * y2) },
            Press.FINGER
        ))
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
        tap(fixture, label)
    }

    private fun tap(fixture: DataviewWeekHarnessFragment, label: String) {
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

    private fun captureScreen(filename: String = "dataview-week.png") {
        instrumentation.waitForIdleSync()
        val screenshot = requireNotNull(automation.takeScreenshot())
        try {
            val file = File(instrumentation.targetContext.filesDir, filename)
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
    private val layouts = mutableListOf<Long>()
    private val draws = mutableListOf<Long>()
    private var dropped = 0
    private var missedDeadlines = 0
    private var knownDeadlines = 0
    private var window: Window? = null
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, droppedSinceLast ->
        val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val layout = metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION)
        val draw = metrics.getMetric(FrameMetrics.DRAW_DURATION)
        val deadline = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) metrics.getMetric(FrameMetrics.DEADLINE) else -1L
        synchronized(durations) {
            if (duration >= 0) durations += duration
            if (layout >= 0) layouts += layout
            if (draw >= 0) draws += draw
            dropped += droppedSinceLast
            if (deadline > 0 && duration >= 0) {
                knownDeadlines++
                if (duration > deadline) missedDeadlines++
            }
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
        fun millis(sorted: List<Long>, percentile: Double): Double? =
            sorted.getOrNull(ceil(sorted.size * percentile).toInt() - 1)?.let { it / 1e6 }
        val totals = durations.sorted()
        val layoutSamples = layouts.sorted()
        val drawSamples = draws.sorted()
        val summary = "frames=${totals.size}, p50ms=${millis(totals, 0.5)}, p95ms=${millis(totals, 0.95)}, " +
            "maxMs=${millis(totals, 1.0)}, layoutP95ms=${millis(layoutSamples, 0.95)}, " +
            "drawP95ms=${millis(drawSamples, 0.95)}, missedDeadlines=$missedDeadlines, " +
            "knownDeadlines=$knownDeadlines, droppedReports=$dropped"
        durations.clear()
        layouts.clear()
        draws.clear()
        missedDeadlines = 0
        knownDeadlines = 0
        dropped = 0
        summary
    }
}
