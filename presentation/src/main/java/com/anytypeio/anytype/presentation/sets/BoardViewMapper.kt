package com.anytypeio.anytype.presentation.sets

import com.anytypeio.anytype.core_models.DVViewer
import com.anytypeio.anytype.core_models.DataViewGroup
import com.anytypeio.anytype.core_models.GroupOrder
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.Key
import com.anytypeio.anytype.core_models.ObjectOrder
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.RelationFormat
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.UrlBuilder
import com.anytypeio.anytype.core_models.ViewGroup
import com.anytypeio.anytype.core_models.ui.objectIcon
import com.anytypeio.anytype.domain.objects.ObjectStore
import com.anytypeio.anytype.domain.objects.StoreOfObjectTypes
import com.anytypeio.anytype.domain.objects.StoreOfRelations
import com.anytypeio.anytype.domain.primitives.FieldParser
import com.anytypeio.anytype.domain.resources.StringResourceProvider
import com.anytypeio.anytype.planning.laneMembership
import com.anytypeio.anytype.planning.firstCardColor
import com.anytypeio.anytype.presentation.sets.model.Viewer

/**
 * Group id for objects that have no value for the board's group relation.
 */
const val BOARD_EMPTY_GROUP_ID = "empty"

/** Canonical columns before visibility filtering, including the synthetic empty group. */
fun boardColumnIds(groups: List<DataViewGroup>): List<Id> {
    if (groups.isEmpty()) return emptyList()
    val emptyGroupId = groups.firstOrNull { it.value is DataViewGroup.Value.Empty }?.id
        ?: BOARD_EMPTY_GROUP_ID
    return buildList {
        if (groups.none { it.value is DataViewGroup.Value.Checkbox } &&
            groups.none { it.id == emptyGroupId }
        ) add(emptyGroupId)
        groups.forEach { add(it.id) }
    }.distinct()
}

/**
 * Builds the columns of a [Viewer.Board] (Kanban) view from the backend group subscription
 * [groups] — canonical group ids, empty option columns, Checkbox / Tag combination groups,
 * ordering and hidden state. Each column's cards come from its own paged record subscription
 * ([recordsByColumn] / [countsByColumn]). Until the groups load this returns no columns (the
 * board shows its loading/empty state); there is no client-side record-bucketing fallback.
 */
suspend fun DVViewer.buildBoardViews(
    relations: List<ObjectWrapper.Relation>,
    urlBuilder: UrlBuilder,
    objectStore: ObjectStore,
    objectOrders: List<ObjectOrder>,
    storeOfRelations: StoreOfRelations,
    fieldParser: FieldParser,
    storeOfObjectTypes: StoreOfObjectTypes,
    stringResourceProvider: StringResourceProvider,
    groupOptions: Map<Id, ObjectWrapper.Option> = emptyMap(),
    groupOrder: GroupOrder? = null,
    groups: List<DataViewGroup> = emptyList(),
    // Per-column record ids + backend totals, one paged subscription per column (keyed by column id).
    recordsByColumn: Map<Id, List<Id>> = emptyMap(),
    countsByColumn: Map<Id, Int> = emptyMap(),
    axisObjects: Map<Id, ObjectWrapper.Basic> = emptyMap(),
    cardColorKey: Key? = null,
    columnOrder: List<Id> = emptyList()
): List<Viewer.Board.Column> {
    if (groups.isEmpty()) return emptyList()
    return buildColumnsFromGroups(
        groups = groups,
        recordsByColumn = recordsByColumn,
        countsByColumn = countsByColumn,
        relations = relations,
        urlBuilder = urlBuilder,
        objectStore = objectStore,
        objectOrders = objectOrders,
        fieldParser = fieldParser,
        storeOfObjectTypes = storeOfObjectTypes,
        stringResourceProvider = stringResourceProvider,
        groupOptions = groupOptions,
        groupOrder = groupOrder,
        axisObjects = axisObjects,
        cardColorKey = cardColorKey,
        columnOrder = columnOrder
    )
}

// region Backend-group-driven columns

