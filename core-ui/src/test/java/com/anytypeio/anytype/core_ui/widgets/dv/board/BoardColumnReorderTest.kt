package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoardColumnReorderTest {
    private val columns = listOf("a", "b", "c", "d", "e")

    @Test
    fun `dragging past the last measured header retains later offscreen columns`() {
        val measured = mapOf("c" to Rect(20f, 0f, 120f, 40f), "d" to Rect(130f, 0f, 200f, 40f))

        assertEquals(BoardColumnInsertion("d", before = false), columnInsertion(columns, measured, "a", 190f, false))
        assertEquals(listOf("b", "c", "d", "a", "e"),
            reorderedBoardColumns(columns, "a", BoardColumnInsertion("d", before = false)))
    }

    @Test
    fun `dropping on a measured midpoint moves the source toward the target`() {
        val measured = mapOf("c" to Rect(0f, 0f, 100f, 40f))

        assertEquals(BoardColumnInsertion("c", before = false), columnInsertion(columns, measured, "b", 50f, false))
        assertEquals(BoardColumnInsertion("c", before = true), columnInsertion(columns, measured, "d", 50f, false))
    }

    @Test
    fun `drag before a column follows physical right in right to left layout`() {
        val measured = mapOf("c" to Rect(80f, 0f, 180f, 40f), "d" to Rect(0f, 0f, 70f, 40f))

        assertEquals(BoardColumnInsertion("c", before = true), columnInsertion(columns, measured, "e", 135f, true))
        assertEquals(BoardColumnInsertion("d", before = false), columnInsertion(columns, measured, "a", 25f, true))
    }

    @Test
    fun `column auto scroll starts toward either physical edge and stops on reversal`() {
        for (physicalEdge in listOf(-1, 1)) {
            val state = BoardColumnDragState()
            state.start("b", Offset(50f + physicalEdge * 45f, 20f))

            state.move(Offset(-physicalEdge * 3f, 0f), 100, 20f)
            assertEquals(0, state.edgeDirection)
            state.move(Offset(0f, 1f), 100, 20f)
            assertEquals(0, state.edgeDirection)

            state.move(Offset(physicalEdge * 2f, 0f), 100, 20f)
            assertEquals(physicalEdge, state.edgeDirection)
            state.move(Offset.Zero, 100, 20f)
            assertEquals(physicalEdge, state.edgeDirection)

            state.move(Offset(-physicalEdge * 2f, 0f), 100, 20f)
            assertEquals(0, state.edgeDirection)
        }
    }

    @Test
    fun `moving toward adjacent header and back leaves original order intact`() {
        assertNull(reorderedBoardColumns(columns, "c", BoardColumnInsertion("b", before = false)))
        assertNull(reorderedBoardColumns(columns, "c", BoardColumnInsertion("d", before = true)))
        assertNull(reorderedBoardColumns(columns, "missing", BoardColumnInsertion("b", before = false)))
    }

    @Test
    fun `menu moves only to existing adjacent slots`() {
        assertNull(shiftedBoardColumns(columns, "a", -1))
        assertNull(shiftedBoardColumns(columns, "e", 1))
        assertEquals(listOf("a", "c", "b", "d", "e"), shiftedBoardColumns(columns, "c", -1))
        assertEquals(listOf("a", "b", "d", "c", "e"), shiftedBoardColumns(columns, "c", 1))
    }
}
