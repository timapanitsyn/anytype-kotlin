package com.anytypeio.anytype.core_ui.widgets.dv.board

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight

/** A viewport-width layout whose child coordinates come from the board's shared pan. */
@Composable
internal fun BoardHorizontalSlots(
    indices: List<Int>,
    offset: () -> Float,
    modifier: Modifier = Modifier,
    minHeightPx: Int = 0,
    fillHeight: Boolean = false,
    columnGap: Dp = BOARD_COLUMN_GAP,
    content: @Composable (Int) -> Unit
) {
    Layout(
        modifier = modifier,
        content = {
            indices.forEach { index ->
                key(index) { Box { content(index) } }
            }
        }
    ) { measurables, constraints ->
        val width = COLUMN_WIDTH.roundToPx()
        val stride = width + columnGap.roundToPx()
        val leading = BOARD_GUTTER.roundToPx()
        val columnConstraints = constraints.copy(
            minWidth = width,
            maxWidth = width,
            minHeight = if (fillHeight) constraints.maxHeight else 0
        )
        val placeables = measurables.map { it.measure(columnConstraints) }
        val desiredHeight = maxOf(minHeightPx, placeables.maxOfOrNull { it.height } ?: 0)
        layout(constraints.maxWidth, constraints.constrainHeight(desiredHeight)) {
            val scroll = offset().toInt()
            placeables.forEachIndexed { order, slot ->
                val x = leading + indices[order] * stride - scroll
                if (x + width > 0 && x < constraints.maxWidth) {
                    slot.placeRelative(x, 0)
                }
            }
        }
    }
}

/** Half-open viewport overlap. A gutter alone does not make its adjacent column visible. */
internal fun visibleBoardColumns(
    count: Int,
    offset: Float,
    viewportWidth: Int,
    columnWidth: Int,
    gap: Int,
    leading: Int
): IntRange {
    if (count == 0 || viewportWidth <= 0) return IntRange.EMPTY
    val stride = columnWidth + gap
    val left = offset.toInt() - leading
    val right = left + viewportWidth
    val start = Math.floorDiv(left - columnWidth, stride) + 1
    val end = Math.floorDiv(right - 1, stride)
    return start.coerceAtLeast(0)..end.coerceAtMost(count - 1)
}
