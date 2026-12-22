package com.anytypeio.anytype.navigation

import androidx.navigation.NavController
import com.anytypeio.anytype.R
import com.anytypeio.anytype.core_models.Id
import com.anytypeio.anytype.core_models.ObjectType
import com.anytypeio.anytype.core_models.ObjectWrapper
import com.anytypeio.anytype.ui.discussions.DiscussionFragment
import com.anytypeio.anytype.ui.editor.EditorFragment
import com.anytypeio.anytype.ui.sets.ObjectSetFragment

/** Keep the commented page underneath its discussion so Back returns to the page. */
fun NavController.navigateToPageDiscussion(
    space: Id,
    discussion: Id,
    parent: ObjectWrapper.Basic,
    startAtMessage: Id? = null
) {
    if (parent.layout == ObjectType.Layout.SET || parent.layout == ObjectType.Layout.COLLECTION) {
        navigate(R.id.dataViewNavigation, ObjectSetFragment.args(ctx = parent.id, space = space))
    } else {
        navigate(R.id.objectNavigation, EditorFragment.args(ctx = parent.id, space = space))
    }
    navigate(
        R.id.discussionScreen,
        DiscussionFragment.args(
            ctx = discussion,
            space = space,
            startAtMessage = startAtMessage,
            parentTitle = parent.name
        )
    )
}
