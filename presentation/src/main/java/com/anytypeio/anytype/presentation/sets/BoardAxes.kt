package com.anytypeio.anytype.presentation.sets

import com.anytypeio.anytype.core_models.DataViewGroup
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.Key
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.RelationFormat
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.planning.LinkAction
import com.anytypeio.anytype.planning.changeAxisLinks
import com.anytypeio.anytype.planning.distinctLinkIds

data class BoardAxis(
    val key: Key,
    val format: RelationFormat?,
    val maxCount: Int = 0,
    val isReadOnly: Boolean = false
) {
    val usesMembership get() = format == RelationFormat.OBJECT || format == RelationFormat.TAG
    val canAdd get() = usesMembership && maxCount != 1 && !isReadOnly
}

data class BoardAxes(
    val column: BoardAxis?,
    val lane: BoardAxis? = null,
    val cardColorKey: Key? = null
) {
    val usesLocalColumns: Boolean
        get() = column?.usesMembership == true

    val canSwap: Boolean
        get() = column?.format in BOARD_LANE_FORMATS && lane?.format in BOARD_LANE_FORMATS

    fun withSwappedAxes(swapped: Boolean): BoardAxes =
        if (swapped && canSwap) copy(column = lane, lane = column) else this
}

fun ObjectWrapper.Relation.toBoardAxis() = BoardAxis(
    key = key,
    format = format,
    maxCount = (map[Relations.MAX_COUNT] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
    isReadOnly = isReadonlyValue
)

internal fun boardLinkIds(value: Any?): List<Id> = distinctLinkIds(when (value) {
    is String -> listOf(value)
    is List<*> -> value.filterIsInstance<String>()
    else -> emptyList()
})

internal fun objectBoardGroups(ids: Collection<Id>): List<DataViewGroup> =
    listOf(DataViewGroup(BOARD_EMPTY_GROUP_ID, DataViewGroup.Value.Empty)) +
        ids.sorted().map { DataViewGroup(it, DataViewGroup.Value.Link(it, RelationFormat.OBJECT)) }

internal fun tagBoardGroups(groups: List<DataViewGroup>): List<DataViewGroup> {
    val tags = groups.flatMap { (it.value as? DataViewGroup.Value.Tag)?.ids.orEmpty() }
        .filter(String::isNotBlank)
        .distinct()
    val otherGroups = groups.filter { it.value !is DataViewGroup.Value.Tag }
    val emptyGroup = if (otherGroups.none { it.value == DataViewGroup.Value.Empty }) {
        listOf(DataViewGroup(BOARD_EMPTY_GROUP_ID, DataViewGroup.Value.Empty))
    } else {
        emptyList()
    }
    return emptyGroup + otherGroups +
        tags.map { DataViewGroup(it, DataViewGroup.Value.Link(it, RelationFormat.TAG)) }
}

internal val BOARD_CARD_COLOR_FORMATS = setOf(RelationFormat.STATUS, RelationFormat.TAG)

internal fun computeBoardLinkChange(
    axis: BoardAxis,
    current: Any?,
    source: Id,
    target: Id,
    add: Boolean
): BoardCardMove {
    if (axis.isReadOnly) return BoardCardMove.Ignore
    val currentIds = boardLinkIds(current)
    val next = changeAxisLinks(
        values = currentIds,
        source = source,
        target = target,
        action = if (add) LinkAction.ADD else LinkAction.MOVE,
        multiple = axis.usesMembership,
        maxCount = if (axis.format == RelationFormat.STATUS) 1 else axis.maxCount
    ) ?: return BoardCardMove.Ignore
    return BoardCardMove.Write(next.takeIf { it.isNotEmpty() })
}