private suspend fun DVViewer.buildColumnsFromGroups(
    groups: List<DataViewGroup>,
    recordsByColumn: Map<Id, List<Id>>,
    countsByColumn: Map<Id, Int>,
    relations: List<ObjectWrapper.Relation>,
    urlBuilder: UrlBuilder,
    objectStore: ObjectStore,
    objectOrders: List<ObjectOrder>,
    fieldParser: FieldParser,
    storeOfObjectTypes: StoreOfObjectTypes,
    stringResourceProvider: StringResourceProvider,
    groupOptions: Map<Id, ObjectWrapper.Option>,
    groupOrder: GroupOrder?,
    axisObjects: Map<Id, ObjectWrapper.Basic>,
    cardColorKey: Key?,
    columnOrder: List<Id>
): List<Viewer.Board.Column> {
    val filteredRelations = filteredRelations(relations)
    val emptyGroupId = groups.firstOrNull { it.value is DataViewGroup.Value.Empty }?.id ?: BOARD_EMPTY_GROUP_ID
    // Checkbox boards are exhaustively split into true/false groups by the backend — there
    // is no "No value" state, so don't synthesize an empty column (it would render as a live
    // drop target that writes `checked = false`).
    val orderedIds = boardColumnIds(groups)

    val columns = orderedIds.map { gid ->
        val group = groups.firstOrNull { it.id == gid }
        // Each column's records come from its own paged subscription (keyed by column id).
        val recordIds = recordsByColumn[gid].orEmpty().distinct()
        val orderIds = objectOrders.find { it.group == gid }?.ids.orEmpty()
        val orderIndex = orderIds.withIndex().associate { (i, id) -> id to i }
        val columnColor = groupColor(gid, group, groupOrder, groupOptions, objectStore)
        // The column background is tinted with its group color only when "Color columns" is on.
        val columnBackgroundColor = if (groupBackgroundColors) columnColor else null
        val cards = recordIds
            .mapNotNull { objectStore.get(it) }
            .filter { it.isValid }
            .sortedBy { orderIndex[it.id] ?: Int.MAX_VALUE }
            .map { obj ->
                val color = cardColorKey?.let { key ->
                    firstCardColor(boardLinkIds(obj.map[key]).mapNotNull { groupOptions[it]?.color })
                }
                obj.toCard(
                    urlBuilder, viewerRelations, objectStore, filteredRelations, fieldParser,
                    storeOfObjectTypes, hideIcon, color
                )
            }
        val linkedObject = (group?.value as? DataViewGroup.Value.Link)
            ?.takeIf { it.format == RelationFormat.OBJECT }
            ?.let { axisObjects[it.id] ?: objectStore.get(it.id) }
        Viewer.Board.Column(
            id = gid,
            label = groupLabel(gid, group, emptyGroupId, groupOptions, objectStore, stringResourceProvider, linkedObject),
            color = columnColor,
            backgroundColor = columnBackgroundColor,
            cards = cards,
            count = countsByColumn[gid] ?: cards.size,
            hasLoadedRecords = gid in countsByColumn,
            icon = linkedObject?.objectIcon(urlBuilder)
        )
    }

    val viewGroups = groupOrder?.viewGroups.orEmpty()
    val visible = when {
        // Manual arrangement (drag / hide) always wins.
        viewGroups.isNotEmpty() -> applyGroupOrder(columns, groupOrder)
        // Tag (multi-select) boards: the backend returns groups in local-DB order,
        // which differs per device, so sort deterministically to match desktop.
        groups.any { it.value is DataViewGroup.Value.Tag || it.value is DataViewGroup.Value.Link } ->
            sortGroupsByDefault(columns, groups, emptyGroupId)
        // Other boards (status / checkbox): keep the backend order as-is.
        else -> columns
    }
    if (columnOrder.isEmpty()) return visible
    val rank = columnOrder.withIndex().associate { it.value to it.index }
    return visible.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
}

/**
 * Default column order for a Tag (multi-select) board when the user hasn't manually
 * arranged columns (no saved [GroupOrder]). The backend returns groups in local-database
 * order, which differs per device in a local-first app; this produces a deterministic,
 * desktop-matching order instead: the empty ("No value") column first, then multi-tag
 * combination groups before single-tag groups (mirroring the backend's raw-id-length
 * ordering), and alphabetically by label within each tier. Status / checkbox boards keep
 * the backend order.
 */
