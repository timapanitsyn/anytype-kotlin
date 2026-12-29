package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.core_ui.extensions.light
import com.anytypeio.anytype.core_ui.views.BodyCalloutRegular
import com.anytypeio.anytype.core_ui.views.ButtonSize
import com.anytypeio.anytype.core_ui.views.Caption1Regular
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

private val BOARD_GUTTER = 16.dp
private val BOARD_COLUMN_GAP = 12.dp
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
    bottomContentInset: Dp
) {
    val viewerId = board.scrollKey()
    val horizontal = rememberScrollState()
    val vertical = rememberLazyListState()
    val dragState = remember { BoardDragState() }
    val collapsed = remember { mutableStateMapOf<Id, Boolean>() }
    val requestedCounts = remember { mutableMapOf<Id, Int>() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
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

    fun viewport(): Rect {
        val size = boardCoordinates?.size
        return Rect(0f, headerBottom, size?.width?.toFloat() ?: 0f,
            ((size?.height ?: 0) - liveClearancePx).coerceAtLeast(headerBottom))
    }

    val cells = remember(board.lanes, board.columns.map { it.id }) {
        buildMap {
            board.lanes.forEach { lane ->
                board.columns.forEach { column ->
                    val address = BoardCellAddress(column.id, lane.id)
                    put(address.key, address)
                }
            }
        }
    }
    val liveCells by rememberUpdatedState(cells)
    fun targetAt(point: Offset): BoardCellAddress? {
        if (!viewport().contains(point)) return null
        return dragState.columnBounds.entries.firstOrNull { it.value.contains(point) }
            ?.key?.let(liveCells::get)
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
        liveCoordinator?.setBlocked(MotionOrigin.CardDrag, false)
    }
    fun submit(drop: BoardDrop, add: Boolean) {
        if (drop.isValid(liveBoard) && (!add || drop.canAdd(liveBoard))) {
            liveMove(drop.cardId, drop.source.columnId, drop.target.columnId,
                drop.source.laneId, drop.target.laneId, add)
        }
    }
    DisposableEffect(Unit) {
        registerDragCancellation {
            pendingDrop = null
            stopDrag()
        }
        registerDragValidation { next ->
            val cardId = dragState.draggedCard?.objectId
            val source = dragState.sourceColumnId?.let(liveCells::get)
            if (source != null && cardId != null && (!next.canMove || !next.hasCardInCell(cardId, source))) {
                stopDrag()
            }
            if (pendingDrop?.isValid(next) == false) pendingDrop = null
        }
        onDispose {
            stopDrag()
            registerDragCancellation {}
            registerDragValidation {}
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
                canMove = { liveBoard.canMove },
                beforeHit = { if (liveCoordinator == null) stopScroll() },
                hitAt = ::hitAt,
                onStart = { liveCoordinator?.setBlocked(MotionOrigin.CardDrag, true) },
                onMove = { delta, edge ->
                    val bounds = viewport()
                    dragState.drag(delta, bounds.width.toInt(), edge, bounds)
                },
                onDrop = {
                    val cardId = dragState.draggedCard?.objectId
                    val source = dragState.sourceColumnId?.let(liveCells::get)
                    val target = targetAt(dragState.pointer)
                    if (cardId != null && source != null && target != null) {
                        val drop = BoardDrop(cardId, source, target, dragState.pointer)
                        if (drop.isValid(liveBoard)) {
                            if (drop.canAdd(liveBoard)) pendingDrop = drop else submit(drop, false)
                        }
                    }
                    stopDrag()
                },
                onCancel = ::stopDrag
            )
    ) {
        val viewportWidth = maxWidth
        val columnWidthPx = with(density) { (COLUMN_WIDTH + BOARD_COLUMN_GAP).toPx() }
        val leadingPx = with(density) { BOARD_GUTTER.toPx() }
        val viewportWidthPx = with(density) { viewportWidth.toPx() }
        val gridWidth = maxOf(viewportWidth,
            BOARD_GUTTER * 2 + (COLUMN_WIDTH + BOARD_COLUMN_GAP) * board.columns.size - BOARD_COLUMN_GAP)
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
                    .horizontalScroll(horizontal, enabled = !dragState.isDragging, flingBehavior = xFling)
            ) {
                LazyColumn(
                    state = vertical,
                    modifier = Modifier.width(gridWidth).fillMaxHeight()
                        .boardFlingTouchObserver(yFling).then(verticalInput),
                    flingBehavior = yFling,
                    userScrollEnabled = !dragState.isDragging,
                    contentPadding = PaddingValues(bottom = clearance + 8.dp)
                ) {
                    stickyHeader(key = "board-swimlane-columns") {
                        Row(
                            Modifier.fillMaxWidth()
                                .background(colorResource(R.color.background_primary))
                                .onGloballyPositioned { coords ->
                                    val owner = boardCoordinates
                                    if (owner?.isAttached == true) {
                                        headerBottom = owner.localBoundingBoxOf(coords).bottom
                                    }
                                }
                                .padding(start = BOARD_GUTTER, end = BOARD_GUTTER, top = 12.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(BOARD_COLUMN_GAP)
                        ) {
                            board.columns.forEach { column ->
                                key(column.id) { SwimlaneColumnHeader(column) }
                            }
                        }
                    }
                    items(board.lanes, key = { "board-lane:${it.id}" }) { lane ->
                        val isCollapsed = collapsed[lane.id] == true
                        Column(Modifier.fillMaxWidth()) {
                            SwimlaneHeader(
                                lane = lane,
                                collapsed = isCollapsed,
                                onToggle = { collapsed[lane.id] = !isCollapsed },
                                modifier = Modifier.offset { IntOffset(horizontal.value, 0) }
                                    .width(viewportWidth)
                            )
                            if (!isCollapsed) {
                                SwimlaneCells(
                                    lane = lane,
                                    columns = board.columns,
                                    dragState = dragState,
                                    hoveredCell = hover,
                                    boardCoordinates = { boardCoordinates },
                                    onCardClick = onCardClick,
                                    canCreateObject = canCreateObject,
                                    onCreateInCell = onCreateInCell
                                )
                            }
                        }
                    }
                    if (board.columns.any { !it.hasLoadedRecords || it.cards.size < it.count }) {
                        item(key = SWIMLANE_PAGING_FOOTER) {
                            Row(
                                Modifier.padding(start = BOARD_GUTTER, end = BOARD_GUTTER),
                                horizontalArrangement = Arrangement.spacedBy(BOARD_COLUMN_GAP)
                            ) {
                                board.columns.forEachIndexed { index, column ->
                                    key(column.id) {
                                        val inViewport by remember(index, leadingPx, columnWidthPx, viewportWidthPx) {
                                            derivedStateOf {
                                                val left = leadingPx + index * columnWidthPx - horizontal.value
                                                left < viewportWidthPx && left + columnWidthPx > 0f
                                            }
                                        }
                                        val hasMore = column.hasLoadedRecords && column.cards.size < column.count
                                        val mayPage = footerVisible && inViewport && hasMore
                                        val currentLoadMore by rememberUpdatedState(onColumnLoadMore)
                                        LaunchedEffect(mayPage, column.cards.size, column.count) {
                                            if (mayPage && requestedCounts[column.id] != column.cards.size) {
                                                requestedCounts[column.id] = column.cards.size
                                                currentLoadMore(column.id)
                                            }
                                        }
                                        Box(Modifier.width(COLUMN_WIDTH).height(48.dp),
                                            contentAlignment = Alignment.Center) {
                                            if (inViewport && (hasMore || !column.hasLoadedRecords)) {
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
                (if (direction > 0) horizontal.canScrollForward else horizontal.canScrollBackward)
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
private fun SwimlaneColumnHeader(column: Viewer.Board.Column) {
    Row(
        Modifier.width(COLUMN_WIDTH).clip(RoundedCornerShape(8.dp))
            .background(column.backgroundColor?.let { light(it) } ?: colorResource(R.color.shape_tertiary))
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
    dragState: BoardDragState,
    hoveredCell: String?,
    boardCoordinates: () -> LayoutCoordinates?,
    onCardClick: (Id) -> Unit,
    canCreateObject: Boolean,
    onCreateInCell: (Id, Id?) -> Unit
) {
    Box(Modifier.fillMaxWidth().padding(horizontal = BOARD_GUTTER)) {
        // The card stacks establish the lane's height. A separate layer stretches each tint
        // and drop target to that height, even for an empty cell beside a long card stack.
        Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(BOARD_COLUMN_GAP)) {
            columns.forEach { column ->
                val address = BoardCellAddress(column.id, lane.id)
                key(column.id) {
                    DisposableEffect(address) {
                        onDispose {
                            dragState.columnBounds.remove(address.key)
                            dragState.cardViewports.remove(address.key)
                        }
                    }
                    val tint = when {
                        hoveredCell == address.key && dragState.sourceColumnId != address.key ->
                            colorResource(R.color.shape_secondary)
                        column.backgroundColor != null -> light(column.backgroundColor!!)
                        else -> colorResource(R.color.shape_tertiary)
                    }
                    Box(
                        Modifier.width(COLUMN_WIDTH).fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp)).background(tint)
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
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BOARD_COLUMN_GAP)) {
            columns.forEach { column ->
                val address = BoardCellAddress(column.id, lane.id)
                key(column.id) {
                    Column(
                        Modifier.width(COLUMN_WIDTH).heightIn(min = 58.dp).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        lane.cells[column.id].orEmpty().forEach { card ->
                            key(card.objectId) {
                                BoardCard(card, address.key, dragState, boardCoordinates, onCardClick,
                                    Modifier.testTag("board-card:${lane.id}:${column.id}:${card.objectId}"))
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
}
