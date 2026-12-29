package com.anytypeio.anytype.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupLinksTest {
    @Test
    fun keepsValidLaneIdsInOrderAndRemovesDuplicates() {
        assertEquals(listOf("b", "a", "c"), laneMembership(listOf("b", "", "a", "b", "  ", "c"), "empty"))
    }

    @Test
    fun usesTheClientsEmptyLaneIdWhenNoLinksRemain() {
        assertEquals(listOf(""), laneMembership(emptyList(), ""))
        assertEquals(listOf("empty"), laneMembership(listOf("", " "), "empty"))
    }

    @Test
    fun movesOneLinkWhilePreservingOrderAndOtherLinks() {
        assertEquals(listOf("c", "b"), changeLinks(listOf("a", "c"), "a", "b", LinkAction.MOVE))
        assertEquals(listOf("b", "c"), changeLinks(listOf("a", "b", "c"), "a", "b", LinkAction.MOVE))
        assertEquals(listOf("a", "c"), changeLinks(listOf("a", "c"), "a", "a", LinkAction.MOVE))
    }

    @Test
    fun addsNewTargetsWithoutDuplicatingExistingOnes() {
        assertEquals(listOf("a", "c", "b"), changeLinks(listOf("a", "c"), "a", "b", LinkAction.ADD))
        assertEquals(listOf("a", "b"), changeLinks(listOf("a", "b"), "a", "b", LinkAction.ADD))
        assertNull(changeLinks(listOf("a", "c"), "a", "b", LinkAction.ADD, maxCount = 2))
    }

    @Test
    fun handlesMissingSourcesAndUnassignedGroups() {
        assertNull(changeLinks(listOf("c"), "a", "b", LinkAction.MOVE))
        assertNull(changeLinks(listOf("a"), "", "b", LinkAction.MOVE))
        assertNull(changeLinks(listOf("a", "c"), "a", "", LinkAction.MOVE))
        assertEquals(emptyList(), changeLinks(listOf("a"), "a", "", LinkAction.MOVE))
        assertEquals(listOf("b"), changeLinks(emptyList(), "", "b", LinkAction.MOVE, maxCount = 1))
        assertNull(changeLinks(emptyList(), "", "b", LinkAction.ADD))
        assertNull(changeLinks(listOf("a"), "a", "", LinkAction.ADD))
    }

    @Test
    fun removesASelectedLinkEvenWhenOtherLinksRemain() {
        assertEquals(listOf("c"), changeLinks(listOf("a", "c"), "a", "", LinkAction.REMOVE))
        assertEquals(emptyList(), changeLinks(listOf("a"), "a", "", LinkAction.REMOVE))
        assertNull(changeLinks(emptyList(), "", "", LinkAction.REMOVE))
    }

    @Test
    fun resolvesAddAccordingToTheFieldAndGroupLimits() {
        assertEquals(listOf("b"), changeAxisLinks(listOf("a"), "a", "b", LinkAction.ADD, multiple = false))
        assertEquals(listOf("b"), changeAxisLinks(listOf("a"), "a", "b", LinkAction.ADD, multiple = true, maxCount = 1))
        assertEquals(listOf("a", "b"), changeAxisLinks(listOf("a"), "a", "b", LinkAction.ADD, multiple = true))
        assertEquals(listOf("b"), changeAxisLinks(emptyList(), "", "b", LinkAction.ADD, multiple = true))
    }

    @Test
    fun movesCompositeGroupsAndKeepsUnrelatedTags() {
        assertEquals(listOf("keep", "blue"), moveGroupLinks(listOf("red", "green", "keep", "keep"), listOf("red", "green"), listOf("blue", "keep")))
        assertEquals(listOf("keep"), moveGroupLinks(listOf("red", "keep"), listOf("red"), emptyList()))
        assertEquals(listOf("keep", "blue"), moveGroupLinks(listOf("keep"), emptyList(), listOf("blue")))
    }
}
