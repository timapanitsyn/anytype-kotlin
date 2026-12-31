package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.core_ui.views.Caption1Regular
import com.anytypeio.anytype.core_ui.views.Title2
import com.anytypeio.anytype.presentation.sets.model.Viewer
import kotlin.math.roundToInt

internal class BoardColumnDragState {
    val headers = mutableStateMapOf<Id, Rect>()
    var source by mutableStateOf<Id?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var edgeDirection by mutableIntStateOf(0)
        private set

    fun start(id: Id, position: Offset) {
        source = id
        pointer = position
    }

    fun move(delta: Offset, viewportWidth: Int, edge: Float) {
        pointer += delta
        val edgeAtPointer = edgeAutoScroll(pointer.x, viewportWidth, edge)
        edgeDirection = when {
            delta.x * edgeAtPointer > 0f -> edgeAtPointer
            delta.x == 0f && edgeDirection == edgeAtPointer -> edgeDirection
            else -> 0
        }
    }

    fun stop() {
        source = null
        edgeDirection = 0
    }

    fun drop(columnIds: List<Id>, isRtl: Boolean): List<Id>? {
        val dragged = source ?: return null
        val insertion = columnInsertion(columnIds, headers, dragged, pointer.x, isRtl) ?: return null
        return reorderedBoardColumns(columnIds, dragged, insertion)
    }
}

internal data class BoardColumnInsertion(val anchor: Id, val before: Boolean)

internal fun columnInsertion(
    columnIds: List<Id>,
    headers: Map<Id, Rect>,
    source: Id,
    x: Float,
    isRtl: Boolean
): BoardColumnInsertion? {
    var previous: Id? = null
    val sourceIndex = columnIds.indexOf(source)
    for ((index, id) in columnIds.withIndex()) {
        if (id == source) continue
        val bounds = headers[id]?.takeIf { it.width > 0f && it.height > 0f } ?: continue
        val distance = (x - bounds.center.x) * if (isRtl) -1 else 1
        if (distance < 0f || distance == 0f && index < sourceIndex) {
            return BoardColumnInsertion(id, before = true)
        }
        previous = id
    }
    return previous?.let { BoardColumnInsertion(it, before = false) }
}

internal fun reorderedBoardColumns(
    columnIds: List<Id>,
    source: Id,
    insertion: BoardColumnInsertion
): List<Id>? {
    if (source !in columnIds || source == insertion.anchor) return null
    val ordered = columnIds.toMutableList()
    ordered.remove(source)
    val index = ordered.indexOf(insertion.anchor)
    if (index < 0) return null
    ordered.add(if (insertion.before) index else index + 1, source)
    return ordered.takeUnless { it == columnIds }
}

internal fun shiftedBoardColumns(columnIds: List<Id>, source: Id, step: Int): List<Id>? {
    val index = columnIds.indexOf(source)
    if (index < 0) return null
    val target = columnIds.getOrNull(index + step) ?: return null
    return reorderedBoardColumns(columnIds, source, BoardColumnInsertion(target, before = step < 0))
}

internal fun boardColumnShift(
    columnIds: List<Id>,
    index: Int,
    forward: Boolean,
    enabled: Boolean,
    onColumnOrderChanged: (List<Id>) -> Unit
): (() -> Unit)? {
    val step = if (forward) 1 else -1
    if (!enabled || index + step !in columnIds.indices) return null
    return {
        shiftedBoardColumns(columnIds, columnIds[index], step)?.let(onColumnOrderChanged)
    }
}

internal fun Modifier.boardColumnDrag(
    state: BoardColumnDragState,
    enabled: () -> Boolean,
    onStart: () -> Unit,
    onDrop: () -> Unit,
    onStop: () -> Unit
): Modifier = pointerInput(state) {
    val edge = 56.dp.toPx()
    awaitEachGesture {
        try {
            val down = awaitFirstDown(requireUnconsumed = true)
            if (!enabled() || state.headers.none { it.value.contains(down.position) }) {
                return@awaitEachGesture
            }
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (!enabled()) return@awaitEachGesture
            val source = state.headers.entries.firstOrNull { it.value.contains(held.position) }?.key
                ?: return@awaitEachGesture
            onStart()
            state.start(source, held.position)
            // After the long press wins, consume movement before the child scrollables
            // see it. The source header may leave the viewport during edge scrolling.
            while (state.source != null) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == held.id }
                    ?: break
                if (change.isConsumed) break
                val delta = change.positionChange()
                state.move(delta, size.width, edge)
                change.consume()
                if (!change.pressed) {
                    if (state.pointer.x in 0f..size.width.toFloat() &&
                        state.pointer.y in 0f..size.height.toFloat()
                    ) onDrop()
                    break
                }
            }
        } finally {
            if (state.source != null) onStop()
        }
    }
}

