package com.example.aisports

import org.junit.Assert.assertEquals
import org.junit.Test

class JumpRopeCounterTest {
    @Test
    fun completeJumpCountsOnStableLanding() {
        val counter = JumpRopeCounter(stableFramesRequired = 2)

        assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        repeat(2) {
            assertEquals(0, counter.update(metricsFor(leftY = 0.80f, rightY = 0.80f)))
        }
        assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        assertEquals(1, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        repeat(4) {
            assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        }
    }

    @Test
    fun singleFootLiftDoesNotCount() {
        val counter = JumpRopeCounter(stableFramesRequired = 2)

        assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        repeat(4) {
            assertEquals(
                0,
                counter.update(
                    metricsFor(
                        leftY = 0.80f,
                        rightY = 0.85f,
                        feetAligned = false,
                    ),
                ),
            )
        }
        repeat(4) {
            assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        }
    }

    @Test
    fun unstableAirborneFrameDoesNotCount() {
        val counter = JumpRopeCounter(stableFramesRequired = 2)

        assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        assertEquals(0, counter.update(metricsFor(leftY = 0.80f, rightY = 0.80f)))
        repeat(3) {
            assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        }
    }

    @Test
    fun smallTrackingJitterDoesNotCount() {
        val counter = JumpRopeCounter(stableFramesRequired = 2)

        assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        repeat(8) { index ->
            val jitteredY = if (index % 2 == 0) 0.842f else 0.85f
            assertEquals(0, counter.update(metricsFor(leftY = jitteredY, rightY = jitteredY)))
        }
    }

    @Test
    fun losingPoseResetsGroundCalibration() {
        val counter = JumpRopeCounter(stableFramesRequired = 2)

        assertEquals(0, counter.update(metricsFor(leftY = 0.85f, rightY = 0.85f)))
        repeat(2) {
            assertEquals(0, counter.update(metricsFor(leftY = 0.80f, rightY = 0.80f)))
        }
        assertEquals(0, counter.update(JumpRopeMetrics(poseVisible = false)))
        repeat(3) {
            assertEquals(0, counter.update(metricsFor(leftY = 0.80f, rightY = 0.80f)))
        }
    }

    private fun metricsFor(
        leftY: Float,
        rightY: Float,
        feetAligned: Boolean = true,
    ): JumpRopeMetrics {
        return JumpRopeMetrics(
            poseVisible = true,
            leftFootY = leftY,
            rightFootY = rightY,
            bodyHeight = 0.70f,
            feetAligned = feetAligned,
        )
    }
}
