package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.Orientation

import androidx.compose.foundation.background
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.core_ui.views.BodyCalloutRegular
import com.anytypeio.anytype.presentation.sets.model.Viewer
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.DataviewScrollCoordinator
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.MotionOrigin
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.dataviewBoardTouchObserver
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.dataviewHeaderScrollEmitter

internal val COLUMN_WIDTH = 280.dp

/** Room for the floating search and create buttons under the last card of a column. */
internal val BOTTOM_CONTROLS_CLEARANCE = 88.dp

/** A Week slot contains a whole vertical list. Lay it out when it enters the viewport. */
@OptIn(ExperimentalFoundationApi::class)
private object WeekRowPrefetchStrategy : LazyListPrefetchStrategy {
    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) = Unit
    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) = Unit
    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit
}

/**
 * Kanban board with drag-and-drop. Columns are laid out in a horizontally
 * scrolling [LazyRow]; long-pressing a card lifts it. Dropping it on another
 * column moves it there ([onCardMoved]); dropping it at a new position within
 * its own column reorders it ([onCardReordered]).
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun BoardScreen(
    board: Viewer.Board,
    onCardClick: (Id) -> Unit,
    onCardMoved: (cardId: Id, sourceColumnId: String, targetColumnId: String, targetOrderedIds: List<Id>?) -> Unit,
    onCardReordered: (columnId: String, orderedCardIds: List<Id>) -> Unit,
    onColumnLoadMore: (columnId: String) -> Unit,
    canCreateObject: Boolean = false,
    onCreateInColumn: (columnId: String) -> Unit = {},
    modifier: Modifier = Modifier,
    scrollCoordinator: DataviewScrollCoordinator? = null,
    scrollStore: BoardScrollStore = remember { BoardScrollStore() },
    registerDragCancellation: ((() -> Unit) -> Unit) = {},
    registerDragValidation: (((Viewer.Board) -> Unit) -> Unit) = {},
    bottomContentInset: androidx.compose.ui.unit.Dp = 0.dp,
    onCardMovedBetweenCells: (Id, Id, Id, Id?, Id?, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onCreateInCell: (Id, Id?) -> Unit = { _, _ -> },
    onColumnOrderChanged: (List<Id>) -> Unit = {},
    todayRequest: Int = 0,
    onTodayRevealed: (Int) -> Unit = {}
) {
    val scrollKey = board.scrollKey()
    val dragState = remember(scrollKey) { BoardDragState() }
    val columnDrag = remember(scrollKey) { BoardColumnDragState() }
    val columnIds = remember(board.columns) { board.columns.map { it.id } }
    val rowColumnKeys = remember(columnIds, board.calendar?.firstDay) { columnIds.map(board::rowColumnKey) }
    val currentRowColumnKeys by rememberUpdatedState(rowColumnKeys)
    val currentColumnIds by rememberUpdatedState(columnIds)
    val currentOnColumnOrderChanged by rememberUpdatedState(onColumnOrderChanged)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentIsRtl by rememberUpdatedState(isRtl)
    val savedRow = remember(scrollKey, scrollStore) { scrollStore.anchor(scrollKey, null) }
    val restoreGeneration = remember(scrollKey, scrollStore) {
        scrollCoordinator?.inputGeneration ?: scrollStore.inputGeneration
    }
    val lazyRowState = remember(scrollKey) {
        val index = if (savedRow == null) 0 else resolveBoardAnchor(savedRow, rowColumnKeys)
        val offset = savedRow?.offset ?: 0
        if (board.calendar != null) LazyListState(index, offset, WeekRowPrefetchStrategy)
        else LazyListState(index, offset)
    }
    var rowRestored by remember(scrollKey) { mutableStateOf(savedRow == null || board.columns.isNotEmpty()) }
    val todayIndex = columnIds.indexOf(board.calendar?.today?.toString())
    LaunchedEffect(todayRequest, todayIndex) {
        if (todayRequest > 0 && todayIndex >= 0) {
            lazyRowState.scrollToItem(todayIndex)
            rowRestored = true
            onTodayRevealed(todayRequest)
        }
    }
    val rowFlingDecay = rememberSplineBasedDecay<Float>()
    val rowFling = remember(scrollKey, rowFlingDecay) { BoardFlingBehavior(rowFlingDecay) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var boardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var boardWidth by remember { mutableIntStateOf(0) }
    val currentBoard by rememberUpdatedState(board)
    val currentOnCardMoved by rememberUpdatedState(onCardMoved)
    val currentOnCardMovedBetweenCells by rememberUpdatedState(onCardMovedBetweenCells)
    var pendingDrop by remember(scrollKey) { mutableStateOf<BoardDrop?>(null) }
    val currentOnCardReordered by rememberUpdatedState(onCardReordered)
    val currentCoordinator by rememberUpdatedState(scrollCoordinator)
    val stopDrag: () -> Unit = {
        dragState.stop()
        columnDrag.stop()
        currentCoordinator?.setBlocked(MotionOrigin.CardDrag, false)
    }
    val currentStopDrag by rememberUpdatedState(stopDrag)
    DisposableEffect(scrollKey, scrollStore) {
        registerDragCancellation {
            pendingDrop = null
            currentStopDrag()
        }
        registerDragValidation { next ->
            if (columnDrag.source != null && !next.canReorderColumns) currentStopDrag()
            val dragged = dragState.draggedCard
            if (dragged != null && (!next.canMove || next.columns.none { column ->
                    column.id == dragState.sourceColumnId &&
                        column.cards.any { it.objectId == dragged.objectId }
                })) currentStopDrag()
            pendingDrop?.let { drop ->
                if (!drop.isValid(next) || !drop.canAdd(next)) pendingDrop = null
            }
        }
        scrollStore.register(scrollKey, null) {
            if (!rowRestored && savedRow != null &&
                restoreGeneration == (scrollCoordinator?.inputGeneration ?: scrollStore.inputGeneration)
            ) savedRow else rowScrollAnchor(lazyRowState, currentRowColumnKeys)
        }
        onDispose {
            currentStopDrag()
            registerDragCancellation {}
            registerDragValidation {}
            scrollStore.unregister(scrollKey, null)
        }
    }
    LaunchedEffect(scrollKey, board.columns.size, savedRow) {
        if (!rowRestored && savedRow != null && board.columns.isNotEmpty() &&
            restoreGeneration == (scrollCoordinator?.inputGeneration ?: scrollStore.inputGeneration) &&
            !lazyRowState.isScrollInProgress
        ) {
            lazyRowState.scrollToItem(resolveBoardAnchor(savedRow, rowColumnKeys), savedRow.offset)
            rowRestored = true
        }
    }
    val targetColumnId by remember {
        derivedStateOf { if (dragState.isDragging) dragState.targetColumnId() else null }
    }
    val onDrop: () -> Unit = {
        try {
            val card = dragState.draggedCard
            val source = dragState.sourceColumnId
            val target = dragState.targetColumnId()
            val targetColumn = currentBoard.columns.find { it.id == target }
            if (card != null && source != null && target != null && targetColumn != null) {
                val drop = BoardDrop(card.objectId, BoardCellAddress(source), BoardCellAddress(target), dragState.pointer)
                if (drop.isValid(currentBoard) && drop.canAdd(currentBoard)) {
                    pendingDrop = drop
                } else if (drop.isValid(currentBoard) && currentBoard.usesLocalColumnGroups) {
                    currentOnCardMovedBetweenCells(card.objectId, source, target, null, null, false)
                } else if (currentBoard.canMove && !currentBoard.usesLocalColumnGroups) {
                    val visible = dragState.visibleCardBounds(target)
                    val insertion = boardInsertionIndex(
                        targetColumn, card.objectId, dragState.pointer, visible,
                        dragState.cardViewports[target], dragState.endInsertionBounds[target]
                    )
                    val full = targetColumn.hasLoadedRecords && isColumnFullyLoaded(targetColumn.cards.size, targetColumn.count)
                    if (target == source) {
                        if (full && insertion != null) {
                            val ids = targetColumn.cards.map { it.objectId }.filter { it != card.objectId }.toMutableList()
                            ids.add(insertion.coerceIn(0, ids.size), card.objectId)
                            if (ids != targetColumn.cards.map { it.objectId }) currentOnCardReordered(target, ids)
                        }
                    } else {
                        val order = if (full && insertion != null) {
                            targetColumn.cards.map { it.objectId }.toMutableList().apply {
                                add(insertion.coerceIn(0, size), card.objectId)
                            }
                        } else null
                        currentOnCardMoved(card.objectId, source, target, order)
                    }
                }
            }
        } finally { currentStopDrag() }
    }
    val currentOnDrop by rememberUpdatedState(onDrop)
    val stopRow: () -> Unit = {
        scrollStore.onUserInput()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { lazyRowState.stopScroll(MutatePriority.Default) }
        if (scrollCoordinator == null) {
            dragState.columnListStates.values.forEach { state ->
                scope.launch(start = CoroutineStart.UNDISPATCHED) { state.stopScroll(MutatePriority.PreventUserInput) }
            }
        }
    }
    val currentStopRow by rememberUpdatedState(stopRow)
    val observeInput = remember(scrollCoordinator, scrollStore) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    scrollStore.onUserInput()
                    if (available.x != 0f) scrollCoordinator?.cancel()
                }
                return Offset.Zero
            }
        }
    }
    // Null coordinator is the embedded screen: only its existing outer header owns scrolling.
    val route = if (scrollCoordinator == null) {
        Modifier.nestedScroll(rememberNestedScrollInteropConnection())
    } else Modifier.dataviewBoardTouchObserver(scrollCoordinator) { currentStopRow() }

    Box(
        modifier = modifier.fillMaxSize().then(route).nestedScroll(observeInput)
            .onGloballyPositioned {
                boardCoords = it
                if (boardWidth != it.size.width) boardWidth = it.size.width
            }
            .boardCardDrag(
                state = dragState,
                canMove = { currentBoard.canMove && columnDrag.source == null },
                beforeHit = { if (currentCoordinator == null) currentStopRow() },
                hitAt = { point ->
                    val column = currentBoard.columns.find { dragState.columnBounds[it.id]?.contains(point) == true }
                    if (column == null) null else {
                        val hit = findCardAt(point, listOf(column), dragState.visibleCardBounds(column.id))
                        hit?.let { cardHit ->
                            val position = BoardCardPosition(cardHit.columnId, cardHit.card.objectId)
                            dragState.cardBounds[position]?.let { bounds ->
                                BoardDragHit(cardHit.card, cardHit.columnId, bounds)
                            }
                        }
                    }
                },
                onStart = { currentCoordinator?.setBlocked(MotionOrigin.CardDrag, true) },
                onMove = { delta, edge -> dragState.drag(delta, boardCoords?.size?.width ?: 0, edge) },
                onDrop = { currentOnDrop() },
                onCancel = { currentStopDrag() }
            )
            .boardColumnDrag(
                state = columnDrag,
                enabled = { currentBoard.canReorderColumns && !dragState.isDragging },
                onStart = {
                    if (currentCoordinator == null) currentStopRow()
                    currentCoordinator?.setBlocked(MotionOrigin.CardDrag, true)
                },
                onDrop = {
                    if (currentBoard.canReorderColumns) {
                        columnDrag.drop(currentColumnIds, currentIsRtl)?.let(currentOnColumnOrderChanged)
                    }
                },
                onStop = { currentStopDrag() }
            )
    ) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxWidth().height(if (board.calendar != null) 4.dp else 12.dp).backgroundInput(scrollCoordinator, scrollKey, !dragState.isDragging))
            if (board.columns.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().backgroundInput(scrollCoordinator, scrollKey, !dragState.isDragging),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(if (board.calendar?.hasDateProperty == false)
                        com.anytypeio.anytype.localization.R.string.dataview_calendar_choose_date else R.string.dataview_board_no_objects), style = BodyCalloutRegular,
                        color = colorResource(R.color.text_tertiary), textAlign = TextAlign.Center)
                }
            } else {
                val widthDp = with(density) { boardWidth.toDp() }
                val columnGap = if (board.calendar != null) 0.dp else BOARD_COLUMN_GAP
                val trailingSpace = maxOf(16.dp, widthDp - 16.dp - COLUMN_WIDTH * board.columns.size - columnGap * (board.columns.size - 1))
                LazyRow(
                    state = lazyRowState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .boardFlingTouchObserver(rowFling, Orientation.Horizontal),
                    flingBehavior = rowFling,
                    userScrollEnabled = !dragState.isDragging && columnDrag.source == null
                ) {
                    itemsIndexed(board.columns, key = { index, _ -> rowColumnKeys[index] }) { index, column ->
                        DisposableEffect(column.id) { onDispose { dragState.columnBounds.remove(column.id) } }
                        Row(Modifier.fillMaxHeight()) {
                            if (index == 0) Spacer(Modifier.width(16.dp).fillMaxHeight()
                                .backgroundInput(scrollCoordinator, scrollKey, !dragState.isDragging))
                            // The slot keeps the full height of the board. It is the drop
                            // target of a dragged card, so a drop below a short column still
                            // reaches the column.
                            Column(
                                Modifier.width(COLUMN_WIDTH).fillMaxHeight().then(
                                    if (board.calendar != null && index != board.columns.lastIndex) Modifier.calendarColumnDivider() else Modifier
                                ).onGloballyPositioned { coords ->
                                    val boardCoordinates = boardCoords
                                    if (boardCoordinates != null && coords.isAttached) {
                                        dragState.columnBounds[column.id] = boardCoordinates.localBoundingBoxOf(coords)
                                    }
                                }
                            ) {
                                // The list keeps the height of its content, up to the height of
                                // the board: a long column runs edge to edge under the floating
                                // buttons and the system bar, and reserves that strip inside.
                                // The outer Week item already owns the weekday slot. Keep
                                // its layout alive as the date changes.
                                key(if (board.calendar == null) column.id else rowColumnKeys[index]) {
                                    BoardColumnContent(
                                        column = column,
                                        calendar = board.calendar != null,
                                        isToday = board.calendar?.today?.toString() == column.id,
                                        dragState = dragState,
                                        targetColumnId = targetColumnId,
                                        boardCoordsProvider = { boardCoords },
                                        onCardClick = onCardClick,
                                        onColumnLoadMore = onColumnLoadMore,
                                        canCreateObject = canCreateObject,
                                        onCreateInColumn = if (board.usesLocalColumnGroups) {
                                            { columnId -> onCreateInCell(columnId, null) }
                                        } else onCreateInColumn,
                                        viewerId = scrollKey,
                                        coordinator = scrollCoordinator,
                                        scrollStore = scrollStore,
                                        bottomClearance = BOTTOM_CONTROLS_CLEARANCE + bottomContentInset,
                                        columnDrag = columnDrag.takeIf { board.canReorderColumns },
                                        onShiftLeft = boardColumnShift(columnIds, index, isRtl, board.canReorderColumns,
                                            onColumnOrderChanged),
                                        onShiftRight = boardColumnShift(columnIds, index, !isRtl, board.canReorderColumns,
                                            onColumnOrderChanged),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                // The spacer holds every point under the list, exactly as a
                                // gutter does: a vertical drag reaches the header, and a
                                // horizontal drag reaches the row. A hold and swipe under a
                                // short column therefore still scrolls.
                                Spacer(Modifier.fillMaxWidth().weight(1f)
                                    .backgroundInput(scrollCoordinator, scrollKey, !dragState.isDragging))
                            }
                            Spacer(Modifier.width(if (index == board.columns.lastIndex) trailingSpace else columnGap)
                                .fillMaxHeight().backgroundInput(scrollCoordinator, scrollKey, !dragState.isDragging))
                        }
                    }
                }
            }
        }
        if (dragState.isDragging && !board.usesLocalColumnGroups) {
            val target = targetColumnId
            val draggedId = dragState.draggedCard?.objectId
            val column = board.columns.find { it.id == target }
            val colRect = target?.let(dragState.columnBounds::get)
            if (column != null && colRect != null && draggedId != null && column.hasLoadedRecords && isColumnFullyLoaded(column.cards.size, column.count)) {
                val pad = with(density) { 8.dp.toPx() }
                Box(Modifier.zIndex(2f).offset {
                    val visible = dragState.visibleCardBounds(column.id)
                    val end = target?.let(dragState.endInsertionBounds::get)
                    val insertion = boardInsertionIndex(column, draggedId, dragState.pointer, visible,
                        target?.let(dragState.cardViewports::get), end)
                    val y = when {
                        insertion == null -> null
                        end?.contains(dragState.pointer) == true -> end.top
                        else -> insertionY(column, draggedId, visible, dragState.pointer)
                    }
                    if (y != null) IntOffset((colRect.left + pad).roundToInt(), (y - 1f).roundToInt()) else IntOffset(0, -10_000)
                }.width(with(density) { (colRect.width - 2 * pad).toDp() }).height(2.dp)
                    .background(colorResource(R.color.text_primary)))
            }
        }
        BoardColumnDragFeedback(columnDrag, columnIds, isRtl, lazyRowState)
        BoardLiftedCard(dragState)
        pendingDrop?.let { drop ->
            BoardDropMenu(drop, onDismiss = { pendingDrop = null }) { add ->
                pendingDrop = null
                if (drop.isValid(currentBoard) && (!add || drop.canAdd(currentBoard))) {
                    currentOnCardMovedBetweenCells(drop.cardId, drop.source.columnId, drop.target.columnId,
                        drop.source.laneId, drop.target.laneId, add)
                }
            }
        }
    }
    LaunchedEffect(dragState.autoScroll) {
        val direction = dragState.autoScroll
        if (direction != 0) {
            lazyRowState.scroll {
                var previous = withFrameNanos { it }
                while (dragState.isDragging && ((direction > 0 && lazyRowState.canScrollForward) ||
                            (direction < 0 && lazyRowState.canScrollBackward))) {
                    val frame = withFrameNanos { it }
                    scrollBy(boardAutoScrollDistance(direction, density.density, frame - previous))
                    previous = frame
                }
            }
        }
    }
    LaunchedEffect(dragState.verticalAutoScroll, targetColumnId) {
        val direction = dragState.verticalAutoScroll
        val state = targetColumnId?.let(dragState.columnListStates::get)
        if (direction != 0 && state != null) {
            val autoScroll: suspend () -> Unit = {
                state.scroll {
                    var previous = withFrameNanos { it }
                    while (dragState.isDragging && ((direction > 0 && state.canScrollForward) ||
                                (direction < 0 && state.canScrollBackward))) {
                        val frame = withFrameNanos { it }
                        scrollBy(boardAutoScrollDistance(direction, density.density, frame - previous))
                        previous = frame
                    }
                }
            }
            val connection = targetColumnId?.let(dragState.columnScrollConnections::get)
            if (connection != null) connection.withOrigin(MotionOrigin.DragAutoScroll, autoScroll) else autoScroll()
        }
    }
}

@Composable
internal fun Modifier.backgroundInput(coordinator: DataviewScrollCoordinator?, viewerId: String, enabled: Boolean): Modifier {
    return if (coordinator != null) dataviewHeaderScrollEmitter(coordinator, viewerId, enabled)
    else scrollable(rememberScrollableState { 0f }, Orientation.Vertical, enabled = enabled)
}

/** Background/header entry is not an implicit append; end insertion has its own visible item. */
internal fun boardInsertionIndex(
    column: Viewer.Board.Column,
    draggedId: String,
    pointer: Offset,
    visibleBounds: Map<String, Rect>,
    viewport: Rect?,
    endBounds: Rect?
): Int? {
    if (viewport?.contains(pointer) != true) return null
    val remaining = column.cards.map { it.objectId }.filter { it != draggedId }
    if (column.hasLoadedRecords && isColumnFullyLoaded(column.cards.size, column.count) && endBounds?.contains(pointer) == true) {
        return remaining.size
    }
    val visible = remaining.mapNotNull(visibleBounds::get)
    val first = visible.firstOrNull() ?: return null
    val last = visible.last()
    if (pointer.y < first.top || pointer.y > last.bottom) return null
    val index = reorderInsertIndex(remaining, pointer.y) { id -> visibleBounds[id]?.center?.y }
    val lastVisibleIndex = remaining.indexOfLast { it in visibleBounds }
    // Crossing the midpoint of the last measured card means after that card, not after
    // every unmeasured card below the viewport. Only the explicit end item can append.
    return index.coerceAtMost(lastVisibleIndex + 1)
}

