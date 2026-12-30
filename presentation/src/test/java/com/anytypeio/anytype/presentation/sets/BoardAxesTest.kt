package com.anytypeio.anytype.presentation.sets

import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.DataViewGroup
import com.anytypeio.anytype.core_models.RelationFormat
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoardAxesTest {

    @Test
    fun `object groups query each individual link plus the empty column`() {
        val columns = boardColumnQueries(objectBoardGroups(setOf("two", "one")), "project")
        assertEquals(listOf(BOARD_EMPTY_GROUP_ID, "one", "two"), columns.map { it.columnId })
        assertEquals(DVFilterCondition.EMPTY, columns.first().filter.condition)
        assertEquals(DVFilterCondition.IN, columns[1].filter.condition)
        assertEquals(listOf("one"), columns[1].filter.value)
    }

    @Test
    fun `tag columns use individual membership even without lanes`() {
        assertTrue(BoardAxes(BoardAxis("category", RelationFormat.TAG)).usesLocalColumns)
        val original = listOf(
            DataViewGroup("single", DataViewGroup.Value.Tag(listOf("tag1"))),
            DataViewGroup("pair", DataViewGroup.Value.Tag(listOf("tag1", "tag2")))
        )
        val columns = boardColumnQueries(tagBoardGroups(original), "category")
        assertEquals(listOf(BOARD_EMPTY_GROUP_ID, "tag1", "tag2"), columns.map { it.columnId })
        assertEquals(listOf(DVFilterCondition.EMPTY, DVFilterCondition.IN, DVFilterCondition.IN),
            columns.map { it.filter.condition })
    }

    @Test
    fun `swapping changes axis orientation and keeps the independent card color property`() {
        val column = BoardAxis("project", RelationFormat.OBJECT)
        val lane = BoardAxis("status", RelationFormat.STATUS)
        val axes = BoardAxes(column, lane, cardColorKey = "priority")
        val swapped = axes.withSwappedAxes(true)

        assertEquals(BoardAxes(lane, column, cardColorKey = "priority"), swapped)
        assertEquals(axes, swapped.withSwappedAxes(true))
        assertFalse(swapped.usesLocalColumns)
        assertFalse(BoardAxes(BoardAxis("done", RelationFormat.CHECKBOX), lane).canSwap)
    }

    @Test
    fun `move preserves other links while add keeps source membership`() {
        val objects = BoardAxis("project", RelationFormat.OBJECT)
        val links = listOf("p1", "p2")
        assertEquals(BoardCardMove.Write(listOf("p2", "p3")),
            computeBoardLinkChange(objects, links, "p1", "p3", add = false))
        assertEquals(BoardCardMove.Write(listOf("p1", "p2", "p3")),
            computeBoardLinkChange(objects, links, "p1", "p3", add = true))
    }

    @Test
    fun `move to no value succeeds only after removing the last value`() {
        val tags = BoardAxis("category", RelationFormat.TAG)
        assertEquals(BoardCardMove.Ignore,
            computeBoardLinkChange(tags, listOf("a", "b"), "a", "", add = false))
        assertEquals(BoardCardMove.Write(null),
            computeBoardLinkChange(tags, listOf("a"), "a", "", add = false))
    }

    @Test
    fun `single value and maximum link counts apply to an add`() {
        val status = BoardAxis("status", RelationFormat.STATUS)
        val projects = BoardAxis("project", RelationFormat.OBJECT, maxCount = 2)
        assertEquals(BoardCardMove.Write(listOf("ready")),
            computeBoardLinkChange(status, "new", "new", "ready", add = true))
        assertEquals(BoardCardMove.Ignore,
            computeBoardLinkChange(projects, listOf("p1", "p2"), "p1", "p3", add = true))
    }
}
