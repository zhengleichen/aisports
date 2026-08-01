package com.example.aisports

import com.example.aisports.ui.WeeklyStarWeeks
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class WeeklyStarWeeksTest {
    @Test
    fun historyNavigationMovesByNaturalWeek() {
        assertEquals("2026-07-20", WeeklyStarWeeks.shiftDays("2026-07-27", -7))
        assertEquals("2026-08-03", WeeklyStarWeeks.shiftDays("2026-07-27", 7))
    }

    @Test
    fun currentWeekStartsOnMondayInShanghai() {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }
        val sunday = formatter.parse("2026-08-02 23:59:59")!!
        val monday = formatter.parse("2026-08-03 00:00:00")!!

        assertEquals("2026-07-27", WeeklyStarWeeks.currentWeekStart(sunday))
        assertEquals("2026-08-03", WeeklyStarWeeks.currentWeekStart(monday))
    }

    @Test
    fun invalidHistoryDateIsLeftUnchanged() {
        assertEquals("not-a-date", WeeklyStarWeeks.shiftDays("not-a-date", -7))
    }
}
