package dev.orbit.launcher.domain

import dev.orbit.launcher.ui.theme.OrbitMotion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitMotionTest {

    @Test
    fun `half open drag settles open`() {
        assertTrue(OrbitMotion.resolveOpenTarget(progress = 0.5f, velocityDpPerSecond = 0f))
    }

    @Test
    fun `small drag settles closed`() {
        assertFalse(OrbitMotion.resolveOpenTarget(progress = 0.35f, velocityDpPerSecond = 0f))
    }

    @Test
    fun `drag just below the threshold stays closed`() {
        assertFalse(OrbitMotion.resolveOpenTarget(progress = 0.41f, velocityDpPerSecond = 0f))
    }

    @Test
    fun `drag just above the threshold opens`() {
        assertTrue(OrbitMotion.resolveOpenTarget(progress = 0.43f, velocityDpPerSecond = 0f))
    }

    @Test
    fun `fast leftward fling opens even below the threshold`() {
        assertTrue(
            OrbitMotion.resolveOpenTarget(
                progress = 0.2f,
                velocityDpPerSecond = -OrbitMotion.FlingVelocityDp - 10f,
            ),
        )
    }

    @Test
    fun `fast rightward fling closes even above the threshold`() {
        assertFalse(
            OrbitMotion.resolveOpenTarget(
                progress = 0.9f,
                velocityDpPerSecond = OrbitMotion.FlingVelocityDp + 10f,
            ),
        )
    }

    @Test
    fun `slow release keeps the nearest state`() {
        assertTrue(OrbitMotion.resolveOpenTarget(0.7f, 300f))
        assertFalse(OrbitMotion.resolveOpenTarget(0.3f, -300f))
    }
}
