package com.iporadar.app.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object ScheduleCalculator {
    val IST: ZoneId = ZoneId.of("Asia/Kolkata")
    private val DISPLAY_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a 'IST'", Locale.US)

    fun nextRun(
        now: ZonedDateTime = ZonedDateTime.now(IST),
        frequency: ScanFrequency = ScanFrequency.THREE_TIMES
    ): ZonedDateTime {
        val nowIst = now.withZoneSameInstant(IST)
        val threshold = nowIst.plusSeconds(60)
        val slots = frequency.slotsIst.sortedWith(compareBy({ it.first }, { it.second }))

        for (dayOffset in 0L..7L) {
            val candidateDate = nowIst.toLocalDate().plusDays(dayOffset)
            val dow = candidateDate.dayOfWeek
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) continue

            for ((hour, minute) in slots) {
                val candidate = candidateDate.atTime(hour, minute).atZone(IST)
                if (candidate.isAfter(threshold)) {
                    return candidate
                }
            }
        }
        // Fallback: never reached in normal calendar flow
        return nowIst.plusHours(4)
    }

    fun delayMillisUntilNextRun(
        now: ZonedDateTime = ZonedDateTime.now(IST),
        frequency: ScanFrequency = ScanFrequency.THREE_TIMES
    ): Long {
        val nowIst = now.withZoneSameInstant(IST)
        val next = nextRun(nowIst, frequency)
        return Duration.between(nowIst, next).toMillis().coerceAtLeast(60_000L)
    }

    fun formatIst(zdt: ZonedDateTime): String =
        zdt.withZoneSameInstant(IST).format(DISPLAY_FORMATTER)

    fun isMarketWeekdayWindow(now: ZonedDateTime = ZonedDateTime.now(IST)): Boolean {
        val ist = now.withZoneSameInstant(IST)
        if (ist.dayOfWeek == DayOfWeek.SATURDAY || ist.dayOfWeek == DayOfWeek.SUNDAY) return false
        val minutes = ist.hour * 60 + ist.minute
        return minutes in (10 * 60 + 25)..(14 * 60 + 35)
    }
}
