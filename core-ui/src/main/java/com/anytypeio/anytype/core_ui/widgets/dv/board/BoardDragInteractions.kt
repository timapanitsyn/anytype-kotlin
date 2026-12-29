package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.core_ui.extensions.dark
import com.anytypeio.anytype.core_ui.widgets.ListWidgetObjectIcon
import com.anytypeio.anytype.presentation.sets.BOARD_EMPTY_GROUP_ID
import com.anytypeio.anytype.presentation.sets.model.Viewer
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

internal data class BoardCellAddress(val columnId: Id, val laneId: Id? = null) {
    val key: String get() = laneId?.let { "${it.length}:$it$columnId" } ?: columnId

    companion object {
        fun fromLaneKey(key: String): BoardCellAddress {
            val separator = key.indexOf(':')
            val laneStart = separator + 1
            val columnStart = laneStart + key.substring(0, separator).toInt()
            return BoardCellAddress(key.substring(columnStart), key.substring(laneStart, columnStart))
        }
    }
}

internal data class BoardDrop(
    val cardId: Id,
    val source: BoardCellAddress,
    val target: BoardCellAddress,
    val pointer: Offset
) {
    fun canAdd(board: Viewer.Board): Boolean =
        board.canAddColumns && hasDistinctAssignedGroups(source.columnId, target.columnId, board.emptyColumnId) ||
            board.canAddRows && hasDistinctAssignedGroups(source.laneId, target.laneId, BOARD_EMPTY_GROUP_ID)

    fun isValid(board: Viewer.Board): Boolean =
        board.canMove && source != target && board.hasCardInCell(cardId, source) &&
            board.columns.any { it.id == target.columnId } &&
            (target.laneId == null || board.lanes.any { it.id == target.laneId })
}

private fun hasDistinctAssignedGroups(source: Id?, target: Id?, emptyGroup: Id?): Boolean =
    source != target && !source.isNullOrEmpty() && !target.isNullOrEmpty() &&
        source != emptyGroup && target != emptyGroup

internal fun Viewer.Board.hasCardInCell(cardId: Id, cell: BoardCellAddress): Boolean {
    val cards = if (cell.laneId == null) {
        columns.find { it.id == cell.columnId }?.cards
    } else {
        lanes.find { it.id == cell.laneId }?.cells?.get(cell.columnId)
    }
    return cards?.any { it.objectId == cardId } == true
}

internal data class BoardDragHit(val card: Viewer.Board.Card, val cellId: String, val bounds: Rect)

internal fun Modifier.boardCardDrag(
    state: BoardDragState,
    canMove: () -> Boolean,
    beforeHit: () -> Unit,
    hitAt: (Offset) -> BoardDragHit?,
    onStart: () -> Unit,
    onMove: (Offset, Float) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit
): Modifier = pointerInput(state) {
    val edge = 56.dp.toPx()
    awaitEachGesture {
        try {
            val down = awaitFirstDown(requireUnconsumed = false)
            beforeHit()
            // Reject headings, gaps and covered cards before the long-press detector consumes them.
            if (!canMove() || hitAt(down.position) == null) return@awaitEachGesture
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val hit = hitAt(held.position) ?: return@awaitEachGesture
            if (!canMove()) return@awaitEachGesture
            onStart()
            state.start(hit.card, hit.cellId, hit.bounds.topLeft, held.position,
                IntSize(hit.bounds.width.roundToInt(), hit.bounds.height.roundToInt()))
            if (drag(held.id) { change ->
                    if (state.isDragging) {
                        onMove(change.positionChange(), edge)
                        change.consume()
                    }
                }) {
                currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
                if (state.isDragging) onDrop()
            } else onCancel()
        } catch (cancelled: CancellationException) {
            onCancel()
            throw cancelled
        }
    }
}

@Composable
internal fun BoardLiftedCard(dragState: BoardDragState) {
    val card = dragState.draggedCard ?: return
    if (dragState.cardSize.width <= 0) return
    val density = LocalDensity.current
    Box(
        Modifier.zIndex(3f)
            .absoluteOffset { dragState.cardTopLeft.round() }
            .size(
                with(density) { dragState.cardSize.width.toDp() },
                with(density) { dragState.cardSize.height.toDp() }
            )
            .shadow(8.dp, RoundedCornerShape(8.dp))
    ) {
        BoardCardItem(card, onClick = {}, modifier = Modifier.fillMaxSize().alpha(0.97f))
    }
}

@Composable
internal fun BoardDropMenu(
    drop: BoardDrop,
    onDismiss: () -> Unit,
    onAction: (add: Boolean) -> Unit
) {
    Box(Modifier.absoluteOffset { drop.pointer.round() }) {
        DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
            DropdownMenuItem(onClick = { onAction(false) }) {
                Text(stringResource(R.string.dataview_board_drop_move))
            }
            DropdownMenuItem(onClick = { onAction(true) }) {
                Text(stringResource(R.string.dataview_board_drop_add))
            }
        }
    }
}

@Composable
internal fun BoardGroupIcon(icon: ObjectIcon?, color: String?) {
    when {
        icon != null && icon !is ObjectIcon.None -> {
            ListWidgetObjectIcon(
                icon = icon,
                modifier = Modifier.size(18.dp),
                iconSize = 18.dp,
                iconWithoutBackgroundMaxSize = 18.dp
            )
            Spacer(Modifier.width(6.dp))
        }
        color != null -> {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dark(color)))
            Spacer(Modifier.width(6.dp))
        }
    }
}
