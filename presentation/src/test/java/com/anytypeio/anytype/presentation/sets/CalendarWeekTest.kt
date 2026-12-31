package com.anytypeio.anytype.presentation.sets

import com.anytypeio.anytype.core_models.DVFilterCondition
import com.anytypeio.anytype.core_models.RelationFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarWeekTest {

    @Test
    fun `week uses locale first day and includes days across years`() {
        val newYear = LocalDate.of(2027, 1, 1)
        val start = weekStart(newYear, Locale.forLanguageTag("ru-RU"))
        assertEquals(LocalDate.of(2026, 12, 28), start)
        assertEquals(LocalDate.of(2027, 1, 3), weekDays(start).last())
        assertEquals(LocalDate.of(2026, 12, 27), weekStart(newYear, Locale.US))
        assertEquals(LocalDate.of(2027, 1, 4), start.plusWeeks(1))
    }

    @Test
    fun `day filters use selected property and actual DST boundaries`() {
        val start = LocalDate.of(2026, 3, 2)
        val zone = ZoneId.of("America/New_York")
        val queries = calendarColumnQueries(start, "customDue", zone, true, subscriptionPrefix = "test")
        val sunday = queries.single { it.columnId == "2026-03-08" }
        assertEquals(
            listOf(DVFilterCondition.GREATER_OR_EQUAL, DVFilterCondition.LESS_OR_EQUAL),
            sunday.filters.map { it.condition }
        )
        assertEquals(setOf("customDue"), sunday.filters.map { it.relation }.toSet())
        assertEquals(setOf(RelationFormat.DATE), sunday.filters.map { it.relationFormat }.toSet())
        assertTrue(sunday.filters.all { it.includeTime })
        val firstSecond = (sunday.filters.first().value as Number).toLong()
        val lastSecond = (sunday.filters.last().value as Number).toLong()
        assertEquals(Duration.ofHours(23).seconds, lastSecond - firstSecond + 1)
        assertEquals(start.plusDays(6), calendarDayForValue(lastSecond.toDouble(), zone))
        assertEquals(start.plusDays(7), calendarDayForValue(lastSecond + 1, zone))
        val undated = queries.single { it.columnId == CALENDAR_UNDATED }.filters.single()
        assertEquals(DVFilterCondition.EMPTY, undated.condition)
        assertEquals("customDue", undated.relation)
        assertNull(undated.value)
    }

    @Test
    fun `weekends are omitted without touching weekday or undated queries`() {
        val start = LocalDate.of(2027, 1, 10)
        val queries = calendarColumnQueries(
            start, "customDue", ZoneId.of("Asia/Yekaterinburg"),
            showUndated = true, showWeekends = false, subscriptionPrefix = "test"
        )
        assertEquals(
            listOf(CALENDAR_UNDATED, "2027-01-11", "2027-01-12", "2027-01-13", "2027-01-14", "2027-01-15"),
            queries.map { it.columnId }
        )
    }

    @Test
    fun `weekday boundaries skip a hidden weekend across a clock change`() {
        val friday = LocalDate.of(2026, 10, 30)
        val zone = ZoneId.of("America/New_York")
        val queries = calendarColumnQueries(
            friday, "due", zone, showUndated = false, showWeekends = false, subscriptionPrefix = "test"
        )
        val days = listOf(0L, 3L, 4L, 5L, 6L).map(friday::plusDays)
        assertEquals(days.map { it.toString() }, queries.map { it.columnId })
        queries.zip(days).forEach { (query, day) ->
            val first = day.atStartOfDay(zone).toEpochSecond()
            val last = day.plusDays(1).atStartOfDay(zone).toEpochSecond() - 1
            assertEquals(listOf(first.toDouble(), last.toDouble()), query.filters.map { it.value })
        }
    }

    @Test
    fun `undated subscription is first and keeps its identity across weeks`() {
        val start = LocalDate.of(2027, 1, 11)
        val zone = ZoneId.of("Asia/Yekaterinburg")
        val first = calendarColumnQueries(start, "customDue", zone, true, subscriptionPrefix = "test")
        val next = calendarColumnQueries(start.plusWeeks(1), "customDue", zone, true, subscriptionPrefix = "test")

        assertEquals(CALENDAR_UNDATED, first.first().columnId)
        assertEquals(first.first(), next.first())
        assertTrue(first.drop(1).none { it in next })
    }

    @Test
    fun `moving a date preserves the local time and undated starts at local midnight`() {
        val zone = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 3, 8)
        val localTime = LocalTime.of(13, 30)
        val original = day.minusDays(1).atTime(localTime).atZone(zone).toEpochSecond()
        assertEquals(day.atTime(localTime).atZone(zone).toEpochSecond(), calendarDateForDrop(day, original, zone))
        assertEquals(day.atStartOfDay(zone).toEpochSecond(), calendarDateForDrop(day, null, zone))
        assertNull(calendarDayForValue(null, zone))
    }
}