/**
 * Whether a column should request its next page: only when it [canPaginate] (more records exist
 * than are loaded) and the last visible item is within [threshold] of the end of the list.
 */
internal fun shouldLoadMore(
    lastVisibleIndex: Int,
    totalItemsCount: Int,
    canPaginate: Boolean,
    threshold: Int
): Boolean = canPaginate && lastVisibleIndex >= 0 && totalItemsCount > 0 &&
    lastVisibleIndex >= totalItemsCount - threshold

/**
 * Whether a column's [loadedCards] cover its full backend [count]. Only a fully-loaded column
 * can have its object order persisted from the client: writing a partially-paged column's order
 * would truncate the backend's full order. Used to gate both reorder and cross-column drops.
 */
internal fun isColumnFullyLoaded(loadedCards: Int, count: Int): Boolean = loadedCards >= count

/** A card found under a board-local point, together with the column it belongs to. */
internal data class BoardCardHit(val card: Viewer.Board.Card, val columnId: String)

/**
 * Finds the card whose laid-out bounds contain [point] (in board coordinates), or null
 * if the point is over empty space or a not-yet-measured card. Used by the board-level
 * long-press detector to decide which card to lift.
 */
internal fun findCardAt(
    point: Offset,
    columns: List<Viewer.Board.Column>,
    cardBounds: Map<String, Rect>
): BoardCardHit? {
    columns.forEach { column ->
        column.cards.forEach { card ->
            val rect = cardBounds[card.objectId]
            if (rect != null && rect.contains(point)) {
                return BoardCardHit(card = card, columnId = column.id)
            }
        }
    }
    return null
}

