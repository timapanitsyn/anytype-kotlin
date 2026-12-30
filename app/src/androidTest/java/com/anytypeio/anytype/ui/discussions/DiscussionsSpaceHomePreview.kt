package com.anytypeio.anytype.ui.discussions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import com.anytypeio.anytype.core_models.SystemColor
import com.anytypeio.anytype.core_models.WidgetSectionType
import com.anytypeio.anytype.core_models.multiplayer.SpaceAccessType
import com.anytypeio.anytype.core_models.ui.ObjectIcon
import com.anytypeio.anytype.core_models.ui.SpaceIconView
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.presentation.widgets.Widget
import com.anytypeio.anytype.presentation.widgets.WidgetView
import com.anytypeio.anytype.ui.home.SpaceProfileHeader
import com.anytypeio.anytype.ui.widgets.types.BinWidgetCard
import com.anytypeio.anytype.ui.widgets.types.DiscussionsWidgetCard
import com.anytypeio.anytype.ui.widgets.types.HomeWidgetCard
import com.anytypeio.anytype.ui.widgets.types.ObjectTypesGroupWidgetCard

/** Stages existing home widgets on fixture data without creating a signed-in home session. */
@Composable
internal fun DiscussionsSpaceHomePreview(onDiscussionsClicked: () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(colorResource(R.color.background_primary))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        SpaceProfileHeader(
            spaceIcon = SpaceIconView.DataSpace.Placeholder(SystemColor.TEAL, "Фитнес-клуб"),
            spaceName = "Фитнес-клуб",
            globalName = "ilya.serov",
            identity = null,
            spaceAccessType = SpaceAccessType.SHARED
        )
        HomeWidgetCard(
            item = WidgetView.Home(
                objectId = "fitness-club-overview",
                name = WidgetView.Name.Default("О проекте"),
                icon = ObjectIcon.Basic.Emoji("📋")
            ),
            onWidgetClicked = {},
            onChangeHomeClicked = {},
            canChangeHome = false
        )
        WidgetSectionType.DEFAULT_ORDER.forEach { section ->
            when (section) {
                WidgetSectionType.OBJECTS -> ObjectTypesGroupWidgetCard(
                    typeRows = listOf(
                        WidgetView.ObjectTypesGroup.TypeRow("tasks", ObjectIcon.Task(false), "Задачи", true),
                        WidgetView.ObjectTypesGroup.TypeRow("pages", ObjectIcon.Basic.Emoji("📄"), "Страницы", true),
                        WidgetView.ObjectTypesGroup.TypeRow("files", ObjectIcon.Basic.Emoji("📎"), "Файлы", true)
                    ),
                    onTypeClicked = {},
                    onCreateObjectClicked = {},
                    onCreateNewTypeClicked = {},
                    onTypeRowsReordered = { _, _ -> }
                )
                WidgetSectionType.DISCUSSIONS -> DiscussionsWidgetCard(
                    unreadCount = 4,
                    onClick = onDiscussionsClicked
                )
                WidgetSectionType.BIN -> BinWidgetCard(
                    item = WidgetView.Bin(id = "fitness-bin", source = Widget.Source.Bundled.Bin, isEmpty = true),
                    onWidgetSourceClicked = {},
                    onDropDownMenuAction = {}
                )
                else -> Unit
            }
        }
    }
}
