package com.iporadar.app

import com.iporadar.app.domain.ScanFrequency
import com.iporadar.app.domain.ScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZonedDateTime

class ScheduleCalculatorTest {

    @Test
    fun sundayEvening_jumpsToMonday1030Ist() {
        val sunday = ZonedDateTime.of(2026, 12, 20, 19, 25, 0, 0, ScheduleCalculator.IST)
        val next = ScheduleCalculator.nextRun(sunday, ScanFrequency.THREE_TIMES)
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
        assertEquals(21, next.dayOfMonth)
        assertEquals(10, next.hour)
        assertEquals(30, next.minute)
    }

    @Test
    fun mondayMidday_picksNextSlotInsideWindow() {
        val mon = ZonedDateTime.of(2026, 12, 21, 10, 30, 10, 0, ScheduleCalculator.IST)
        val next = ScheduleCalculator.nextRun(mon, ScanFrequency.THREE_TIMES)
        assertEquals(21, next.dayOfMonth)
        assertEquals(12, next.hour)
        assertEquals(30, next.minute)
    }

    @Test
    fun fridayAfterWindow_skipsWeekendToMonday() {
        val fri = ZonedDateTime.of(2026, 12, 25, 14, 45, 0, 0, ScheduleCalculator.IST)
        val next = ScheduleCalculator.nextRun(fri, ScanFrequency.HOURLY)
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
        assertEquals(28, next.dayOfMonth)
        assertEquals(10, next.hour)
        assertEquals(30, next.minute)
    }

    @Test
    fun hourlySchedule_hits1130After1030() {
        val tue = ZonedDateTime.of(2026, 12, 22, 10, 35, 0, 0, ScheduleCalculator.IST)
        val next = ScheduleCalculator.nextRun(tue, ScanFrequency.HOURLY)
        assertEquals(11, next.hour)
        assertEquals(30, next.minute)
    }
}