private fun sortGroupsByDefault(
    columns: List<Viewer.Board.Column>,
    groups: List<DataViewGroup>,
    emptyGroupId: Id
): List<Viewer.Board.Column> {
    val tagCount = groups.associate { group ->
        group.id to ((group.value as? DataViewGroup.Value.Tag)?.ids?.size ?: 1)
    }
    return columns.sortedWith(
        compareBy<Viewer.Board.Column> { if (it.id == emptyGroupId) 0 else 1 }
            .thenByDescending { tagCount[it.id] ?: 1 }
            .thenBy { it.label.lowercase() }
    )
}

private suspend fun groupLabel(
    gid: Id,
    group: DataViewGroup?,
    emptyGroupId: Id,
    groupOptions: Map<Id, ObjectWrapper.Option>,
    store: ObjectStore,
    stringResourceProvider: StringResourceProvider,
    linkedObject: ObjectWrapper.Basic?
): String {
    if (gid == emptyGroupId) return stringResourceProvider.getKanbanEmptyColumnTitle()
    return when (val v = group?.value) {
        is DataViewGroup.Value.Link -> when (v.format) {
            RelationFormat.OBJECT -> linkedObject?.name
            else -> optionName(v.id, groupOptions, store)
        }?.takeIf { it.isNotBlank() } ?: stringResourceProvider.getUntitledObjectTitle()
        is DataViewGroup.Value.Status ->
            optionName(v.id, groupOptions, store) ?: stringResourceProvider.getKanbanEmptyColumnTitle()
        is DataViewGroup.Value.Tag ->
            v.ids.mapNotNull { optionName(it, groupOptions, store) }
                .joinToString(", ")
                .ifBlank { stringResourceProvider.getKanbanEmptyColumnTitle() }
        is DataViewGroup.Value.Checkbox -> stringResourceProvider.getKanbanCheckboxGroupTitle(v.checked)
        // Date boards aren't supported (Date groups are filtered out of the column query);
        // never surface a raw group id as a label if one somehow reaches here.
        is DataViewGroup.Value.Date -> stringResourceProvider.getKanbanEmptyColumnTitle()
        is DataViewGroup.Value.Empty, null -> stringResourceProvider.getKanbanEmptyColumnTitle()
    }
}

private suspend fun groupColor(
    gid: Id,
    group: DataViewGroup?,
    groupOrder: GroupOrder?,
    groupOptions: Map<Id, ObjectWrapper.Option>,
    store: ObjectStore
): String? {
    val background = groupOrder?.viewGroups
        ?.firstOrNull { it.groupId == gid }
        ?.backgroundColor
        ?.takeIf { it.isNotBlank() }
    if (background != null) return background
    return when (val v = group?.value) {
        is DataViewGroup.Value.Link -> if (v.format == RelationFormat.OBJECT) null else optionColor(v.id, groupOptions, store)
        is DataViewGroup.Value.Status -> optionColor(v.id, groupOptions, store)
        is DataViewGroup.Value.Tag -> v.ids.firstNotNullOfOrNull { optionColor(it, groupOptions, store) }
        else -> null
    }
}

private suspend fun optionName(
    id: Id,
    groupOptions: Map<Id, ObjectWrapper.Option>,
    store: ObjectStore
): String? = groupOptions[id]?.name?.takeIf { it.isNotBlank() }
    ?: store.get(id)?.name?.takeIf { it.isNotBlank() }

private suspend fun optionColor(
    id: Id,
    groupOptions: Map<Id, ObjectWrapper.Option>,
    store: ObjectStore
): String? = groupOptions[id]?.color?.takeIf { it.isNotBlank() }
    ?: store.get(id)?.relationOptionColor?.takeIf { it.isNotBlank() }

// endregion

// region Shared helpers

internal fun DVViewer.filteredRelations(
    relations: List<ObjectWrapper.Relation>
): List<ObjectWrapper.Relation> = viewerRelations.mapNotNull { setting ->
    if (setting.isVisible && setting.key != Relations.NAME) {
        relations.find { it.key == setting.key }
    } else {
        null
    }
}

