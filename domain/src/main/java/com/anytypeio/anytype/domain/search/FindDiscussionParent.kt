package com.anytypeio.anytype.domain.search

import com.anytypeio.anytype.core_models.DVFilter
import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.primitives.SpaceId

/** A known discussion can have an owner whose details are still syncing or have been removed. */
data class DiscussionTarget(val parent: ObjectWrapper.Basic?)

suspend fun SearchObjects.findDiscussionParent(space: SpaceId, discussion: Id): ObjectWrapper.Basic? =
    resolveDiscussionTarget(space, discussion)?.parent

suspend fun SearchObjects.resolveDiscussionTarget(space: SpaceId, discussion: Id): DiscussionTarget? {
    val parent = invoke(
        SearchObjects.Params(
            space = space,
            filters = listOf(
                DVFilter(
                    relation = Relations.DISCUSSION_ID,
                    condition = DVFilterCondition.IN,
                    value = listOf(discussion)
                )
            ),
            keys = discussionParentKeys,
            limit = 1
        )
    ).getOrNull()?.firstOrNull { it.isValid && it.isDeleted != true && it.isArchived != true }
    if (parent != null) return DiscussionTarget(parent)

    val target = findById(space, discussion, listOf(Relations.ID, Relations.LAYOUT, Relations.UNIQUE_KEY))
    if (target?.layout != ObjectType.Layout.DISCUSSION) return null

    // Heart derives the discussion's unique key from the owner id. The discussion can
    // already be indexed while the reciprocal discussionId relation is still syncing.
    val ownerId = target.uniqueKey
        ?.takeIf { it.startsWith(DISCUSSION_KEY_PREFIX) }
        ?.removePrefix(DISCUSSION_KEY_PREFIX)
        ?.takeIf { it.isNotBlank() && it != discussion }
    return DiscussionTarget(
        parent = ownerId?.let { findById(space, it, discussionParentKeys) }
            ?.takeIf { it.isDeleted != true && it.isArchived != true }
    )
}

private suspend fun SearchObjects.findById(
    space: SpaceId,
    id: Id,
    keys: List<Id>
): ObjectWrapper.Basic? = invoke(
    SearchObjects.Params(
        space = space,
        filters = listOf(DVFilter(relation = Relations.ID, condition = DVFilterCondition.EQUAL, value = id)),
        keys = keys,
        limit = 1
    )
).getOrNull()?.firstOrNull { it.isValid && it.id == id }

private val discussionParentKeys = listOf(
    Relations.ID, Relations.NAME, Relations.LAYOUT, Relations.IS_DELETED, Relations.IS_ARCHIVED
)
private const val DISCUSSION_KEY_PREFIX = "discussion-"