@Composable
internal fun BoardColumnDragFeedback(
    state: BoardColumnDragState,
    columnIds: List<Id>,
    isRtl: Boolean,
    horizontal: ScrollableState,
    canScroll: (Int) -> Boolean = { if (it > 0) horizontal.canScrollForward else horizontal.canScrollBackward }
) {
    val source = state.source ?: return
    val density = LocalDensity.current
    val physicalDirection = state.edgeDirection
    val direction = physicalDirection * if (isRtl) -1 else 1
    val liveCanScroll by rememberUpdatedState(canScroll)
    LaunchedEffect(direction, horizontal) {
        if (direction == 0) return@LaunchedEffect
        horizontal.scroll {
            var previous = withFrameNanos { it }
            while (state.source != null && liveCanScroll(direction)) {
                val frame = withFrameNanos { it }
                if (state.edgeDirection != physicalDirection) break
                scrollBy(boardAutoScrollDistance(direction, density.density, frame - previous))
                previous = frame
            }
        }
    }
    val tint = colorResource(R.color.text_primary)
    val offset = Modifier.absoluteOffset {
        val insertion = columnInsertion(columnIds, state.headers, source, state.pointer.x, isRtl)
        val sourceIndex = columnIds.indexOf(source)
        val bounds = insertion?.takeUnless {
            columnIds.indexOf(it.anchor) == sourceIndex + if (it.before) 1 else -1
        }
            ?.let { state.headers[it.anchor] }
        if (bounds == null || insertion == null) IntOffset(0, -10_000) else {
            val x = if (insertion.before != isRtl) bounds.left else bounds.right
            IntOffset((x - 1.dp.toPx()).roundToInt(), bounds.top.roundToInt())
        }
    }
    Box(offset.zIndex(2f).width(2.dp).height(32.dp)
        .background(tint, RoundedCornerShape(1.dp)))
}

@Composable
internal fun BoardColumnTitle(
    column: Viewer.Board.Column,
    modifier: Modifier = Modifier,
    drag: BoardColumnDragState? = null,
    boardCoordinates: () -> LayoutCoordinates? = { null }
) {
    DisposableEffect(drag, column.id) {
        onDispose { drag?.headers?.remove(column.id) }
    }
    Row(
        modifier
            .testTag("board-column-header:${column.id}")
            .alpha(if (drag?.source == column.id) 0.45f else 1f)
            .onGloballyPositioned { coordinates ->
                val owner = boardCoordinates()
                if (drag != null && owner?.isAttached == true) {
                    drag.headers[column.id] = owner.localBoundingBoxOf(coordinates)
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoardGroupIcon(column.icon, column.color)
        Text(column.label, Modifier.weight(1f), color = colorResource(R.color.text_primary),
            style = Title2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (column.hasLoadedRecords) {
            Spacer(Modifier.width(8.dp))
            Text(column.count.toString(), style = Caption1Regular, color = colorResource(R.color.text_secondary))
        }
    }
}

@Composable
internal fun BoardColumnMenu(column: Viewer.Board.Column, onLeft: (() -> Unit)?, onRight: (() -> Unit)?) {
    var expanded by remember(column.id) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("board-column-menu:${column.id}").size(48.dp, 32.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_action_more),
                contentDescription = stringResource(R.string.dataview_board_column_menu, column.label),
                tint = colorResource(R.color.glyph_active),
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(enabled = onLeft != null, onClick = {
                expanded = false
                onLeft?.invoke()
            }) {
                Text(stringResource(R.string.dataview_board_column_left))
            }
            DropdownMenuItem(enabled = onRight != null, onClick = {
                expanded = false
                onRight?.invoke()
            }) {
                Text(stringResource(R.string.dataview_board_column_right))
            }
        }
    }
}

@Composable
internal fun RowScope.BoardColumnHeaderContent(
    column: Viewer.Board.Column,
    drag: BoardColumnDragState?,
    boardCoordinates: () -> LayoutCoordinates?,
    onLeft: (() -> Unit)?,
    onRight: (() -> Unit)?
) {
    BoardColumnTitle(column, Modifier.weight(1f), drag, boardCoordinates)
    if (onLeft != null || onRight != null) BoardColumnMenu(column, onLeft, onRight)
}
