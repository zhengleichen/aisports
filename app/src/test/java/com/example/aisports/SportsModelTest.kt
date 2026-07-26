package com.example.aisports

import com.example.aisports.model.LeaderboardDurations
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportCategory
import com.example.aisports.model.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsModelTest {
    @Test
    fun catalogContainsRequestedFiveSportsInThreeCategories() {
        assertEquals(
            listOf(
                "squat",
                "jump_rope",
                "jumping_jack",
                "fruit_cut",
                "broadcast_exercise_8",
            ),
            SportCatalog.items.map { it.code },
        )
        assertEquals(3, SportCatalog.byCategory(SportCategory.BASIC).size)
        assertTrue(SportCatalog.find("squat")!!.implemented)
        assertFalse(SportCatalog.find("fruit_cut")!!.implemented)
    }

    @Test
    fun leaderboardDurationFiltersContainAllAndSixPresetValues() {
        assertEquals(7, LeaderboardDurations.size)
        assertNull(LeaderboardDurations.first().seconds)
        assertEquals(
            listOf(60, 120, 240, 360, 480, 600),
            LeaderboardDurations.drop(1).map { it.seconds },
        )
    }

    @Test
    fun durationFormattingUsesMinutesAndPaddedSeconds() {
        assertEquals("00:00", formatDuration(0))
        assertEquals("01:01", formatDuration(61))
        assertEquals("10:00", formatDuration(600))
    }
}
