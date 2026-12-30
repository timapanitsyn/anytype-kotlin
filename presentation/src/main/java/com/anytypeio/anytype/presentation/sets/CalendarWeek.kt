package com.anytypeio.anytype.presentation.sets

import com.anytypeio.anytype.core_models.DVFilter
import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.Key
import com.anytypeio.anytype.core_models.RelationFormat
import com.anytypeio.anytype.core_models.ext.DateParser
import com.anytypeio.anytype.domain.search.BoardRecordsSubscriptionContainer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters.previousOrSame
import java.time.temporal.WeekFields
import java.util.Locale

internal const val CALENDAR_UNDATED = "calendar-undated"

internal fun weekStart(date: LocalDate, locale: Locale = Locale.getDefault()): LocalDate =
    date.with(previousOrSame(WeekFields.of(locale).firstDayOfWeek))

internal fun weekDays(start: LocalDate, showWeekends: Boolean = true): List<LocalDate> =
    (0L..6L).map(start::plusDays).filter { showWeekends || !it.isWeekend() }

internal fun LocalDate.isWeekend(): Boolean =
    dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY

internal fun calendarColumnQueries(
    start: LocalDate,
    key: Key,
    zone: ZoneId,
    showUndated: Boolean,
    showWeekends: Boolean = true,
    subscriptionPrefix: String
): List<BoardRecordsSubscriptionContainer.Column> {
    val days = weekDays(start, showWeekends).map { day ->
        val id = day.toString()
        BoardRecordsSubscriptionContainer.Column(
            subscription = "$subscriptionPrefix-$id",
            columnId = id,
            // Heart otherwise rounds Date filters to a day in its own local timezone.
            filters = listOf(
                DVFilter(
                    relation = key,
                    relationFormat = RelationFormat.DATE,
                    includeTime = true,
                    condition = DVFilterCondition.GREATER_OR_EQUAL,
                    value = day.atStartOfDay(zone).toEpochSecond().toDouble()
                ),
                DVFilter(
                    relation = key,
                    relationFormat = RelationFormat.DATE,
                    includeTime = true,
                    condition = DVFilterCondition.LESS_OR_EQUAL,
                    value = (day.plusDays(1).atStartOfDay(zone).toEpochSecond() - 1).toDouble()
                )
            )
        )
    }
    if (!showUndated) return days
    val undated = BoardRecordsSubscriptionContainer.Column(
        subscription = "$subscriptionPrefix-$CALENDAR_UNDATED",
        columnId = CALENDAR_UNDATED,
        filter = DVFilter(relation = key, relationFormat = RelationFormat.DATE, condition = DVFilterCondition.EMPTY)
    )
    return listOf(undated) + days
}

internal fun calendarDayForValue(value: Any?, zone: ZoneId): LocalDate? =
    DateParser.parse(value)?.takeUnless { it == 0L }
        ?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() }

internal fun calendarDateForDrop(day: LocalDate, value: Any?, zone: ZoneId): Long {
    val time = DateParser.parse(value)?.takeUnless { it == 0L }
        ?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalTime() }
    return if (time == null) day.atStartOfDay(zone).toEpochSecond()
    else day.atTime(time).atZone(zone).toEpochSecond()
}
