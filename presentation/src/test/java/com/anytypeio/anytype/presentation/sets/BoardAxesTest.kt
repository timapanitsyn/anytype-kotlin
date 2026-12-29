package com.anytypeio.anytype.presentation.sets

import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.DataViewGroup
import com.anytypeio.anytype.core_models.RelationFormat
import org.junit.Test
import kotlin.test.assertEquals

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
    fun `a tag lane board groups columns by individual tags`() {
        val original = listOf(
            DataViewGroup("single", DataViewGroup.Value.Tag(listOf("tag1"))),
            DataViewGroup("pair", DataViewGroup.Value.Tag(listOf("tag1", "tag2")))
        )
        val columns = boardColumnQueries(tagBoardGroups(original), "category")
        assertEquals(listOf("tag1", "tag2", BOARD_EMPTY_GROUP_ID), columns.map { it.columnId })
        assertEquals(listOf(DVFilterCondition.IN, DVFilterCondition.IN, DVFilterCondition.EMPTY),
            columns.map { it.filter.condition })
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
