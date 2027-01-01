package com.anytypeio.anytype.planning

data class RecordGroup(val valueId: String, val sourceIndices: List<Int>)

fun planRecordGroups(valuesByRecord: List<List<String>>): List<RecordGroup> {
    val groups = linkedMapOf<String, MutableList<Int>>()
    valuesByRecord.forEachIndexed { index, values ->
        laneMembership(values, "").forEach { valueId ->
            groups.getOrPut(valueId) { mutableListOf() }.add(index)
        }
    }

    groups.remove("")?.let { groups[""] = it }
    return groups.map { (valueId, sourceIndices) -> RecordGroup(valueId, sourceIndices) }
}
