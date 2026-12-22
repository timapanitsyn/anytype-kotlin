package com.anytypeio.anytype.domain.search

import com.anytypeio.anytype.core_models.DVFilter
import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.core_models.Relations
import com.anytypeio.anytype.core_models.primitives.SpaceId

/** Finds the page which owns the discussion in the given space. */
suspend fun SearchObjects.findDiscussionParent(space: SpaceId, discussion: Id): ObjectWrapper.Basic? =
    invoke(
        SearchObjects.Params(
            space = space,
            filters = listOf(
                DVFilter(
                    relation = Relations.DISCUSSION_ID,
                    condition = DVFilterCondition.IN,
                    value = listOf(discussion)
                )
            ),
            keys = listOf(Relations.ID, Relations.NAME, Relations.LAYOUT, Relations.SPACE_ID),
            limit = 1
        )
    ).getOrNull()?.firstOrNull { it.isValid }
