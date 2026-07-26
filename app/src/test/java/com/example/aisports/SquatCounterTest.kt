package com.example.aisports

import org.junit.Assert.assertEquals
import org.junit.Test

class SquatCounterTest {
    @Test
    fun completeSquatCountsOnce() {
        val counter = SquatCounter(stableFramesRequired = 3)

        repeat(3) {
            assertEquals(0, counter.update(metricsFor(170f)))
        }
        repeat(3) {
            assertEquals(0, counter.update(metricsFor(95f)))
        }
        repeat(2) {
            assertEquals(0, counter.update(metricsFor(170f)))
        }
        assertEquals(1, counter.update(metricsFor(170f)))
        repeat(5) {
            assertEquals(0, counter.update(metricsFor(170f)))
        }
    }

    @Test
    fun incompleteSquatDoesNotCount() {
        val counter = SquatCounter(stableFramesRequired = 3)

        repeat(8) {
            assertEquals(0, counter.update(metricsFor(130f)))
        }
        repeat(8) {
            assertEquals(0, counter.update(metricsFor(170f)))
        }
    }

    @Test
    fun angleCalculationReturnsExpectedValues() {
        val top = point(0f, 0f)
        val joint = point(0f, 1f)

        assertEquals(180f, calculateAngleDegrees(top, joint, point(0f, 2f)), 0.01f)
        assertEquals(90f, calculateAngleDegrees(top, joint, point(1f, 1f)), 0.01f)
    }

    private fun metricsFor(angle: Float): SquatMetrics {
        return SquatMetrics(
            poseVisible = true,
            kneeAngle = angle,
            isSquatting = angle <= 110f,
            isStanding = angle >= 155f,
        )
    }

    private fun point(x: Float, y: Float): NormalizedPosePoint {
        return NormalizedPosePoint(x = x, y = y, score = 1f)
    }
}
