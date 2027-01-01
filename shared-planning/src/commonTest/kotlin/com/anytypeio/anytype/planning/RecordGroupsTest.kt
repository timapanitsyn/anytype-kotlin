package com.anytypeio.anytype.planning

import kotlin.test.Test
import kotlin.test.assertEquals

class RecordGroupsTest {
    @Test
    fun keepsFirstSeenGroupOrderAndAssignsEachRecordToEveryUniqueValue() {
        assertEquals(
            listOf(
                RecordGroup("b", listOf(1, 3)),
                RecordGroup("a", listOf(1, 2)),
                RecordGroup("c", listOf(3)),
                RecordGroup("", listOf(0, 4)),
            ),
            planRecordGroups(
                listOf(emptyList(), listOf("b", "", "a", "b"), listOf("a"), listOf("c", "b"), listOf(" ", "\t")),
            ),
        )
    }

    @Test
    fun returnsOneEmptyGroupWhenEveryRecordHasNoValues() {
        assertEquals(
            listOf(RecordGroup("", listOf(0, 1, 2))),
            planRecordGroups(listOf(listOf(""), emptyList(), listOf(" "))),
        )
    }

    @Test
    fun omitsEmptyGroupWhenAllRecordsHaveValues() {
        assertEquals(listOf(RecordGroup("a", listOf(0))), planRecordGroups(listOf(listOf("a"))))
    }

    @Test
    fun returnsNoGroupsWhenThereAreNoRecords() {
        assertEquals(emptyList(), planRecordGroups(emptyList()))
    }
}