/**
 * The index in [remaining] (the column's card ids minus the dragged card, in model order) at
 * which to insert the dragged card for a pointer at [pointerY] (board coordinates). [midY]
 * returns a card's midpoint Y, or null for cards that aren't laid out (scrolled off-screen
 * in the column's LazyColumn).
 *
 * It returns the **full-list index** of the first visible card whose midpoint is at/below the
 * pointer (or the end if none) — so cards scrolled *above* the viewport still count toward the
 * position. The previous implementation counted only measured cards, which collapsed the
 * insert toward the top and persisted a corrupted order for columns taller than the viewport.
 */
internal fun reorderInsertIndex(
    remaining: List<Id>,
    pointerY: Float,
    midY: (Id) -> Float?
): Int {
    val anchor = remaining.firstOrNull { id -> midY(id)?.let { mid -> mid >= pointerY } == true }
    return if (anchor != null) remaining.indexOf(anchor) else remaining.size
}

/** The y (board coordinates) of the insertion line for the pointer, or null if the column is empty. */
private fun insertionY(
    column: Viewer.Board.Column,
    draggedId: Id,
    cardBounds: Map<String, Rect>,
    pointer: Offset
): Float? {
    val bounds = column.cards.map { it.objectId }
        .filter { it != draggedId }
        .mapNotNull { cardBounds[it] }
    if (bounds.isEmpty()) return null
    val insertIndex = bounds.count { (it.top + it.height / 2f) < pointer.y }
    return if (insertIndex < bounds.size) bounds[insertIndex].top else bounds.last().bottom
}
