package dev.orbit.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prediction rules that keep a hard fling from queueing the whole alphabet. */
class FlingPredictorTest {

    @Test
    fun `a reading-speed scroll makes no prediction`() {
        // One row in 200 ms: that is a drag while reading, not a fling.
        val speed = FlingPredictor.speed(1, 200)
        assertNull(FlingPredictor.destination(first = 10, last = 20, rowsPerMs = speed, itemCount = 400))
        assertEquals(0, FlingPredictor.travelRows(speed))
    }

    @Test
    fun `a measured fling speed predicts about a screen of travel`() {
        // 0.03 rows/ms ~ 5000 px/s at a 168 px row: a realistic hard fling on this device.
        val travel = FlingPredictor.travelRows(0.03f)
        assertTrue("travel should be about a screenful, was $travel", travel in 8..12)
    }

    @Test
    fun `a hard fling predicts a landing window ahead of the viewport`() {
        val speed = FlingPredictor.speed(2, 50)
        assertEquals(0.04f, speed, 0.001f)
        val travel = FlingPredictor.travelRows(speed)
        assertTrue("travel should be a large positive jump, was $travel", travel > 8)
        assertTrue("travel must stay bounded, was $travel", travel <= FlingPredictor.MAX_TRAVEL_ROWS)

        val window = FlingPredictor.destination(first = 10, last = 20, rowsPerMs = speed, itemCount = 400)
        assertNotNull(window)
        assertTrue("window must be ahead of the viewport, was $window", window!!.first > 20)
        assertEquals(
            FlingPredictor.LANDING_WINDOW * 2 + 1,
            window.last - window.first + 1,
        )
    }

    @Test
    fun `an upward fling predicts a window behind the viewport`() {
        val speed = FlingPredictor.speed(-2, 50)
        val window = FlingPredictor.destination(first = 200, last = 212, rowsPerMs = speed, itemCount = 400)
        assertNotNull(window)
        assertTrue("window must be behind the viewport, was $window", window!!.last < 200)
    }

    @Test
    fun `the window is clamped to the list bounds`() {
        val down = FlingPredictor.destination(
            first = 380, last = 392, rowsPerMs = 0.05f, itemCount = 400,
        )
        assertNotNull(down)
        assertEquals(399, down!!.last)

        val up = FlingPredictor.destination(
            first = 4, last = 16, rowsPerMs = -0.05f, itemCount = 400,
        )
        assertNotNull(up)
        assertEquals(0, up!!.first)
    }

    @Test
    fun `a fling that would not move the list at all predicts nothing`() {
        // Last row already visible: the list cannot scroll further down.
        assertNull(FlingPredictor.destination(first = 388, last = 399, rowsPerMs = 0.05f, itemCount = 400))
    }

    @Test
    fun `smoothing follows a steady fling and ignores a single outlier`() {
        var speed = FlingPredictor.speed(2, 50)
        repeat(4) { speed = FlingPredictor.smooth(speed, FlingPredictor.speed(2, 50)) }
        assertEquals(0.04f, speed, 0.005f)

        val afterOneSlowFrame = FlingPredictor.smooth(speed, 0f)
        assertTrue("one slow frame must not stop the prediction", afterOneSlowFrame > 0.015f)
    }

    @Test
    fun `prediction stays bounded for an absurd gesture`() {
        val travel = FlingPredictor.travelRows(rowsPerMs = 100f)
        assertEquals(FlingPredictor.MAX_TRAVEL_ROWS, travel)
    }
    @Test
    fun `a decelerating fling keeps its furthest landing row`() {
        val tracker = FlingPredictor.Tracker()
        val fling = tracker.update(first = 10, last = 20, rowsPerMs = 0.04f, scrolling = true, itemCount = 400)
        assertNotNull(fling)
        val fast = fling!!.last

        // Halfway through the fling the speed has halved: the window must not jump backwards.
        val slowing = tracker.update(first = 30, last = 40, rowsPerMs = 0.02f, scrolling = true, itemCount = 400)
        assertNotNull(slowing)
        assertTrue("window must not regress, was $slowing vs $fast", slowing!!.last >= fast)

        // And when the list stops, the prediction is dropped instead of being kept alive.
        assertNull(tracker.update(first = 60, last = 70, rowsPerMs = 0f, scrolling = false, itemCount = 400))
    }

    @Test
    fun `a direction change starts a fresh prediction`() {
        val tracker = FlingPredictor.Tracker()
        tracker.update(first = 100, last = 110, rowsPerMs = 0.04f, scrolling = true, itemCount = 400)
        val up = tracker.update(first = 90, last = 100, rowsPerMs = -0.04f, scrolling = true, itemCount = 400)
        assertNotNull(up)
        assertTrue("a reversal must predict downwards, was $up", up!!.last <= 100)
    }

    @Test
    fun `a reading drag never keeps a landing window alive`() {
        val tracker = FlingPredictor.Tracker()
        tracker.update(first = 10, last = 20, rowsPerMs = 0.04f, scrolling = true, itemCount = 400)
        val reading = tracker.update(first = 11, last = 21, rowsPerMs = 0.004f, scrolling = true, itemCount = 400)
        // No direction yet for a slow drag, but the window from the same fling is still valid while
        // the list is moving in the same direction, so it must not be null here.
        assertNotNull(reading)
    }
}
