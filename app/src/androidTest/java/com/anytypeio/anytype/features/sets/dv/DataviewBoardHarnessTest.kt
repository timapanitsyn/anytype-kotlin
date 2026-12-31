package com.anytypeio.anytype.features.sets.dv

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragmentInContainer
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.GeneralClickAction
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import androidx.test.espresso.action.Tap
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withTagValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anytypeio.anytype.R
import java.io.File
import org.hamcrest.Matcher
import org.hamcrest.Matchers.`is`
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Tests the integrated production Board, retaining native pointer and animation handling. */
@RunWith(AndroidJUnit4::class)
class DataviewBoardHarnessTest {
    @Test fun addButtonFollowsLastCardAndCreatesInItsColumn() = withBoard(2) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        val requests = mutableListOf<String>()
        scenario.onFragment {
            fixture = it
            it.board.onCreateInColumn = { id -> requests.add(id) }
        }
        val label = fixture.getString(com.anytypeio.anytype.core_ui.R.string.dataview_board_new_object)
        val lastCard = textBounds("Runtime card A-1")
        assertNull(visibleTextBounds(label))
        scenario.onFragment { it.board.canCreateObject = true }
        textBounds(label) { it.top >= lastCard.bottom }
        tapText(fixture, label)
        scenario.onFragment { assertEquals(listOf(it.model.columns.single().id), requests) }
    }

    @Test fun captureProjectBoardSwimlanes() = withBoard(1) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment {
            fixture = it
            it.showProjectBoardForScreenshots()
        }

        textBounds("Фитнес-клуб")
        val firstLane = textBounds("Анна Соколова")
        textBounds("Уточнить обмеры раздевалок")
        val nextLane = textBounds("Илья Волков")
        captureBoardScreen("dataview-board-expanded.png")

        tapText(fixture, "Анна Соколова")
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (visibleTextBounds("Уточнить обмеры раздевалок") == null &&
                visibleTextBounds("Илья Волков")?.let { it.top < nextLane.top } == true
            ) break
            SystemClock.sleep(50)
        }
        assertNull(visibleTextBounds("Уточнить обмеры раздевалок"))
        assertTrue(textBounds("Илья Волков").top < nextLane.top)
        captureBoardScreen("dataview-board-collapsed.png")

        val headerY = textBounds("Фитнес-клуб").centerY().toFloat()
        val board = checkDataviewMain { Rect().also { assertTrue(fixture.board.getGlobalVisibleRect(it)) } }
        perform("pan the project board horizontally", fixture) { ui, view ->
            GeneralSwipeAction(
                Swipe.SLOW,
                { floatArrayOf(board.left + board.width() * .9f, headerY) },
                { floatArrayOf(board.left + board.width() * .1f, headerY) },
                Press.FINGER
            ).perform(ui, view)
            ui.loopMainThreadForAtLeast(750)
        }
        textBounds("Офис на Ленина")
        textBounds("Согласовать схему электрики")
        assertEquals(firstLane.left, textBounds("Анна Соколова").left)
        captureBoardScreen("dataview-board-after-swipe.png")
    }

    private fun captureBoardScreen(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(instrumentation.targetContext.filesDir, name).outputStream().use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            screenshot.recycle()
        }
    }

    @Test fun objectColumnsRemainAlignedWithCollapsibleSwimlanes() = withBoard(1) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment {
            fixture = it
            it.showObjectSwimlanes()
        }

        val firstColumn = textBounds("Project A")
        val firstLane = textBounds("Team A")
        val secondLane = textBounds("Team B")
        val brief = textBounds("Runtime card brief")
        assertTrue("Column headers must be above the cards", firstColumn.bottom <= brief.top)
        assertTrue("Swimlane headers must be stacked", firstLane.bottom <= secondLane.top)
        assertTrue("Brief must be in the first swimlane", brief.bottom <= secondLane.top)

        tapText(fixture, "Team A")
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (visibleTextBounds("Runtime card brief") == null &&
                visibleTextBounds("Team B")?.let { it.top < secondLane.top } == true
            ) break
            SystemClock.sleep(50)
        }
        assertNull("A collapsed lane must hide its card", visibleTextBounds("Runtime card brief"))
        assertTrue("A collapsed lane must leave space for the next lane", textBounds("Team B").top < secondLane.top)
        textBounds("Project A")

        tapText(fixture, "Team A")
        textBounds("Runtime card brief")

        val headerY = textBounds("Project A").centerY().toFloat()
        val board = checkDataviewMain { Rect().also { assertTrue(fixture.board.getGlobalVisibleRect(it)) } }
        perform("pan from the column header to the second column", fixture) { ui, view ->
            GeneralSwipeAction(
                Swipe.SLOW,
                { floatArrayOf(board.left + board.width() * .9f, headerY) },
                { floatArrayOf(board.left + board.width() * .15f, headerY) },
                Press.FINGER
            ).perform(ui, view)
        }
        val secondColumn = textBounds("Project B")
        val pinnedLane = textBounds("Team B")
        val review = textBounds("Runtime card review")
        assertEquals("Swimlane labels must remain at the leading edge", secondLane.left, pinnedLane.left)
        assertTrue("Review must appear below its object column header", secondColumn.bottom <= review.top)
        assertTrue("Review must appear in its object column", review.left < secondColumn.right && secondColumn.left < review.right)
    }

    @Test fun longPressColumnHeaderReordersSwimlaneColumns() = withBoard(1) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment {
            fixture = it
            it.showObjectSwimlanes(canReorderColumns = true)
        }

        val firstColumn = textBounds("Project A")
        val secondColumn = textBounds("Project B")
        val dropX = firstColumn.left + fixture.px(24)
        perform("hold and drag the second column header before the first", fixture) { ui, _ ->
            pointer(
                ui, secondColumn.centerX().toFloat(), secondColumn.centerY().toFloat(),
                hold = true, dy = 0f, dx = (dropX - secondColumn.centerX()).toFloat()
            )
        }

        await(scenario) { it.columnOrders.isNotEmpty() }
        scenario.onFragment {
            assertEquals(listOf(listOf("project-b", "project-a")), it.columnOrders)
            assertEquals(0, it.persistedMoves)
            assertFalse(it.host.coordinator.isBlocked)
        }
        val reordered = textBounds("Project B") { it.left == firstColumn.left }
        val card = textBounds("Runtime card review")
        assertTrue("Cards must move with their column", card.left < reordered.right && reordered.left < card.right)
    }

    @Test fun returningToSwimlanesRestoresViewportAndCollapsedLane() = withBoard(1) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        val extraLanes = 12
        scenario.onFragment {
            fixture = it
            it.showObjectSwimlanes(extraLanes = extraLanes)
        }

        textBounds("Runtime card brief")
        val initialColumn = textBounds("Project B")
        tapText(fixture, "Team A")
        await(scenario) { it.model.collapsedLaneIds == setOf("team-a") }

        fun panColumns(toEnd: Boolean) {
            val y = textBounds("Project B").centerY().toFloat()
            perform("pan the swimlane columns", fixture) { ui, view ->
                val bounds = checkDataviewMain { Rect().also { assertTrue(view.getGlobalVisibleRect(it)) } }
                val left = bounds.left + bounds.width() * .15f
                val right = bounds.left + bounds.width() * .9f
                GeneralSwipeAction(
                    Swipe.SLOW,
                    { floatArrayOf(if (toEnd) right else left, y) },
                    { floatArrayOf(if (toEnd) left else right, y) },
                    Press.FINGER
                ).perform(ui, view)
            }
        }

        fun scrollLanes(toEnd: Boolean) {
            perform("scroll the swimlanes vertically", fixture) { ui, view ->
                val bounds = checkDataviewMain { Rect().also { assertTrue(view.getGlobalVisibleRect(it)) } }
                val x = bounds.left + bounds.width() * .55f
                val y = bounds.top + bounds.height() * (if (toEnd) .8f else .25f)
                val dy = bounds.height() * (if (toEnd) -.55f else .65f)
                pointer(ui, x, y, hold = false, dy = dy, beforeRelease = {
                    ui.loopMainThreadForAtLeast(150)
                })
            }
        }

        panColumns(toEnd = true)
        val pannedColumn = textBounds("Project B") { it.left < initialColumn.left }
        scrollLanes(toEnd = true)
        assertNull("Vertical setup must scroll beyond the first lane", visibleTextBounds("Team A"))
        val boardMiddle = checkDataviewMain {
            Rect().also { assertTrue(fixture.board.getGlobalVisibleRect(it)) }.centerY()
        }
        val (visibleCard, cardAtViewport) = (1..extraLanes).mapNotNull { number ->
            val label = "Runtime card swimlane-$number"
            visibleTextBounds(label)?.let { label to it }
        }.minByOrNull { (_, bounds) -> kotlin.math.abs(bounds.centerY() - boardMiddle) }
            ?: throw AssertionError("Vertical setup must reach cards in later lanes")

        scenario.onFragment { it.board.clear() }
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (visibleTextBounds("Project B") != null && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(16)
        }
        assertNull("Leaving the view must remove the board composition", visibleTextBounds("Project B"))
        scenario.onFragment { it.board.setBoard(it.model) }

        textBounds("Project B") { it.left == pannedColumn.left }
        textBounds(visibleCard) { it.top == cardAtViewport.top }
        panColumns(toEnd = false)
        textBounds("Project B") { it.left == initialColumn.left }
        scrollLanes(toEnd = false)
        textBounds("Team A")
        assertNull("The first lane must still be collapsed on return", visibleTextBounds("Runtime card brief"))
        tapText(fixture, "Team A")
        textBounds("Runtime card brief")
    }

    @Test fun repeatedHorizontalSwipeAcceleratesBetweenColumns() = withBoard(0) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment {
            fixture = it
            it.model = it.model.copy(columns = List(12) { index ->
                it.column(0).copy(id = "column-$index", label = "Runtime column $index")
            })
            it.board.setBoard(it.model)
            it.host.coordinator.setExpanded(false)
        }
        textBounds("Runtime column 0")
        perform("swipe again during horizontal board inertia", fixture) { ui, view ->
            val bounds = checkDataviewMain { Rect().also { assertTrue(view.getGlobalVisibleRect(it)) } }
            val x = bounds.left + bounds.width() * .75f
            val y = bounds.top + bounds.height() * .6f
            fun position(): Int = checkDataviewMain {
                requireNotNull(fixture.board.saveScrollState().getBundle(fixture.model.id)?.getBundle("row")).let {
                    val index = it.getInt("index")
                    index * fixture.px(292) + it.getInt("offset") + if (index > 0) fixture.px(16) else 0
                }
            }
            val first = flingTravel(ui, x, y, dx = -fixture.px(100).toFloat(), position = ::position)
            val second = flingTravel(ui, x, y, dx = -fixture.px(100).toFloat(), position = ::position)
            assertTrue("First horizontal swipe must fling: $first", first > fixture.px(10))
            assertTrue("Repeated horizontal swipe must accelerate, first=$first second=$second", second > first * 1.15f)
            assertEquals(fixture.host.coordinator.range, fixture.host.coordinator.offset, 0f)
            assertEquals(0, fixture.persistedMoves)
        }
    }

    @Test fun repeatedSameDirectionSwipeAcceleratesColumn() = withBoard(100) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment { fixture = it; it.host.coordinator.setExpanded(false) }
        val pitch = textBounds("Runtime card A-1").top - textBounds("Runtime card A-0").top
        assertTrue(pitch > 0)
        perform("swipe again during column inertia", fixture) { ui, view ->
            val bounds = checkDataviewMain { Rect().also { assertTrue(view.getGlobalVisibleRect(it)) } }
            val x = bounds.left + fixture.px(130).toFloat()
            val y = bounds.top + bounds.height() * .75f
            fun position(): Int = checkDataviewMain {
                requireNotNull(fixture.anchor()).let { it.getInt("index") * pitch + it.getInt("offset") }
            }
            val first = flingTravel(ui, x, y, dy = -fixture.px(100).toFloat(), position = ::position)
            val second = flingTravel(ui, x, y, dy = -fixture.px(100).toFloat(), position = ::position)
            assertTrue("First swipe must fling: $first", first > fixture.px(10))
            assertTrue("Repeated swipe must accelerate, first=$first second=$second", second > first * 1.15f)
            assertEquals(0, fixture.persistedMoves)
        }
    }

    private fun flingTravel(
        ui: UiController,
        x: Float,
        y: Float,
        dx: Float = 0f,
        dy: Float = 0f,
        position: () -> Int
    ): Int {
        val downTime = SystemClock.uptimeMillis()
        fun inject(action: Int, elapsed: Long, fraction: Float) {
            val eventTime = downTime + elapsed
            val delay = eventTime - SystemClock.uptimeMillis()
            if (delay > 0) ui.loopMainThreadForAtLeast(delay)
            // Injected events keep a stable sample period even on a busy emulator.
            val event = MotionEvent.obtain(downTime, eventTime, action, x + dx * fraction, y + dy * fraction, 0)
            try { assertTrue(ui.injectMotionEvent(event)) } finally { event.recycle() }
        }
        inject(MotionEvent.ACTION_DOWN, 0, 0f)
        for (sample in 1..6) {
            inject(MotionEvent.ACTION_MOVE, 16L * sample, sample / 6f)
        }
        // Let the last batched MOVE reach Compose and sample the drag endpoint before UP
        // can start the fling. The fixed UP timestamp preserves the velocity of the sweep.
        ui.loopMainThreadForAtLeast(20)
        val start = position()
        inject(MotionEvent.ACTION_UP, 104, 1f)
        ui.loopMainThreadForAtLeast(80)
        return position() - start
    }

    @Test fun labelLongHoldThenSwipeStillScrolls() = nonCardHoldScroll("label", count = 100)
    @Test fun gutterLongHoldThenSwipeStillScrolls() = nonCardHoldScroll("gutter", count = 100)
    @Test fun emptyReadOnlyLongHoldThenSwipeStillScrolls() = nonCardHoldScroll("empty", count = 0)
    @Test fun columnBorderLongHoldThenSwipeStillScrolls() = nonCardHoldScroll("border", count = 0)

    private fun nonCardHoldScroll(surface: String, count: Int) = withBoard(count) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment { fixture = it }
        val labelBounds = if (surface == "label") textBounds("Runtime column A") else null
        if (surface == "label") {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                java.io.File(instrumentation.targetContext.cacheDir, "dataview-board-runtime.png").outputStream().use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
        }
        perform("hold $surface then swipe", fixture) { ui, view ->
            val bounds = Rect().also { assertTrue(view.getGlobalVisibleRect(it)) }
            val x = labelBounds?.centerX()?.toFloat() ?: if (surface == "gutter") {
                bounds.left + fixture.px(8).toFloat()
            } else if (surface == "border") {
                bounds.left + fixture.px(18).toFloat()
            } else bounds.left + fixture.px(100).toFloat()
            val y = labelBounds?.centerY()?.toFloat() ?: (bounds.top + bounds.height() * .7f)
            pointer(ui, x, y, hold = true, dy = -fixture.px(100).toFloat(), afterHold = {
                assertFalse("A non-card hold must not enter drag mode", fixture.host.coordinator.isBlocked)
            })
            assertTrue("Native swipe after holding $surface must collapse the header", fixture.host.coordinator.offset > 0f)
            assertEquals(0, fixture.persistedMoves)
        }
    }

    @Test fun cardLiftFreezesHeaderAndGeometryChangeCancelsWithoutPersisting() = withBoard(100) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment { fixture = it }
        val card = textBounds("Runtime card A-0")
        perform("lift card, move it, then change host geometry", fixture) { ui, _ ->
            val initial = fixture.host.coordinator.offset
            pointer(ui, card.centerX().toFloat(), card.centerY().toFloat(), hold = true, dy = 90f,
                afterHold = {
                    assertTrue("Stationary card hold must lift", fixture.host.coordinator.isBlocked)
                }, beforeRelease = {
                    assertEquals(initial, fixture.host.coordinator.offset, 0f)
                    checkDataviewMain {
                        fixture.header.layoutParams = fixture.header.layoutParams.apply { height += fixture.px(40) }
                        fixture.host.requestLayout()
                    }
                    ui.loopMainThreadForAtLeast(64)
                    assertFalse("Geometry must cancel the lifted card", fixture.host.coordinator.isBlocked)
                })
            assertEquals(0, fixture.persistedMoves)
        }
    }

    @Test fun paginationRearmsWhenConsecutivePagesStayVisible() = withBoard(1, paginate = true) { scenario ->
        await(scenario) { it.model.columns.single().cards.size == 3 }
        scenario.onFragment { assertEquals(listOf(1, 2), it.pageRequests) }
    }

    @Test fun cardEdgeAutoscrollAndDataEmissionKeepHeaderFrozen() = withBoard(100) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment { fixture = it; it.host.coordinator.restoreProgress(.5f) }
        val card = textBounds("Runtime card A-0")
        perform("drag card to vertical autoscroll edge and cancel", fixture) { ui, view ->
            val bounds = checkDataviewMain { Rect().also { assertTrue(view.getGlobalVisibleRect(it)) } }
            val header = fixture.host.coordinator.offset
            val targetY = bounds.bottom - fixture.px(80).toFloat()
            pointer(ui, card.centerX().toFloat(), card.centerY().toFloat(), hold = true,
                dy = targetY - card.centerY(), cancelRelease = true,
                afterHold = { assertTrue(fixture.host.coordinator.isBlocked) }, beforeRelease = {
                    ui.loopMainThreadForAtLeast(400)
                    checkDataviewMain {
                        assertTrue("Controlled card autoscroll must move the active list", requireNotNull(fixture.anchor()).getInt("index") > 0)
                        fixture.model = fixture.model.copy(title = "Updated runtime board")
                        fixture.board.setBoard(fixture.model)
                    }
                    ui.loopMainThreadForAtLeast(50)
                    assertTrue("Ordinary data emission must preserve the lifted card", fixture.host.coordinator.isBlocked)
                    assertEquals(header, fixture.host.coordinator.offset, 0f)
                })
            assertFalse(fixture.host.coordinator.isBlocked)
            assertEquals(0, fixture.persistedMoves)
        }
    }

    @Test fun clearAndRecreateRestoresStableCardAfterInsertion() = restoreAfterInsertion(false)
    @Test fun pendingLoadingRetainsDeepAnchorUntilMatchingRecordsArrive() = restoreAfterInsertion(true)

    private fun restoreAfterInsertion(withPendingLoading: Boolean) = withBoard(100) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        scenario.onFragment { fixture = it }
        perform("scroll production board to a nonzero anchor", fixture) { ui, view ->
            val bounds = Rect().also { assertTrue(view.getGlobalVisibleRect(it)) }
            repeat(3) {
                pointer(ui, bounds.left + fixture.px(130).toFloat(), bounds.top + bounds.height() * .8f,
                    hold = false, dy = -bounds.height() * .55f)
                ui.loopMainThreadForAtLeast(300)
            }
        }
        var savedId: String? = null
        var savedOffset = 0
        var header = 0f
        lateinit var originalModel: com.anytypeio.anytype.presentation.sets.model.Viewer.Board
        scenario.onFragment {
            val anchor = requireNotNull(it.anchor())
            savedId = anchor.getString("id")
            assertNotNull("Fixture must reach a stable card anchor", savedId)
            savedOffset = anchor.getInt("offset")
            header = it.host.coordinator.offset
            originalModel = it.model
        }
        // LazyList's first anchor may be occluded by the sticky label. Compare a following
        // fully visible card's actual screen geometry as well as the exact stored anchor.
        val cards = originalModel.columns.single().cards
        val visibleId = cards[cards.indexOfFirst { it.objectId == savedId } + 2].objectId
        val beforeBounds = textBounds("Runtime card $visibleId")
        scenario.onFragment { it.board.clear() }
        SystemClock.sleep(100)
        if (withPendingLoading) {
            scenario.onFragment {
                it.model = originalModel.copy(columns = listOf(originalModel.columns.single().copy(
                    cards = emptyList(), count = 0, hasLoadedRecords = false)))
                it.board.setBoard(it.model)
            }
            SystemClock.sleep(150)
            scenario.onFragment { assertEquals(savedId, it.anchor()?.getString("id")) }
            scenario.onFragment {
                it.model = originalModel.copy(columns = listOf(originalModel.columns.single().copy(
                    cards = originalModel.columns.single().cards.take(2), count = 100, hasLoadedRecords = true)))
                it.board.setBoard(it.model)
            }
            SystemClock.sleep(150)
            scenario.onFragment { assertEquals(savedId, it.anchor()?.getString("id")) }
        }
        scenario.onFragment {
            val old = originalModel.columns.single()
            it.model = originalModel.copy(columns = listOf(old.copy(cards = listOf(it.card("inserted")) + old.cards, count = old.count + 1)))
            it.board.setBoard(it.model)
        }
        await(scenario) { it.anchor()?.getString("id") == savedId }
        val restoredBounds = textBounds("Runtime card $visibleId")
        assertEquals("Stable visible card must retain its physical position", beforeBounds.top, restoredBounds.top)
        scenario.onFragment {
            assertEquals(savedOffset, requireNotNull(it.anchor()).getInt("offset"))
            assertEquals(header, it.host.coordinator.offset, 0f)
        }
    }

    @Test fun tallColumnRunsUnderBottomControlsAndLastCardScrollsAboveThem() = withBoard(100) { scenario ->
        lateinit var fixture: DataviewBoardHarnessFragment
        val board = Rect()
        scenario.onFragment { fixture = it; assertTrue(it.board.getGlobalVisibleRect(board)) }
        val stripTop = board.bottom - fixture.px(88)
        // Edge to edge: a long column runs under the floating controls, so cards show in the strip.
        val deepest = visibleCardBottoms().max()
        assertTrue("cards end at $deepest, the control strip starts at $stripTop", deepest > stripTop)
        // The bottom content padding lets the last card scroll above the controls.
        scrollColumnToEnd()
        val last = textBounds("Runtime card A-99")
        assertTrue("last card ends at ${last.bottom}, the control strip starts at $stripTop", last.bottom <= stripTop)
    }

    private fun accessibilityNodes(): List<android.view.accessibility.AccessibilityNodeInfo> {
        val nodes = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
        fun collect(node: android.view.accessibility.AccessibilityNodeInfo?) {
            if (node == null) return
            nodes.add(node)
            for (index in 0 until node.childCount) collect(node.getChild(index))
        }
        collect(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow)
        return nodes
    }

    private fun android.view.accessibility.AccessibilityNodeInfo.isCard(): Boolean =
        text?.toString().orEmpty().startsWith("Runtime card ")

    /** Compose publishes its accessibility nodes lazily, so an empty first read is retried. */
    private fun visibleCardBottoms(): List<Int> {
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            val bottoms = accessibilityNodes()
                .filter { it.isVisibleToUser && it.isCard() }
                .map { Rect().also(it::getBoundsInScreen).bottom }
            if (bottoms.isNotEmpty()) return bottoms
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("No visible card accessibility nodes")
    }

    /** Pages the column down through its accessibility scroll action until it exposes no more. */
    private fun scrollColumnToEnd() {
        repeat(60) {
            val nodes = accessibilityNodes()
            fun hasCard(node: android.view.accessibility.AccessibilityNodeInfo): Boolean =
                node.isCard() || (0 until node.childCount).any { index -> node.getChild(index)?.let(::hasCard) == true }
            val list = nodes.lastOrNull { node ->
                node.actionList.any { it.id == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD } &&
                    node.className == "android.view.View" && hasCard(node) && !node.isCard()
            } ?: return
            if (!list.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            SystemClock.sleep(400)
        }
    }

    private fun textBounds(text: String, expectedBounds: (Rect) -> Boolean = { true }): Rect {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var observed: Rect?
        do {
            observed = visibleTextBounds(text)
            if (observed != null && expectedBounds(observed)) return observed
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        fun describe(node: android.view.accessibility.AccessibilityNodeInfo?, depth: Int = 0): String {
            if (node == null || depth > 12) return ""
            return "${node.className} text=${node.text} desc=${node.contentDescription} visible=${node.isVisibleToUser}\n" +
                (0 until node.childCount).joinToString("") { describe(node.getChild(it), depth + 1) }
        }
        throw AssertionError("No visible accessibility node for $text at expected bounds. Last bounds: $observed\n${describe(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow)}")
    }

    private fun visibleTextBounds(text: String): Rect? {
        // The platform text search can miss Compose's virtual accessibility descendants.
        // A placed node can keep its cached bounds after the board pans without changing its text.
        val match = accessibilityNodes().firstOrNull {
            (text in it.text?.toString().orEmpty().lines() || it.contentDescription?.toString() == text) &&
                it.refresh() && it.isVisibleToUser
        }
        return match?.let { Rect().also(it::getBoundsInScreen) }
    }

    private fun tapText(fixture: DataviewBoardHarnessFragment, text: String) {
        val bounds = textBounds(text)
        perform("tap $text", fixture) { ui, view ->
            GeneralClickAction(
                Tap.SINGLE,
                { floatArrayOf(bounds.centerX().toFloat(), bounds.centerY().toFloat()) },
                Press.FINGER
            ).perform(ui, view)
        }
    }

    private fun pointer(ui: UiController, x: Float, y: Float, hold: Boolean, dy: Float, cancelRelease: Boolean = false,
        dx: Float = 0f, afterHold: () -> Unit = {}, beforeRelease: () -> Unit = {}) {
        val downTime = SystemClock.uptimeMillis()
        fun inject(action: Int, fraction: Float) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x + dx * fraction, y + dy * fraction, 0)
            try { assertTrue(ui.injectMotionEvent(event)) } finally { event.recycle() }
        }
        inject(MotionEvent.ACTION_DOWN, 0f)
        ui.loopMainThreadForAtLeast(if (hold) ViewConfiguration.getLongPressTimeout().toLong() + 100 else 20)
        afterHold()
        for (step in 1..12) {
            ui.loopMainThreadForAtLeast(30)
            inject(MotionEvent.ACTION_MOVE, step / 12f)
        }
        beforeRelease()
        inject(if (cancelRelease) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, 1f)
        ui.loopMainThreadForAtLeast(100)
    }

    private fun perform(description: String, fixture: DataviewBoardHarnessFragment, block: (UiController, View) -> Unit) {
        performDataviewNativeAction(fixture.board, object : ViewAction {
            override fun getConstraints(): Matcher<View> = isDisplayed()
            override fun getDescription() = description
            override fun perform(uiController: UiController, view: View) = block(uiController, view)
        })
    }

    private fun withBoard(count: Int, paginate: Boolean = false, block: (FragmentScenario<DataviewBoardHarnessFragment>) -> Unit) {
        val scenario = launchFragmentInContainer<DataviewBoardHarnessFragment>(
            fragmentArgs = Bundle().apply {
                putInt(DataviewBoardHarnessFragment.ARG_COUNT, count)
                putBoolean(DataviewBoardHarnessFragment.ARG_PAGINATE, paginate)
            }, themeResId = R.style.AppTheme)
        try {
            await(scenario) { it.board.height > 0 && it.anchor() != null }
            // Keep system animations enabled, but let the activity's opening transition finish
            // before sampling physical screen coordinates or taking the fixture screenshot.
            SystemClock.sleep(500)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            block(scenario)
        } finally { scenario.close() }
    }

    private fun await(scenario: FragmentScenario<DataviewBoardHarnessFragment>, predicate: (DataviewBoardHarnessFragment) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            var ready = false
            scenario.onFragment { ready = predicate(it) }
            if (ready) return
            SystemClock.sleep(16)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Production Board fixture did not reach expected state")
    }
}
