package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import com.anytypeio.anytype.presentation.sets.BOARD_EMPTY_GROUP_ID
import com.anytypeio.anytype.presentation.sets.model.Viewer
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class BoardSwimlanesTest {
    private val source = BoardCellAddress("project-one", "team-one")
    private val target = BoardCellAddress("project-two", "team-two")
    private val card = Viewer.Board.Card("record", "Card", ObjectIcon.None, emptyList(), true)
    private val board = Viewer.Board(
        id = "board",
        title = "Board",
        columns = listOf(
            Viewer.Board.Column(source.columnId, "Project One", cards = listOf(card)),
            Viewer.Board.Column(target.columnId, "Project Two"),
            Viewer.Board.Column(BOARD_EMPTY_GROUP_ID, "No project")
        ),
        groupingKey = "project",
        laneGroupingKey = "team",
        lanes = listOf(
            Viewer.Board.Lane("team-one", "Team One", cells = mapOf(source.columnId to listOf(card))),
            Viewer.Board.Lane("team-two", "Team Two", cells = mapOf(source.columnId to listOf(card))),
            Viewer.Board.Lane(BOARD_EMPTY_GROUP_ID, "No team")
        ),
        emptyColumnId = BOARD_EMPTY_GROUP_ID
    )

    @Test
    fun `a narrow viewport lays out only intersecting columns even far into a large board`() {
        assertEquals(0..1, visibleBoardColumns(10_000, 0f, 340, 280, 12, 16))
        assertEquals(1..1, visibleBoardColumns(10_000, 296f, 300, 280, 12, 16))
        assertEquals(8000..8001, visibleBoardColumns(10_000, 8000 * 292f + 16f, 340, 280, 12, 16))
    }

    @Test
    fun `card cell keys preserve both axes including separators in IDs`() {
        val cell = BoardCellAddress("project:west", "team:one")
        assertEquals(cell, BoardCellAddress.fromLaneKey(cell.key))
    }

    @Test
    fun `the same card keeps separate clipped bounds in each cell`() {
        val drag = BoardDragState()
        val secondAppearance = source.copy(laneId = target.laneId)
        drag.cardBounds[BoardCardPosition(source.key, card.objectId)] = Rect(0f, 20f, 280f, 80f)
        drag.cardBounds[BoardCardPosition(secondAppearance.key, card.objectId)] = Rect(0f, 200f, 280f, 300f)
        drag.cardViewports[source.key] = Rect(0f, 40f, 280f, 100f)
        drag.cardViewports[secondAppearance.key] = Rect(0f, 200f, 280f, 320f)

        assertEquals(Rect(0f, 40f, 280f, 80f), drag.visibleCardBounds(source.key)[card.objectId])
        assertEquals(Rect(0f, 200f, 280f, 300f), drag.visibleCardBounds(secondAppearance.key)[card.objectId])
    }

    @Test
    fun `add requires a different assigned group on a multi value axis`() {
        val drop = BoardDrop(card.objectId, source, target, Offset.Zero)
        assertFalse(drop.canAdd(board))
        assertTrue(drop.canAdd(board.copy(canAddRows = true)))
        assertTrue(drop.canAdd(board.copy(canAddColumns = true)))
        assertFalse(drop.copy(target = target.copy(laneId = BOARD_EMPTY_GROUP_ID))
            .canAdd(board.copy(canAddRows = true)))
        assertFalse(drop.copy(source = source.copy(columnId = BOARD_EMPTY_GROUP_ID))
            .canAdd(board.copy(canAddColumns = true)))
        assertFalse(drop.copy(target = source.copy(columnId = target.columnId))
            .canAdd(board.copy(canAddRows = true)))
    }

    @Test
    fun `a pending drop requires its original cell and a live destination`() {
        val drop = BoardDrop(card.objectId, source, target, Offset.Zero)
        assertTrue(drop.isValid(board))
        assertFalse(drop.copy(target = source).isValid(board))
        assertFalse(drop.isValid(board.copy(canMove = false)))
        assertFalse(drop.isValid(board.copy(columns = board.columns.filter { it.id != target.columnId })))
        assertFalse(drop.isValid(board.copy(lanes = board.lanes.filter { it.id != source.laneId })))
    }
}