internal suspend fun ObjectWrapper.Basic.toCard(
    urlBuilder: UrlBuilder,
    viewerRelations: List<com.anytypeio.anytype.core_models.DVViewerRelation>,
    store: ObjectStore,
    filteredRelations: List<ObjectWrapper.Relation>,
    fieldParser: FieldParser,
    storeOfObjectTypes: StoreOfObjectTypes,
    hideIcon: Boolean,
    backgroundColor: String?
): Viewer.Board.Card {
    val content = buildCardContent(
        urlBuilder = urlBuilder,
        viewerRelations = viewerRelations,
        store = store,
        filteredRelations = filteredRelations,
        fieldParser = fieldParser,
        storeOfObjectTypes = storeOfObjectTypes
    )
    return Viewer.Board.Card(
        objectId = id,
        name = content.name,
        icon = content.icon,
        relations = content.relations,
        hideIcon = hideIcon,
        backgroundColor = backgroundColor
    )
}

private fun applyGroupOrder(
    columns: List<Viewer.Board.Column>,
    groupOrder: GroupOrder?
): List<Viewer.Board.Column> {
    val viewGroups = groupOrder?.viewGroups.orEmpty()
    // No saved order: keep the backend (ObjectGroupsSubscribe) order as-is.
    if (viewGroups.isEmpty()) return columns
    // Order columns by the saved per-group index (drag-and-drop position); drop
    // hidden groups. Groups without a stored index keep their backend order.
    val hidden = viewGroups.filter { it.isHidden }.map { it.groupId }.toSet()
    val rank = viewGroups.associate { it.groupId to it.index }
    return columns
        .filter { it.id !in hidden }
        .sortedBy { rank[it.id] ?: Int.MAX_VALUE }
}

internal fun reorderedBoardViewGroups(
    knownIds: List<Id>,
    previous: List<ViewGroup>,
    orderedVisibleIds: List<Id>
): List<ViewGroup> {
    val byId = previous.associateBy { it.groupId }
    val slots = (previous.sortedBy { it.index }.map { it.groupId } + knownIds).distinct()
    val visible = orderedVisibleIds.toSet()
    val newOrder = orderedVisibleIds.iterator()
    return slots.mapIndexed { index, slot ->
        val id = if (slot in visible) newOrder.next() else slot
        byId[id]?.copy(index = index) ?: ViewGroup(
            groupId = id,
            index = index,
            isHidden = false,
            backgroundColor = ""
        )
    }
}

// endregion

suspend fun buildBoardLanes(
    axis: BoardAxis,
    columns: List<Viewer.Board.Column>,
    knownIds: Set<Id>,
    axisObjects: Map<Id, ObjectWrapper.Basic>,
    groupOptions: Map<Id, ObjectWrapper.Option>,
    store: ObjectStore,
    urlBuilder: UrlBuilder,
    strings: StringResourceProvider
): List<Viewer.Board.Lane> {
    val cells = mutableMapOf<Id, MutableMap<Id, MutableList<Viewer.Board.Card>>>()
    val membership = mutableMapOf<Id, List<Id>>()
    for (column in columns) {
        for (card in column.cards) {
            val lanes = membership.getOrPut(card.objectId) {
                val objectDetails = store.get(card.objectId)
                laneMembership(boardLinkIds(objectDetails?.map?.get(axis.key)), BOARD_EMPTY_GROUP_ID)
            }
            for (lane in lanes) {
                cells.getOrPut(lane) { mutableMapOf() }
                    .getOrPut(column.id) { mutableListOf() }
                    .add(card)
            }
        }
    }
    return (knownIds + cells.keys + BOARD_EMPTY_GROUP_ID).map { id ->
        val linkedObject = if (axis.format == RelationFormat.OBJECT) axisObjects[id] ?: store.get(id) else null
        val label = when {
            id == BOARD_EMPTY_GROUP_ID -> strings.getKanbanEmptyColumnTitle()
            linkedObject != null -> linkedObject.name
            else -> optionName(id, groupOptions, store)
        }
        Viewer.Board.Lane(
            id = id,
            label = label?.takeIf { it.isNotBlank() } ?: strings.getUntitledObjectTitle(),
            icon = linkedObject?.objectIcon(urlBuilder),
            color = if (id == BOARD_EMPTY_GROUP_ID || axis.format == RelationFormat.OBJECT) null
                else optionColor(id, groupOptions, store),
            cells = cells[id].orEmpty()
        )
    }.sortedWith(compareBy<Viewer.Board.Lane> { it.id == BOARD_EMPTY_GROUP_ID }
        .thenBy { it.label.lowercase() }
        .thenBy { it.id })
}
