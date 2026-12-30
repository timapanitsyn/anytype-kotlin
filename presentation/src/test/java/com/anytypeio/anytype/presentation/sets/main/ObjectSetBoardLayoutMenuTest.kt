package com.anytypeio.anytype.presentation.sets.main

import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.DVViewer
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.ObjectViewDetails
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.RelationFormat
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.StubDataView
import com.anytypeio.anytype.core_models.StubTitle
import com.anytypeio.anytype.core_models.primitives.RelationKey
import com.anytypeio.anytype.domain.base.Either
import com.anytypeio.anytype.presentation.sets.ObjectSetViewModel
import com.anytypeio.anytype.presentation.sets.ViewerLayoutWidgetUi
import com.anytypeio.anytype.presentation.sets.viewer.ViewerEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.stub
import org.mockito.kotlin.eq
import org.mockito.kotlin.isNull
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.verifyNoInteractions
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * ViewModel-level coverage for the Kanban (Board) layout menu:
 *  - transient menu-flag transitions of the nested "Group by" picker (open/close, dismiss
 *    precedence), which assert state only and need no middleware round-trip;
 *  - the actual viewer write path (`groupBackgroundColors`, `groupRelationKey`), seeded with a
 *    real BOARD viewer in the reducer state so [ObjectSetViewModel.onViewerLayoutWidgetAction]
 *    reaches `viewerDelegate.onEvent(ViewerEvent.UpdateView(...))`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObjectSetBoardLayoutMenuTest : ObjectSetViewModelTestSetup() {

    private val boardViewerId = "board-view"
    private val seededGroupRelationKey = "tag"

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        proceedWithDefaultBeforeTestStubbing()
    }

    /** Seeds the layout widget open on a Board viewer without a middleware round-trip. */
    private fun ObjectSetViewModel.openLayoutWidgetOnBoard() {
        viewerLayoutWidgetState.value = viewerLayoutWidgetState.value.copy(
            showWidget = true,
            viewer = boardViewerId,
            layoutType = Block.Content.DataView.Viewer.Type.BOARD
        )
    }

    /**
     * Opens the set as a Collection whose only viewer is a Kanban board, so the reducer holds a
     * real BOARD viewer that the write path can resolve. Mirrors [ObjectSetBoardSubscriptionTest].
     */
    private fun stubBoardCollection() {
        stringResourceProvider.stub {
            on { getKanbanEmptyColumnTitle() } doReturn "No value"
        }
        val boardViewer = DVViewer(
            id = boardViewerId,
            name = "Board",
            type = Block.Content.DataView.Viewer.Type.BOARD,
            sorts = emptyList(),
            filters = emptyList(),
            viewerRelations = emptyList(),
            groupRelationKey = seededGroupRelationKey
        )
        stubOpenObject(
            doc = listOf(StubTitle(), StubDataView(views = listOf(boardViewer), isCollection = true)),
            details = ObjectViewDetails(
                mapOf(root to mapOf(Relations.LAYOUT to ObjectType.Layout.COLLECTION.code.toDouble()))
            )
        )
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyList())
        }
    }

    @Test
    fun `GroupByMenu action toggles showGroupByMenu`() = runTest {
        val vm = givenViewModel()
        vm.openLayoutWidgetOnBoard()

        assertFalse(vm.viewerLayoutWidgetState.value.showGroupByMenu)

        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.GroupByMenu)
        assertTrue(vm.viewerLayoutWidgetState.value.showGroupByMenu)

        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.GroupByMenu)
        assertFalse(vm.viewerLayoutWidgetState.value.showGroupByMenu)
    }

    @Test
    fun `Dismiss closes group-by picker first, then widget`() = runTest {
        val vm = givenViewModel()
        vm.openLayoutWidgetOnBoard()
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.GroupByMenu)
        assertTrue(vm.viewerLayoutWidgetState.value.showGroupByMenu)

        // First dismiss only closes the nested group-by picker; the widget stays open.
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.Dismiss)
        assertFalse(vm.viewerLayoutWidgetState.value.showGroupByMenu)
        assertTrue(vm.viewerLayoutWidgetState.value.showWidget)

        // Second dismiss closes the whole widget.
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.Dismiss)
        assertFalse(vm.viewerLayoutWidgetState.value.showWidget)
    }

    @Test
    fun `GroupByUpdate closes the group-by picker`() = runTest {
        val vm = givenViewModel()
        vm.openLayoutWidgetOnBoard()
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.GroupByMenu)
        assertTrue(vm.viewerLayoutWidgetState.value.showGroupByMenu)

        vm.onViewerLayoutWidgetAction(
            ViewerLayoutWidgetUi.Action.GroupByUpdate(
                item = ViewerLayoutWidgetUi.State.GroupBy(
                    relationKey = RelationKey("k_tag"),
                    name = "Tag",
                    format = RelationFormat.TAG,
                    isChecked = false
                )
            )
        )
        advanceUntilIdle()

        // Selecting a relation collapses the picker back to the layout widget.
        assertFalse(vm.viewerLayoutWidgetState.value.showGroupByMenu)
    }

    @Test
    fun `grouping columns by an object property stores a local override`() = runTest {
        stubBoardCollection()
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.openLayoutWidgetOnBoard()

        vm.onViewerLayoutWidgetAction(
            ViewerLayoutWidgetUi.Action.GroupByUpdate(
                ViewerLayoutWidgetUi.State.GroupBy(
                    RelationKey("project"), "Project", RelationFormat.OBJECT, isChecked = false
                )
            )
        )
        advanceUntilIdle()

        verify(userSettingsRepository).setBoardRelation(
            argThat { contains(accountId) && contains(defaultSpace) && contains(root) && endsWith(boardViewerId) },
            eq("column"),
            eq("project")
        )
        verifyNoInteractions(viewerDelegate)
    }

    @Test
    fun `choosing and clearing a lane write only the local view setting`() = runTest {
        stubBoardCollection()
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.openLayoutWidgetOnBoard()
        val lane = ViewerLayoutWidgetUi.State.GroupBy(
            RelationKey("owner"), "Owner", RelationFormat.OBJECT, isChecked = false
        )
        vm.viewerLayoutWidgetState.value = vm.viewerLayoutWidgetState.value.copy(laneByItems = listOf(lane))

        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.LaneByMenu)
        assertTrue(vm.viewerLayoutWidgetState.value.showLaneByMenu)
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.LaneByUpdate(lane))
        advanceUntilIdle()
        assertFalse(vm.viewerLayoutWidgetState.value.showLaneByMenu)
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.LaneByUpdate(null))
        advanceUntilIdle()

        verify(userSettingsRepository).setBoardRelation(any(), eq("lane"), eq("owner"))
        verify(userSettingsRepository).setBoardRelation(any(), eq("lane"), isNull())
        verifyNoInteractions(viewerDelegate)
    }

    @Test
    fun `swapping twice changes only the local orientation setting`() = runTest {
        stubBoardCollection()
        var storedOrientation: String? = null
        userSettingsRepository.stub {
            on { getBoardRelation(any(), eq("swapped")) } doAnswer { storedOrientation }
        }
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.openLayoutWidgetOnBoard()
        vm.viewerLayoutWidgetState.value = vm.viewerLayoutWidgetState.value.copy(canSwapBoardAxes = true)

        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.SwapBoardAxes)
        advanceUntilIdle()
        storedOrientation = "true"
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.SwapBoardAxes)
        advanceUntilIdle()

        verify(userSettingsRepository).setBoardRelation(any(), eq("swapped"), eq("true"))
        verify(userSettingsRepository).setBoardRelation(any(), eq("swapped"), isNull())
        verifyNoInteractions(viewerDelegate, setObjectDetails)
    }

    @Test
    fun `card color selection is independent of grouping and can be cleared`() = runTest {
        stubBoardCollection()
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.openLayoutWidgetOnBoard()
        val color = ViewerLayoutWidgetUi.State.GroupBy(
            RelationKey("priority"), "Priority", RelationFormat.STATUS, isChecked = false
        )
        vm.viewerLayoutWidgetState.value = vm.viewerLayoutWidgetState.value.copy(cardColorByItems = listOf(color))

        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.CardColorByMenu)
        assertTrue(vm.viewerLayoutWidgetState.value.showCardColorByMenu)
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.CardColorByUpdate(color))
        advanceUntilIdle()
        assertFalse(vm.viewerLayoutWidgetState.value.showCardColorByMenu)
        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.CardColorByUpdate(null))
        advanceUntilIdle()

        verify(userSettingsRepository).setBoardRelation(any(), eq("cardColor"), eq("priority"))
        verify(userSettingsRepository).setBoardRelation(any(), eq("cardColor"), isNull())
        verifyNoInteractions(viewerDelegate, setObjectDetails)
    }

    @Test
    fun `ColorColumns action writes groupBackgroundColors to the viewer`() = runTest {
        stubBoardCollection()
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.openLayoutWidgetOnBoard()

        vm.onViewerLayoutWidgetAction(ViewerLayoutWidgetUi.Action.ColorColumns(toggled = true))
        advanceUntilIdle()

        // The toggle is persisted as a viewer update carrying groupBackgroundColors == true.
        verifyBlocking(viewerDelegate) {
            onEvent(
                argThat {
                    this is ViewerEvent.UpdateView &&
                            viewer.id == boardViewerId &&
                            viewer.groupBackgroundColors
                }
            )
        }
    }

    @Test
    fun `GroupByUpdate action writes groupRelationKey to the viewer`() = runTest {
        stubBoardCollection()
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.openLayoutWidgetOnBoard()

        vm.onViewerLayoutWidgetAction(
            ViewerLayoutWidgetUi.Action.GroupByUpdate(
                item = ViewerLayoutWidgetUi.State.GroupBy(
                    relationKey = RelationKey("k_tag"),
                    name = "Tag",
                    format = RelationFormat.TAG,
                    isChecked = false
                )
            )
        )
        advanceUntilIdle()

        // Picking a not-yet-selected relation persists it as the viewer's groupRelationKey.
        verifyBlocking(viewerDelegate) {
            onEvent(
                argThat {
                    this is ViewerEvent.UpdateView &&
                            viewer.id == boardViewerId &&
                            viewer.groupRelationKey == "k_tag"
                }
            )
        }
    }
}
