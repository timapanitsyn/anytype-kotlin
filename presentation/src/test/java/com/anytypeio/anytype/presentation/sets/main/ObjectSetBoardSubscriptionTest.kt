package com.anytypeio.anytype.presentation.sets.main

import com.anytypeio.anytype.core_models.Block
import com.anytypeio.anytype.core_models.DVViewer
import com.anytypeio.anytype.core_models.DataViewGroup
import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.ObjectViewDetails
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Payload
import com.anytypeio.anytype.core_models.RelationFormat
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.StubDataView
import com.anytypeio.anytype.core_models.StubRelationObject
import com.anytypeio.anytype.core_models.StubTitle
import com.anytypeio.anytype.domain.base.Either
import com.anytypeio.anytype.domain.base.Resultat
import com.anytypeio.anytype.domain.library.StoreSearchParams
import com.anytypeio.anytype.presentation.sets.BOARD_EMPTY_GROUP_ID
import com.anytypeio.anytype.presentation.relations.ObjectSetConfig
import com.anytypeio.anytype.presentation.sets.DataViewViewState
import com.anytypeio.anytype.presentation.sets.ViewEditAction
import com.anytypeio.anytype.presentation.sets.model.Viewer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.verifyNoInteractions
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * ViewModel-level coverage for the Kanban board subscription lifecycle (review H1) and the
 * drag write-gating (review M3).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObjectSetBoardSubscriptionTest : ObjectSetViewModelTestSetup() {

    private val groupRelationKey = "tag"
    private val boardViewerId = "board-view"

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        proceedWithDefaultBeforeTestStubbing()
    }

    /** Opens the set as a Collection whose only viewer is a Kanban board grouped by [groupRelationKey]. */
    private fun stubBoardCollection() {
        stringResourceProvider.stub {
            on { getKanbanEmptyColumnTitle() } doReturn "No value"
            on { getUntitledObjectTitle() } doReturn "Untitled"
        }
        val boardViewer = DVViewer(
            id = boardViewerId,
            name = "Board",
            type = Block.Content.DataView.Viewer.Type.BOARD,
            sorts = emptyList(),
            filters = emptyList(),
            viewerRelations = emptyList(),
            groupRelationKey = groupRelationKey
        )
        stubOpenObject(
            doc = listOf(StubTitle(), StubDataView(views = listOf(boardViewer), isCollection = true)),
            details = ObjectViewDetails(
                mapOf(root to mapOf(Relations.LAYOUT to ObjectType.Layout.COLLECTION.code.toDouble()))
            )
        )
    }

    @Test
    fun `re-subscribes to board groups after a background-foreground cycle (H1)`() = runTest {
        stubBoardCollection()
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyList())
        }

        val vm = givenViewModel()

        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        vm.onStop()
        advanceUntilIdle()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // Once per onStart: the subscription must be re-established after onStop, not frozen
        // by a surviving distinctUntilChanged cache.
        verify(boardGroupSubscriptionContainer, times(2)).observe(any())
    }

    @Test
    fun `does not write a board card move while groups are not loaded (M3)`() = runTest {
        stubBoardCollection()
        // observe() emits an empty group set, so boardGroups stays empty (no columns rendered).
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyList())
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        vm.onBoardCardDropped(cardId = "card-1", sourceColumnId = "src", targetColumnId = "tgt")
        advanceUntilIdle()

        // No authoritative group ids yet → the move must be refused, not written with an
        // unresolved column id.
        verifyNoInteractions(setObjectDetails)
    }

    @Test
    fun `board is driven by per-column record subscriptions once groups load (H3)`() = runTest {
        stubBoardCollection()
        // Groups load → per-column record subscriptions should be started.
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")))
            )
        }
        boardRecordsSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyMap())
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // The board sources its cards from per-column subscriptions (not the flat 50-record
        // window, which is gated off for boards).
        verify(boardRecordsSubscriptionContainer, atLeastOnce()).observe(any())
    }

    @Test
    fun `load more grows the requested column's subscription`() = runTest {
        val vm = givenViewModel()

        vm.onBoardColumnLoadMore("g1")

        verify(boardRecordsSubscriptionContainer).loadMore("g1", ObjectSetConfig.DEFAULT_LIMIT)
    }

    @Test
    fun `tag board without rows subscribes to one membership column per tag and stores order locally`() = runTest {
        stubBoardCollection()
        givenGroupRelationFormat(RelationFormat.TAG)
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup("legacy-combination", DataViewGroup.Value.Tag(listOf("tag1", "tag2"))))
            )
        }
        boardRecordsSubscriptionContainer.stub { on { observe(any()) } doReturn flowOf(emptyMap()) }
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        verify(boardRecordsSubscriptionContainer, atLeastOnce()).observe(argThat {
            columns.map { it.columnId }.toSet() == setOf(BOARD_EMPTY_GROUP_ID, "tag1", "tag2") &&
                columns.filterNot { it.columnId == BOARD_EMPTY_GROUP_ID }.all {
                    val filter = it.filters.singleOrNull()
                    filter?.condition == DVFilterCondition.IN && filter.value == listOf(it.columnId)
                }
        })
        val state = assertIs<DataViewViewState.Collection.Default>(vm.currentViewer.value)
        val board = assertIs<Viewer.Board>(state.viewer)
        assertTrue(board.canAddColumns)
        assertTrue(board.lanes.isEmpty())
        val ordered = listOf("tag2", "tag1", BOARD_EMPTY_GROUP_ID)

        vm.onBoardColumnsReordered(board, ordered)
        advanceUntilIdle()

        verify(userSettingsRepository).setBoardGroupIds(
            argThat { contains(accountId) && contains(defaultSpace) && contains(root) && contains(boardViewerId) && contains(groupRelationKey) },
            eq("order"),
            eq(ordered)
        )
        verifyNoInteractions(updateDataViewGroupOrder, setObjectDetails)
    }

    @Test
    fun `native status column order writes the synced view groups`() = runTest {
        stubBoardCollection()
        givenGroupRelationFormat(RelationFormat.STATUS)
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(
                    DataViewGroup(BOARD_EMPTY_GROUP_ID, DataViewGroup.Value.Empty),
                    DataViewGroup("status1", DataViewGroup.Value.Status("option1")),
                    DataViewGroup("status2", DataViewGroup.Value.Status("option2"))
                )
            )
        }
        boardRecordsSubscriptionContainer.stub { on { observe(any()) } doReturn flowOf(emptyMap()) }
        updateDataViewGroupOrder.stub {
            onBlocking { async(any()) } doReturn Resultat.Success(Payload(context = root, events = emptyList()))
        }
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()
        val board = (vm.currentViewer.value as DataViewViewState.Collection.Default).viewer as Viewer.Board
        val ordered = listOf("status2", BOARD_EMPTY_GROUP_ID, "status1")

        vm.onBoardColumnsReordered(board, ordered)
        advanceUntilIdle()

        verifyBlocking(updateDataViewGroupOrder) {
            async(argThat {
                ctx == root && groupOrder.viewId == boardViewerId &&
                    groupOrder.viewGroups.map { it.groupId } == ordered &&
                    groupOrder.viewGroups.map { it.index } == listOf(0, 1, 2)
            })
        }
        verify(userSettingsRepository, never()).setBoardGroupIds(any(), any(), any())
    }

    @Test
    fun `row collapse restores the local preference after reopening`() = runTest {
        stubBoardCollection()
        givenGroupRelationFormat(RelationFormat.STATUS)
        storeOfRelations.merge(listOf(StubRelationObject(key = "owner", format = RelationFormat.OBJECT)))
        var stored: List<String> = emptyList()
        userSettingsRepository.stub {
            on { getBoardRelation(any(), eq("lane")) } doReturn "owner"
            on { getBoardGroupIds(any(), eq("collapsed")) } doAnswer { stored }
        }
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup("status1", DataViewGroup.Value.Status("option1")))
            )
        }
        boardRecordsSubscriptionContainer.stub { on { observe(any()) } doReturn flowOf(emptyMap()) }
        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        fun currentBoard() = (vm.currentViewer.value as DataViewViewState.Collection.Default).viewer as Viewer.Board

        vm.onBoardLaneCollapsedChanged(currentBoard(), BOARD_EMPTY_GROUP_ID, collapsed = true)
        advanceUntilIdle()
        verify(userSettingsRepository).setBoardGroupIds(
            argThat { contains(accountId) && contains(defaultSpace) && contains(root) && contains(boardViewerId) &&
                contains(groupRelationKey) && contains("owner") },
            eq("collapsed"),
            eq(listOf(BOARD_EMPTY_GROUP_ID))
        )
        stored = listOf(BOARD_EMPTY_GROUP_ID)
        vm.onStop()
        advanceUntilIdle()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        assertEquals(setOf(BOARD_EMPTY_GROUP_ID), currentBoard().collapsedLaneIds)
        verifyNoInteractions(updateDataViewGroupOrder, setObjectDetails)
    }

    @Test
    fun `view-type picker offers Kanban when the flag is on`() = runTest {
        val vm = givenViewModel()
        advanceUntilIdle()

        vm.onViewerEditWidgetAction(ViewEditAction.Layout(id = "view-1"))

        assertTrue(vm.viewerLayoutWidgetState.value.kanbanEnabled)
    }

    @Test
    fun `view-type picker hides Kanban when the flag is off`() = runTest {
        userSettingsRepository.stub { on { observeKanbanEnabled() } doReturn flowOf(false) }
        val vm = givenViewModel()
        advanceUntilIdle()

        vm.onViewerEditWidgetAction(ViewEditAction.Layout(id = "view-1"))

        assertFalse(vm.viewerLayoutWidgetState.value.kanbanEnabled)
    }

    @Test
    fun `board is inert when the experimental Kanban flag is off`() = runTest {
        // Override the default (enabled) stub: Kanban experimental flag is off.
        userSettingsRepository.stub { on { observeKanbanEnabled() } doReturn flowOf(false) }
        stubBoardCollection()

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // No board group/record subscriptions are started for a BOARD view while the flag is off.
        verify(boardGroupSubscriptionContainer, never()).observe(any())
        verify(boardRecordsSubscriptionContainer, never()).observe(any())
    }

    @Test
    fun `cancels the removed column's backend subscription when the group set shrinks`() = runTest {
        stubBoardCollection()
        val groupsFlow = MutableStateFlow(
            listOf(
                DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")),
                DataViewGroup(id = "g2", value = DataViewGroup.Value.Status("opt2"))
            )
        )
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn groupsFlow
        }
        boardRecordsSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyMap())
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // The g2 group disappears (e.g. its option was deleted) while the board stays open.
        groupsFlow.value = listOf(DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")))
        advanceUntilIdle()

        // The stale column's backend subscription must be cancelled, not left streaming on the
        // middleware until the session ends.
        verifyBlocking(boardRecordsSubscriptionContainer) {
            unsubscribe(listOf("$root-board-records-g2"))
        }
    }

    @Test
    fun `an all-empty board renders its columns instead of the generic no-items state`() = runTest {
        stubBoardCollection()
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")))
            )
        }
        boardRecordsSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyMap())
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // Groups are loaded but every column has zero cards: the board must render its columns
        // (with the per-column "New" affordance), not collapse to the generic NoItems screen.
        val state = vm.currentViewer.value
        assertTrue(
            state is DataViewViewState.Collection.Default,
            "Expected Default board state but was $state"
        )
        val viewer = (state as DataViewViewState.Collection.Default).viewer
        assertTrue(viewer is Viewer.Board)
        assertTrue((viewer as Viewer.Board).columns.isNotEmpty())
    }

    @Test
    fun `a board renders the loading state until its groups arrive`() = runTest {
        stubBoardCollection()
        // The group subscription never emits: columns are unknown, not known-empty.
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn emptyFlow()
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        assertTrue(
            vm.currentViewer.value is DataViewViewState.Init,
            "Expected Init while groups load but was ${vm.currentViewer.value}"
        )
    }

    @Test
    fun `column headers follow live option changes`() = runTest {
        stubBoardCollection()
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")))
            )
        }
        boardRecordsSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(emptyMap())
        }
        val optionsFlow = MutableStateFlow(
            listOf(
                ObjectWrapper.Basic(
                    mapOf(
                        Relations.ID to "opt1",
                        Relations.NAME to "Backlog",
                        Relations.RELATION_OPTION_COLOR to "red"
                    )
                )
            )
        )
        storelessSubscriptionContainer.stub {
            on { subscribe(any<StoreSearchParams>()) } doReturn optionsFlow
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        fun columnLabel(): String? {
            val state = vm.currentViewer.value as? DataViewViewState.Collection.Default
            val board = state?.viewer as? Viewer.Board
            return board?.columns?.firstOrNull { it.id == "g1" }?.label
        }

        assertEquals("Backlog", columnLabel())

        // The option is renamed while the board is open (e.g. from another device or the
        // relation editor); the column header must follow without reopening the board.
        optionsFlow.value = listOf(
            ObjectWrapper.Basic(
                mapOf(
                    Relations.ID to "opt1",
                    Relations.NAME to "Done",
                    Relations.RELATION_OPTION_COLOR to "blue"
                )
            )
        )
        advanceUntilIdle()

        assertEquals("Done", columnLabel())
    }

    @Test
    fun `a failing group subscription surfaces the error state`() = runTest {
        stubBoardCollection()
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flow { throw IllegalStateException("backend down") }
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // A dead group subscription means the board can never populate: show an explicit
        // error instead of an eternal loading/empty board.
        assertTrue(
            vm.currentViewer.value is DataViewViewState.Error,
            "Expected Error state but was ${vm.currentViewer.value}"
        )
    }

    @Test
    fun `a failing record subscription surfaces the error state`() = runTest {
        stubBoardCollection()
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")))
            )
        }
        boardRecordsSubscriptionContainer.stub {
            on { observe(any()) } doReturn flow { throw IllegalStateException("backend down") }
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        assertTrue(
            vm.currentViewer.value is DataViewViewState.Error,
            "Expected Error state but was ${vm.currentViewer.value}"
        )
    }

    @Test
    fun `a cross-column move persists the drop position in the target column`() = runTest {
        stubBoardCollection()
        boardGroupSubscriptionContainer.stub {
            on { observe(any()) } doReturn flowOf(
                listOf(DataViewGroup(id = "g1", value = DataViewGroup.Value.Status("opt1")))
            )
        }
        boardRecordsSubscriptionContainer.stub { on { observe(any()) } doReturn flowOf(emptyMap()) }
        setObjectDetails.stub {
            onBlocking { invoke(any()) } doReturn Either.Right(Payload(context = root, events = emptyList()))
        }
        setDataViewObjectOrder.stub {
            onBlocking { async(any()) } doReturn Resultat.Success(Payload(context = root, events = emptyList()))
        }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        vm.onBoardCardDropped(
            cardId = "card-1",
            sourceColumnId = "g0",
            targetColumnId = "g1",
            targetOrderedIds = listOf("x", "card-1")
        )
        advanceUntilIdle()

        // Relation move + an order write that places the card at the drop position.
        verifyBlocking(setDataViewObjectOrder) { async(any()) }
    }

    //region DROID-4555: grouping properties the backend cannot group by

    /** Merges the board's grouping property into the relation store with [format]. */
    private suspend fun givenGroupRelationFormat(format: RelationFormat) {
        storeOfRelations.merge(
            listOf(StubRelationObject(key = groupRelationKey, format = format))
        )
    }

    @Test
    fun `does not ask the backend to group by a property it cannot group by`() = runTest {
        stubBoardCollection()
        // A board configured on another client can carry any relation as its grouping property,
        // but the backend grouper only handles Status/Tag/Checkbox and rejects the rest with
        // "get grouper: unsupported relation format".
        givenGroupRelationFormat(RelationFormat.NUMBER)

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        verify(boardGroupSubscriptionContainer, never()).observe(any())
    }

    @Test
    fun `board grouped by an ungroupable property asks for a grouping property`() = runTest {
        stubBoardCollection()
        givenGroupRelationFormat(RelationFormat.NUMBER)

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        // The actionable hint, not the opaque subscription error the refused request would leave.
        val state = vm.currentViewer.value
        assertTrue(
            state is DataViewViewState.Collection.NoItems && state.isBoardGroupByRequired,
            "Expected Collection.NoItems(isBoardGroupByRequired=true) but was $state"
        )
    }

    @Test
    fun `still groups by a supported property`() = runTest {
        stubBoardCollection()
        givenGroupRelationFormat(RelationFormat.TAG)
        boardGroupSubscriptionContainer.stub { on { observe(any()) } doReturn flowOf(emptyList()) }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        verify(boardGroupSubscriptionContainer, atLeastOnce()).observe(any())
    }

    @Test
    fun `groups optimistically while the property's format is still unknown`() = runTest {
        stubBoardCollection()
        // storeOfRelations deliberately left empty: the format resolves asynchronously, and
        // refusing on an unresolved one would strand a perfectly valid board on the first verdict.
        boardGroupSubscriptionContainer.stub { on { observe(any()) } doReturn flowOf(emptyList()) }

        val vm = givenViewModel()
        vm.onStart(view = boardViewerId)
        advanceUntilIdle()

        verify(boardGroupSubscriptionContainer, atLeastOnce()).observe(any())
    }

    //endregion
}
