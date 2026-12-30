package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.foundation.MutatePriority
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.core_ui.extensions.light
import com.anytypeio.anytype.core_ui.views.BodyCalloutRegular
import com.anytypeio.anytype.core_ui.views.ButtonSize
import com.anytypeio.anytype.core_ui.views.Title2
import com.anytypeio.anytype.core_ui.views.animations.DotsLoadingIndicator
import com.anytypeio.anytype.core_ui.views.animations.FadeAnimationSpecs
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.DataviewScrollCoordinator
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.MotionOrigin
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.dataviewBoardTouchObserver
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.dataviewColumnTouchObserver
import com.anytypeio.anytype.core_ui.widgets.dv.scroll.rememberDataviewColumnScrollConnection
import com.anytypeio.anytype.presentation.sets.model.Viewer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

internal val BOARD_GUTTER = 16.dp
internal val BOARD_COLUMN_GAP = 12.dp
private const val SWIMLANE_COLUMNS_HEADER = "board-swimlane-columns"
private const val SWIMLANE_PAGING_FOOTER = "board-swimlane-paging"

@Composable
internal fun BoardSwimlanesScreen(
    board: Viewer.Board,
    onCardClick: (Id) -> Unit,
    onCardMovedBetweenCells: (Id, Id, Id, Id?, Id?, Boolean) -> Unit,
    onColumnLoadMore: (Id) -> Unit,
    canCreateObject: Boolean,
    onCreateInCell: (Id, Id?) -> Unit,
    coordinator: DataviewScrollCoordinator?,
    registerDragCancellation: ((() -> Unit) -> Unit),
    registerDragValidation: (((Viewer.Board) -> Unit) -> Unit),
    bottomContentInset: Dp,
    scrollStore: BoardScrollStore = remember { BoardScrollStore() },
    onColumnOrderChanged: (List<Id>) -> Unit = {},
    onLaneCollapsedChanged: (Id, Boolean) -> Unit = { _, _ -> },
    todayRequest: Int = 0,
    onTodayRevealed: (Int) -> Unit = {}
) {
    val viewerId = board.scrollKey()
    val columnIds = remember(board.columns) { board.columns.map { it.id } }
    val hasPaging = board.columns.any { !it.hasLoadedRecords || it.cards.size < it.count }
    val laneKeys = remember(board.lanes, hasPaging) {
        buildList {
            add(SWIMLANE_COLUMNS_HEADER)
            board.lanes.forEach { add("board-lane:${it.id}") }
            if (hasPaging) add(SWIMLANE_PAGING_FOOTER)
        }
    }
    val liveColumnIds by rememberUpdatedState(columnIds)
    val liveLaneKeys by rememberUpdatedState(laneKeys)
    val savedPan = remember(viewerId) { scrollStore.anchor(viewerId, null) }
    val savedLane = remember(viewerId) { scrollStore.laneAnchor(viewerId) }
    val restoreGeneration = remember(viewerId) { coordinator?.inputGeneration ?: scrollStore.inputGeneration }
    var panRestored by remember(viewerId) { mutableStateOf(savedPan == null) }
    var laneRestored by remember(viewerId) { mutableStateOf(savedLane == null || board.lanes.isNotEmpty()) }
    var panOffset by remember { mutableFloatStateOf(0f) }
    var panLimit by remember { mutableFloatStateOf(0f) }
    fun currentPanOffset() = panOffset.coerceAtMost(panLimit)
    val horizontal = rememberScrollableState { delta ->
        val before = currentPanOffset()
        panOffset = (before + delta).coerceIn(0f, panLimit)
        panOffset - before
    }
    val vertical = remember(viewerId) {
        val index = if (savedLane != null && board.lanes.isNotEmpty()) resolveBoardAnchor(savedLane, laneKeys) else 0
        LazyListState(index, savedLane?.offset?.takeIf { board.lanes.isNotEmpty() } ?: 0)
    }
    val dragState = remember { BoardDragState() }
    val columnDrag = remember { BoardColumnDragState() }
    val requestedCounts = remember { mutableMapOf<Id, Int>() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val liveIsRtl by rememberUpdatedState(isRtl)
    val liveOnColumnOrderChanged by rememberUpdatedState(onColumnOrderChanged)
    val clearance = BOTTOM_CONTROLS_CLEARANCE + bottomContentInset
    val clearancePx = with(density) { clearance.toPx() }
    var boardCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var headerBottom by remember { mutableFloatStateOf(0f) }
    var pendingDrop by remember { mutableStateOf<BoardDrop?>(null) }
    val liveBoard by rememberUpdatedState(board)
    val liveCoordinator by rememberUpdatedState(coordinator)
    val liveMove by rememberUpdatedState(onCardMovedBetweenCells)
    val liveClearancePx by rememberUpdatedState(clearancePx)
    val flingDecay = rememberSplineBasedDecay<Float>()
    val xFling = remember(flingDecay) { BoardFlingBehavior(flingDecay) }
    val yFling = remember(flingDecay) { BoardFlingBehavior(flingDecay) }
    val columnGap = if (board.calendar != null) 0.dp else BOARD_COLUMN_GAP
    val stride = with(density) { COLUMN_WIDTH.roundToPx() + columnGap.roundToPx() }
    val liveStride by rememberUpdatedState(stride)

    fun viewport(): Rect {
        val size = boardCoordinates?.size
        return Rect(0f, headerBottom, size?.width?.toFloat() ?: 0f,
            ((size?.height ?: 0) - liveClearancePx).coerceAtLeast(headerBottom))
    }

    fun targetAt(point: Offset): BoardCellAddress? {
        if (!viewport().contains(point)) return null
        return dragState.columnBounds.entries.firstOrNull { it.value.contains(point) }
            ?.key?.let { BoardCellAddress.fromLaneKey(it) }
    }
    fun hitAt(point: Offset): BoardDragHit? {
        val address = targetAt(point) ?: return null
        val cards = liveBoard.lanes.find { it.id == address.laneId }?.cells?.get(address.columnId)
            ?: return null
        val visible = dragState.visibleCardBounds(address.key)
        val card = cards.firstOrNull { visible[it.objectId]?.contains(point) == true } ?: return null
        val bounds = dragState.cardBounds[BoardCardPosition(address.key, card.objectId)] ?: return null
        return BoardDragHit(card, address.key, bounds)
    }

    fun stopDrag() {
        dragState.stop()
        columnDrag.stop()
        liveCoordinator?.setBlocked(MotionOrigin.CardDrag, false)
    }
    fun submit(drop: BoardDrop, add: Boolean) {
        if (drop.isValid(liveBoard) && (!add || drop.canAdd(liveBoard))) {
            liveMove(drop.cardId, drop.source.columnId, drop.target.columnId,
                drop.source.laneId, drop.target.laneId, add)
        }
    }
    DisposableEffect(viewerId, scrollStore) {
        registerDragCancellation {
            pendingDrop = null
            stopDrag()
        }
        registerDragValidation { next ->
            if (columnDrag.source != null && !next.canReorderColumns) stopDrag()
            val cardId = dragState.draggedCard?.objectId
            val source = dragState.sourceColumnId?.let { BoardCellAddress.fromLaneKey(it) }
            if (source != null && cardId != null && (!next.canMove || !next.hasCardInCell(cardId, source))) {
                stopDrag()
            }
            pendingDrop?.let { drop ->
                if (!drop.isValid(next) || !drop.canAdd(next)) pendingDrop = null
            }
        }
        scrollStore.register(viewerId, null) {
            if (!panRestored && savedPan != null &&
                restoreGeneration == (liveCoordinator?.inputGeneration ?: scrollStore.inputGeneration)
            ) savedPan else {
                val pixels = currentPanOffset().toInt()
                val index = (pixels / liveStride).coerceAtMost(liveColumnIds.lastIndex.coerceAtLeast(0))
                indexedBoardAnchor(liveColumnIds, index, pixels - index * liveStride)
            }
        }
        scrollStore.registerLanes(viewerId) {
            if (!laneRestored && savedLane != null &&
                restoreGeneration == (liveCoordinator?.inputGeneration ?: scrollStore.inputGeneration)
            ) savedLane else {
                val index = vertical.firstVisibleItemIndex
                val measuredKey = vertical.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.key as? String
                val keyIndex = measuredKey?.let(liveLaneKeys::indexOf)?.takeIf { it >= 0 } ?: index
                indexedBoardAnchor(liveLaneKeys, keyIndex, vertical.firstVisibleItemScrollOffset)
            }
        }
        onDispose {
            stopDrag()
            registerDragCancellation {}
            registerDragValidation {}
            scrollStore.unregister(viewerId, null)
            scrollStore.unregisterLanes(viewerId)
        }
    }
    LaunchedEffect(board.lanes.isNotEmpty(), savedLane) {
        if (!laneRestored && savedLane != null && board.lanes.isNotEmpty() &&
            restoreGeneration == (coordinator?.inputGeneration ?: scrollStore.inputGeneration) &&
            !vertical.isScrollInProgress
        ) {
            vertical.scrollToItem(resolveBoardAnchor(savedLane, laneKeys), savedLane.offset)
            laneRestored = true
        }
    }

    val stopScroll: () -> Unit = {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { horizontal.stopScroll() }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { vertical.stopScroll() }
    }
    val route = if (coordinator == null) Modifier.nestedScroll(rememberNestedScrollInteropConnection())
        else Modifier.dataviewBoardTouchObserver(coordinator, stopScroll)
    val connection = if (coordinator == null) null
        else rememberDataviewColumnScrollConnection(coordinator, viewerId, null, vertical)
    val verticalInput = if (connection == null) Modifier
        else Modifier.dataviewColumnTouchObserver(connection).nestedScroll(connection)
    val hover by remember { derivedStateOf { if (dragState.isDragging) targetAt(dragState.pointer)?.key else null } }
    val footerVisible by remember {
        derivedStateOf { vertical.layoutInfo.visibleItemsInfo.any { it.key == SWIMLANE_PAGING_FOOTER } }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds().then(route)
            .onGloballyPositioned { boardCoordinates = it }
            .boardCardDrag(
                state = dragState,
                canMove = { liveBoard.canMove && columnDrag.source == null },
                beforeHit = { if (liveCoordinator == null) stopScroll() },
                hitAt = ::hitAt,
                onStart = { liveCoordinator?.setBlocked(MotionOrigin.CardDrag, true) },
                onMove = { delta, edge ->
                    val bounds = viewport()
                    dragState.drag(delta, bounds.width.toInt(), edge, bounds)
                },
                onDrop = {
                    try {
                        val cardId = dragState.draggedCard?.objectId
                        val source = dragState.sourceColumnId?.let { BoardCellAddress.fromLaneKey(it) }
                        val target = targetAt(dragState.pointer)
                        if (cardId != null && source != null && target != null) {
                            val drop = BoardDrop(cardId, source, target, dragState.pointer)
                            if (drop.isValid(liveBoard)) {
                                if (drop.canAdd(liveBoard)) pendingDrop = drop else submit(drop, false)
                            }
                        }
                    } finally {
                        stopDrag()
                    }
                },
                onCancel = ::stopDrag
            )
            .boardColumnDrag(
                state = columnDrag,
                enabled = { liveBoard.canReorderColumns && !dragState.isDragging },
                onStart = {
                    if (liveCoordinator == null) stopScroll()
                    liveCoordinator?.setBlocked(MotionOrigin.CardDrag, true)
                },
                onDrop = {
                    if (liveBoard.canReorderColumns) {
                        columnDrag.drop(liveColumnIds, liveIsRtl)?.let(liveOnColumnOrderChanged)
                    }
                },
                onStop = ::stopDrag
            )
    ) {
        val columnPx = with(density) { COLUMN_WIDTH.roundToPx() }
        val gapPx = with(density) { columnGap.roundToPx() }
        val leadingPx = with(density) { BOARD_GUTTER.roundToPx() }
        val viewportWidthPx = constraints.maxWidth
        val contentWidth = 2L * leadingPx + (columnPx + gapPx).toLong() * board.columns.size - gapPx
        val limit = (contentWidth - viewportWidthPx).coerceAtLeast(0L).toFloat()
        LaunchedEffect(limit, board.columns.isNotEmpty()) {
            panLimit = limit
            if (board.columns.isNotEmpty()) {
                if (!panRestored && savedPan != null &&
                    restoreGeneration == (coordinator?.inputGeneration ?: scrollStore.inputGeneration)
                ) {
                    val index = resolveBoardAnchor(savedPan, columnIds)
                    panOffset = (index.toLong() * stride + savedPan.offset).toFloat()
                }
                panOffset = currentPanOffset()
                panRestored = true
            }
        }
        val todayIndex = columnIds.indexOf(board.calendar?.today?.toString())
        LaunchedEffect(todayRequest, todayIndex, limit) {
            if (todayRequest > 0 && todayIndex >= 0) {
                horizontal.scroll(MutatePriority.UserInput) {
                    scrollBy((todayIndex.toLong() * stride).toFloat() - currentPanOffset())
                    panRestored = true
                }
                onTodayRevealed(todayRequest)
            }
        }
        val visibleColumns by remember(board.columns.size, gapPx, leadingPx, columnPx, viewportWidthPx) {
            derivedStateOf {
                visibleBoardColumns(board.columns.size, currentPanOffset(), viewportWidthPx, columnPx, gapPx, leadingPx)
            }
        }
        val columnIndices = remember(board.columns.map { it.id }) {
            board.columns.mapIndexed { index, column -> column.id to index }.toMap()
        }
        if (board.columns.isEmpty()) {
            Box(
                Modifier.fillMaxSize().backgroundInput(coordinator, viewerId, enabled = true),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(R.string.dataview_board_no_objects),
                    style = BodyCalloutRegular,
                    color = colorResource(R.color.text_tertiary)
                )
            }
        } else {
            Box(
                Modifier.fillMaxSize()
                    .boardFlingTouchObserver(xFling, Orientation.Horizontal)
                    .scrollable(
                        state = horizontal,
                        orientation = Orientation.Horizontal,
                        enabled = !dragState.isDragging && columnDrag.source == null,
                        reverseDirection = !isRtl,
                        flingBehavior = xFling
                    )
                    .semantics {
                        horizontalScrollAxisRange = ScrollAxisRange(::currentPanOffset, { panLimit }, isRtl)
                        scrollBy { x, _ ->
                            scope.launch { horizontal.scroll { scrollBy(x) } }
                            true
                        }
                    }
            ) {
                LazyColumn(
                    state = vertical,
                    modifier = Modifier.fillMaxSize()
                        .boardFlingTouchObserver(yFling).then(verticalInput),
                    flingBehavior = yFling,
                    userScrollEnabled = !dragState.isDragging && columnDrag.source == null,
                    contentPadding = PaddingValues(bottom = clearance + 8.dp)
                ) {
                    stickyHeader(key = SWIMLANE_COLUMNS_HEADER) {
                        BoardHorizontalSlots(
                            indices = visibleColumns.toList(),
                            offset = ::currentPanOffset,
                            columnGap = columnGap,
                            modifier = Modifier.fillMaxWidth()
                                .background(colorResource(R.color.background_primary))
                                .onGloballyPositioned { coords ->
                                    val owner = boardCoordinates
                                    if (owner?.isAttached == true) {
                                        headerBottom = owner.localBoundingBoxOf(coords).bottom
                                    }
                                }
                                .padding(top = if (board.calendar != null) 4.dp else 12.dp, bottom = 4.dp)
                        ) { index ->
                            val column = board.columns[index]
                            key(column.id) {
                                val week = board.calendar
                                if (week != null) {
                                    CalendarDayHeader(
                                        column,
                                        isToday = week.today.toString() == column.id,
                                        modifier = (if (index != board.columns.lastIndex) {
                                            Modifier.calendarColumnDivider()
                                        } else Modifier).padding(horizontal = 8.dp)
                                    )
                                } else {
                                    SwimlaneColumnHeader(
                                        column, columnDrag.takeIf { board.canReorderColumns }, { boardCoordinates },
                                        boardColumnShift(columnIds, index, isRtl, board.canReorderColumns, onColumnOrderChanged),
                                        boardColumnShift(columnIds, index, !isRtl, board.canReorderColumns, onColumnOrderChanged)
                                    )
                                }
                            }
                        }
                    }
                    items(board.lanes, key = { "board-lane:${it.id}" }) { lane ->
                        val isCollapsed = lane.id in board.collapsedLaneIds
                        Column(Modifier.fillMaxWidth()) {
                            SwimlaneHeader(
                                lane = lane,
                                collapsed = isCollapsed,
                                onToggle = { onLaneCollapsedChanged(lane.id, !isCollapsed) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!isCollapsed) {
                                SwimlaneCells(
                                    lane = lane,
                                    columns = board.columns,
                                    columnIndices = columnIndices,
                                    visibleColumns = visibleColumns,
                                    panOffset = ::currentPanOffset,
                                    dragState = dragState,
                                    hoveredCell = hover,
                                    boardCoordinates = { boardCoordinates },
                                    onCardClick = onCardClick,
                                    canCreateObject = canCreateObject,
                                    onCreateInCell = onCreateInCell,
                                    calendar = board.calendar != null,
                                    columnGap = columnGap
                                )
                            }
                        }
                    }
                    if (hasPaging) {
                        item(key = SWIMLANE_PAGING_FOOTER) {
                            BoardHorizontalSlots(
                                indices = visibleColumns.toList(),
                                offset = ::currentPanOffset,
                                columnGap = columnGap,
                                modifier = Modifier.fillMaxWidth()
                            ) { index ->
                                val column = board.columns[index]
                                key(column.id) {
                                    val hasMore = column.hasLoadedRecords && column.cards.size < column.count
                                    val currentLoadMore by rememberUpdatedState(onColumnLoadMore)
                                    LaunchedEffect(footerVisible, hasMore, column.cards.size, column.count) {
                                        if (footerVisible && hasMore && requestedCounts[column.id] != column.cards.size) {
                                            requestedCounts[column.id] = column.cards.size
                                            currentLoadMore(column.id)
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                        if (hasMore || !column.hasLoadedRecords) {
                                            DotsLoadingIndicator(
                                                animating = true,
                                                animationSpecs = FadeAnimationSpecs(itemCount = 3),
                                                color = colorResource(R.color.glyph_active),
                                                size = ButtonSize.Small
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        BoardColumnDragFeedback(columnDrag, columnIds, isRtl, horizontal) { direction ->
            if (direction > 0) currentPanOffset() < panLimit else currentPanOffset() > 0f
        }
        BoardLiftedCard(dragState)
        pendingDrop?.let { drop ->
            BoardDropMenu(drop, onDismiss = { pendingDrop = null }) { add ->
                pendingDrop = null
                submit(drop, add)
            }
        }
    }

    LaunchedEffect(dragState.autoScroll, isRtl) {
        val direction = dragState.autoScroll * if (isRtl) -1 else 1
        if (direction == 0) return@LaunchedEffect
        horizontal.scroll {
            var previous = withFrameNanos { it }
            while (dragState.isDragging &&
                (if (direction > 0) currentPanOffset() < panLimit else currentPanOffset() > 0f)
            ) {
                val frame = withFrameNanos { it }
                scrollBy(boardAutoScrollDistance(direction, density.density, frame - previous))
                previous = frame
            }
        }
    }
    LaunchedEffect(dragState.verticalAutoScroll) {
        val direction = dragState.verticalAutoScroll
        if (direction == 0) return@LaunchedEffect
        val autoScroll: suspend () -> Unit = {
            vertical.scroll {
                var previous = withFrameNanos { it }
                while (dragState.isDragging &&
                    (if (direction > 0) vertical.canScrollForward else vertical.canScrollBackward)
                ) {
                    val frame = withFrameNanos { it }
                    scrollBy(boardAutoScrollDistance(direction, density.density, frame - previous))
                    previous = frame
                }
            }
        }
        if (connection == null) autoScroll() else connection.withOrigin(MotionOrigin.DragAutoScroll, autoScroll)
    }
}

@Composable
private fun SwimlaneColumnHeader(
    column: Viewer.Board.Column,
    drag: BoardColumnDragState?,
    boardCoordinates: () -> LayoutCoordinates?,
    onShiftLeft: (() -> Unit)?,
    onShiftRight: (() -> Unit)?
) {
    Row(
        Modifier.width(COLUMN_WIDTH).clip(RoundedCornerShape(8.dp))
            .background(column.backgroundColor?.let { light(it) } ?: colorResource(R.color.shape_tertiary))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoardColumnHeaderContent(column, drag, boardCoordinates, onShiftLeft, onShiftRight)
    }
}

@Composable
private fun SwimlaneHeader(
    lane: Viewer.Board.Lane,
    collapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier
) {
    val disclosure = stringResource(
        if (collapsed) R.string.dataview_board_lane_collapsed else R.string.dataview_board_lane_expanded
    )
    Row(
        modifier
            .testTag("board-lane:${lane.id}")
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = disclosure }
            .padding(horizontal = BOARD_GUTTER)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painterResource(if (collapsed) R.drawable.ic_arrow_right_18 else R.drawable.ic_arrow_down_18),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        BoardGroupIcon(lane.icon, lane.color)
        Text(lane.label, style = Title2, color = colorResource(R.color.text_primary),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SwimlaneCells(
    lane: Viewer.Board.Lane,
    columns: List<Viewer.Board.Column>,
    columnIndices: Map<Id, Int>,
    visibleColumns: IntRange,
    panOffset: () -> Float,
    dragState: BoardDragState,
    hoveredCell: String?,
    boardCoordinates: () -> LayoutCoordinates?,
    onCardClick: (Id) -> Unit,
    canCreateObject: Boolean,
    onCreateInCell: (Id, Id?) -> Unit,
    calendar: Boolean,
    columnGap: Dp
) {
    val occupiedIndices = remember(lane.cells.keys, columnIndices) {
        lane.cells.keys.mapNotNull(columnIndices::get)
    }
    val visible = remember(visibleColumns) { visibleColumns.toList() }
    // Occupied stacks determine height even when offscreen. Only visible empty cells need
    // composing, so a lane with one card remains lightweight across a large set of columns.
    val stackIndices = remember(occupiedIndices, visible) { (occupiedIndices + visible).distinct().sorted() }
    val minHeightPx = with(LocalDensity.current) { (if (canCreateObject) 60.dp else 58.dp).roundToPx() }
    Box(Modifier.fillMaxWidth()) {
        BoardHorizontalSlots(
            indices = visible,
            offset = panOffset,
            columnGap = columnGap,
            modifier = Modifier.matchParentSize(),
            fillHeight = true
        ) { index ->
            val column = columns[index]
            val address = BoardCellAddress(column.id, lane.id)
            DisposableEffect(address) {
                onDispose {
                    dragState.columnBounds.remove(address.key)
                    dragState.cardViewports.remove(address.key)
                }
            }
            val tint = when {
                hoveredCell == address.key && dragState.sourceColumnId != address.key ->
                    colorResource(R.color.shape_secondary)
                calendar -> Color.Transparent
                column.backgroundColor != null -> light(column.backgroundColor!!)
                else -> colorResource(R.color.shape_tertiary)
            }
            Box(
                Modifier.fillMaxSize()
                    .then(
                        if (!calendar) Modifier.clip(RoundedCornerShape(12.dp))
                        else if (index != columns.lastIndex) Modifier.calendarColumnDivider()
                        else Modifier
                    )
                    .background(tint)
                    .onGloballyPositioned { coordinates ->
                        val owner = boardCoordinates()
                        if (owner?.isAttached == true) {
                            val bounds = owner.localBoundingBoxOf(coordinates)
                            dragState.columnBounds[address.key] = bounds
                            dragState.cardViewports[address.key] = bounds
                        }
                    }
                    .testTag("board-cell:${lane.id}:${column.id}")
            )
        }
        BoardHorizontalSlots(
            indices = stackIndices,
            offset = panOffset,
            columnGap = columnGap,
            modifier = Modifier.fillMaxWidth(),
            minHeightPx = minHeightPx
        ) { index ->
            val column = columns[index]
            val address = BoardCellAddress(column.id, lane.id)
            key(column.id) {
                Column(
                    Modifier.fillMaxWidth().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    lane.cells[column.id].orEmpty().forEach { card ->
                        key(card.objectId) {
                            BoardCard(
                                card, address.key, dragState, boardCoordinates, onCardClick,
                                Modifier.testTag("board-card:${lane.id}:${column.id}:${card.objectId}")
                            )
                        }
                    }
                    if (canCreateObject) {
                        BoardAddCardButton(onClick = { onCreateInCell(column.id, lane.id) })
                    }
                }
            }
        }
    }
}
