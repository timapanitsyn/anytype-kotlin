package com.anytypeio.anytype.core_ui.widgets.dv.board

import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.anytypeio.anytype.core_ui.R
import com.anytypeio.anytype.core_ui.views.BodyCalloutMedium
import com.anytypeio.anytype.core_ui.views.Caption1Regular
import com.anytypeio.anytype.core_ui.views.Title2
import com.anytypeio.anytype.localization.R as Strings
import com.anytypeio.anytype.presentation.sets.model.Viewer

@Composable
internal fun CalendarWeekToolbar(week: Viewer.Board.Week, navigate: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val range = remember(week.firstDay, locale) {
        DateIntervalFormat.getInstance("yMMMd", locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(
            DateInterval(
                week.firstDay.toEpochDay() * 86_400_000,
                week.firstDay.plusDays(6).toEpochDay() * 86_400_000
            ),
            StringBuffer(),
            java.text.FieldPosition(0)
        ).toString()
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = range,
            modifier = Modifier.weight(1f).padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
            color = colorResource(R.color.text_primary),
            style = Title2,
            textAlign = TextAlign.Start,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        WeekArrow(Strings.string.dataview_calendar_previous_week, right = rtl) { navigate(-1) }
        Box(
            modifier = Modifier.sizeIn(minWidth = 48.dp, maxWidth = 96.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .background(colorResource(R.color.background_secondary))
                .clickable(role = Role.Button) { navigate(0) }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(Strings.string.dataview_calendar_today),
                style = BodyCalloutMedium,
                color = colorResource(R.color.text_primary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        WeekArrow(Strings.string.dataview_calendar_next_week, right = !rtl) { navigate(1) }
    }
}

@Composable
private fun WeekArrow(label: Int, right: Boolean, click: () -> Unit) {
    IconButton(onClick = click, modifier = Modifier.size(48.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right_18),
            contentDescription = stringResource(label),
            modifier = Modifier.size(18.dp).rotate(if (right) 0f else 180f),
            tint = colorResource(R.color.glyph_active)
        )
    }
}

@Composable
internal fun CalendarDayHeader(column: Viewer.Board.Column, isToday: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp)
            .testTag("board-column-header:${column.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            Text(
                text = column.label,
                modifier = Modifier
                    .then(if (isToday) Modifier.background(colorResource(R.color.shape_secondary), CircleShape) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics { heading() },
                color = colorResource(R.color.text_primary),
                style = Title2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (column.hasLoadedRecords && column.count > 0) {
            Text(
                column.count.toString(),
                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
                style = Caption1Regular,
                color = colorResource(R.color.text_secondary)
            )
        }
    }
}

@Composable
internal fun Modifier.calendarColumnDivider(): Modifier {
    val color = colorResource(R.color.shape_tertiary)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return drawBehind {
        val x = if (rtl) 0.5.dp.toPx() else size.width - 0.5.dp.toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
    }
}
