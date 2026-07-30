package com.example.aisports

import com.example.aisports.ui.SpaceDodgeGameEngine
import com.example.aisports.ui.SpaceDodgeTarget
import com.example.aisports.ui.SpaceDodgeTargetType
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class SpaceDodgeGameLogicTest {
    @Test
    fun standingStillCollidesWithAsteroid() {
        val engine = engineWithTarget(SpaceDodgeTargetType.LEFT_ASTEROID)
        engine.updatePose(standingPose(), 0L)
        engine.updatePose(standingPose(), 2_300L)

        val snapshot = engine.advance(2_500L)

        assertEquals(0, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.misses)
        assertEquals(0, snapshot.currentCombo)
    }

    @Test
    fun asteroidFromLeftRequiresRightDodge() {
        val engine = engineWithTarget(SpaceDodgeTargetType.LEFT_ASTEROID)
        engine.updatePose(standingPose(), 0L)
        engine.updatePose(shiftedPose(0.10f), 1_300L)
        engine.updatePose(standingPose(), 2_300L)

        val snapshot = engine.advance(2_500L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.rightDodges)
        assertEquals(100, snapshot.stats.score)
    }

    @Test
    fun asteroidFromRightRequiresLeftDodge() {
        val engine = engineWithTarget(SpaceDodgeTargetType.RIGHT_ASTEROID)
        engine.updatePose(standingPose(), 0L)
        engine.updatePose(shiftedPose(-0.10f), 1_300L)
        engine.updatePose(standingPose(), 2_300L)

        val snapshot = engine.advance(2_500L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.leftDodges)
    }

    @Test
    fun crouchAvoidsCeilingLaser() {
        val engine = engineWithTarget(SpaceDodgeTargetType.CEILING_LASER)
        engine.updatePose(standingPose(), 0L)
        engine.updatePose(duckPose(), 1_300L)
        engine.updatePose(standingPose(), 2_300L)

        val snapshot = engine.advance(2_500L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.ducks)
    }

    @Test
    fun jumpAvoidsFloorLaser() {
        val engine = engineWithTarget(SpaceDodgeTargetType.FLOOR_LASER)
        engine.updatePose(standingPose(), 0L)
        engine.updatePose(jumpPose(), 1_300L)
        engine.updatePose(standingPose(), 2_300L)

        val snapshot = engine.advance(2_500L)

        assertEquals(1, snapshot.stats.hits)
        assertEquals(1, snapshot.stats.jumps)
    }

    private fun engineWithTarget(type: SpaceDodgeTargetType): SpaceDodgeGameEngine =
        SpaceDodgeGameEngine(Random(1)).apply {
            reset()
            addTargetForTest(
                SpaceDodgeTarget(
                    id = 99L,
                    type = type,
                    x = 0.50f,
                    y = 0.43f,
                    spawnedAtMs = 0L,
                ),
            )
        }

    private fun shiftedPose(deltaX: Float): Map<Int, NormalizedPosePoint> =
        standingPose().mapValues { (_, point) -> point.copy(x = point.x + deltaX) }

    private fun duckPose(): Map<Int, NormalizedPosePoint> = standingPose().toMutableMap().apply {
        this[PoseLandmark.NOSE] = NormalizedPosePoint(0.50f, 0.28f, 1f)
        this[PoseLandmark.LEFT_SHOULDER] = NormalizedPosePoint(0.42f, 0.40f, 1f)
        this[PoseLandmark.RIGHT_SHOULDER] = NormalizedPosePoint(0.58f, 0.40f, 1f)
        this[PoseLandmark.LEFT_HIP] = NormalizedPosePoint(0.44f, 0.64f, 1f)
        this[PoseLandmark.RIGHT_HIP] = NormalizedPosePoint(0.56f, 0.64f, 1f)
        this[PoseLandmark.LEFT_KNEE] = NormalizedPosePoint(0.36f, 0.72f, 1f)
        this[PoseLandmark.RIGHT_KNEE] = NormalizedPosePoint(0.64f, 0.72f, 1f)
        this[PoseLandmark.LEFT_ANKLE] = NormalizedPosePoint(0.44f, 0.82f, 1f)
        this[PoseLandmark.RIGHT_ANKLE] = NormalizedPosePoint(0.56f, 0.82f, 1f)
    }

    private fun jumpPose(): Map<Int, NormalizedPosePoint> =
        standingPose().mapValues { (_, point) -> point.copy(y = point.y - 0.08f) }

    private fun standingPose(): Map<Int, NormalizedPosePoint> = mapOf(
        PoseLandmark.NOSE to NormalizedPosePoint(0.50f, 0.20f, 1f),
        PoseLandmark.LEFT_SHOULDER to NormalizedPosePoint(0.42f, 0.32f, 1f),
        PoseLandmark.RIGHT_SHOULDER to NormalizedPosePoint(0.58f, 0.32f, 1f),
        PoseLandmark.LEFT_HIP to NormalizedPosePoint(0.44f, 0.58f, 1f),
        PoseLandmark.RIGHT_HIP to NormalizedPosePoint(0.56f, 0.58f, 1f),
        PoseLandmark.LEFT_KNEE to NormalizedPosePoint(0.44f, 0.76f, 1f),
        PoseLandmark.RIGHT_KNEE to NormalizedPosePoint(0.56f, 0.76f, 1f),
        PoseLandmark.LEFT_ANKLE to NormalizedPosePoint(0.44f, 0.94f, 1f),
        PoseLandmark.RIGHT_ANKLE to NormalizedPosePoint(0.56f, 0.94f, 1f),
    )
}
