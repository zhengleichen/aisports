package com.example.aisports

import com.example.aisports.model.BoxingResultStats
import com.example.aisports.model.LeaderboardDurations
import com.example.aisports.model.SpaceDodgeResultStats
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportCategory
import com.example.aisports.model.TrainingResult
import com.example.aisports.model.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsModelTest {
    @Test
    fun catalogContainsCurrentSportsInTwoCategories() {
        assertEquals(
            listOf(
                "squat",
                "jump_rope",
                "jumping_jack",
                "fruit_cut",
                "rhythm_dance",
                "boxing",
                "space_dodge",
            ),
            SportCatalog.items.map { it.code },
        )
        assertEquals(3, SportCatalog.byCategory(SportCategory.BASIC).size)
        assertEquals(4, SportCatalog.byCategory(SportCategory.GAME).size)
        assertTrue(SportCatalog.find("squat")!!.implemented)
        assertTrue(SportCatalog.find("fruit_cut")!!.implemented)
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

    @Test
    fun trainingResultKeepsBoxingAndSpaceDodgeDetails() {
        val result = TrainingResult(
            sport = SportCatalog.find("squat")!!,
            score = 120,
            durationSeconds = 60,
            isFreeMode = false,
            videoFile = null,
            boxingStats = BoxingResultStats(
                hits = 12,
                misses = 2,
                leftPunches = 4,
                rightPunches = 5,
                guards = 2,
                ducks = 1,
                maxCombo = 8,
            ),
            spaceDodgeStats = SpaceDodgeResultStats(
                hits = 10,
                misses = 3,
                leftDodges = 2,
                rightDodges = 3,
                ducks = 3,
                jumps = 2,
                maxCombo = 6,
            ),
        )

        assertEquals(12, result.boxingStats?.hits)
        assertEquals(4, result.boxingStats?.leftPunches)
        assertEquals(2, result.boxingStats?.guards)
        assertEquals(10, result.spaceDodgeStats?.hits)
        assertEquals(3, result.spaceDodgeStats?.rightDodges)
        assertEquals(2, result.spaceDodgeStats?.jumps)
    }
}
