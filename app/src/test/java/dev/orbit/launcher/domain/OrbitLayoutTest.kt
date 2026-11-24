package dev.orbit.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitLayoutTest {

    @Test
    fun `dial grows with the available space`() {
        val small = OrbitLayout.compute(availableWidth = 300f, availableHeight = 300f)
        val large = OrbitLayout.compute(availableWidth = 420f, availableHeight = 520f)
        assertTrue("dial must scale up on bigger screens", large.diameter > small.diameter)
    }

    @Test
    fun `dial is dominant on a 360dp phone`() {
        // 360dp wide phone, ~430dp of vertical space for the dial band.
        val spec = OrbitLayout.compute(availableWidth = 360f, availableHeight = 430f)
        assertTrue("dial should fill most of the width", spec.diameter >= 330f)
        assertTrue("icons must fit inside the dial", spec.iconsFit())
    }

    @Test
    fun `icons and centre button always fit inside the dial`() {
        val extremes = listOf(
            OrbitGeometryConfig(diameterScale = 1.22f, iconScale = 1.28f, centerScale = 1.35f),
            OrbitGeometryConfig(diameterScale = 0.78f, iconScale = 1.28f, spacingScale = 1.18f),
            OrbitGeometryConfig(iconScale = 0.85f, spacingScale = 0.82f, ringThicknessScale = 2.2f),
        )
        extremes.forEach { config ->
            val spec = OrbitLayout.compute(320f, 360f, config)
            assertTrue("icons fit for $config", spec.iconsFit())
            assertTrue("centre fits for $config", spec.centerSize <= spec.diameter * 0.46f + 0.01f)
            assertTrue("icon size sane", spec.iconSize in 40f..100f)
        }
    }

    @Test
    fun `tiny available space still yields a usable dial`() {
        val spec = OrbitLayout.compute(availableWidth = 120f, availableHeight = 120f)
        assertTrue(spec.diameter >= 180f)
        assertTrue(spec.iconsFit())
    }

    @Test
    fun `geometry config is clamped`() {
        val wild = OrbitGeometryConfig(
            diameterScale = 9f,
            iconScale = -3f,
            centerScale = 12f,
            ringThicknessScale = 99f,
            spacingScale = 0f,
            slotCount = 40,
        ).sanitized()
        assertEquals(OrbitGeometryConfig.MAX_DIAMETER_SCALE, wild.diameterScale, 0.001f)
        assertEquals(OrbitGeometryConfig.MIN_ICON_SCALE, wild.iconScale, 0.001f)
        assertEquals(OrbitGeometryConfig.MAX_CENTER_SCALE, wild.centerScale, 0.001f)
        assertEquals(OrbitGeometryConfig.MAX_SLOTS, wild.slotCount)
    }

    @Test
    fun `slot angles start at the top and are evenly spaced`() {
        assertEquals(-90.0, OrbitLayout.angleFor(0, 8), 0.001)
        assertEquals(-45.0, OrbitLayout.angleFor(1, 8), 0.001)
        assertEquals(0.0, OrbitLayout.angleFor(2, 8), 0.001)
        assertEquals(-90.0, OrbitLayout.angleFor(0, 4), 0.001)
    }

    @Test
    fun `presets map to themselves`() {
        assertEquals("COMPACT", OrbitLayout.presetName(OrbitLayout.presetFor("COMPACT")))
        assertEquals("SPACIOUS", OrbitLayout.presetName(OrbitLayout.presetFor("SPACIOUS")))
        assertEquals("BALANCED", OrbitLayout.presetName(OrbitLayout.presetFor("BALANCED")))
        assertEquals("MINIMAL", OrbitLayout.presetName(OrbitLayout.presetFor("MINIMAL")))
    }

    @Test
    fun `neighbouring icons never touch, at any slot count`() {
        (5..10).forEach { slots ->
            val spec = OrbitLayout.compute(
                availableWidth = 360f,
                availableHeight = 400f,
                config = OrbitGeometryConfig(
                    diameterScale = OrbitGeometryConfig.MAX_DIAMETER_SCALE,
                    iconScale = OrbitGeometryConfig.MAX_ICON_SCALE,
                    slotCount = slots,
                ),
            )
            val chord = 2.0 * spec.ringRadius * kotlin.math.sin(Math.PI / slots)
            assertTrue(
                "$slots slots: chord=$chord icon=${spec.iconSize}",
                chord > spec.iconSize,
            )
            assertTrue(spec.iconsFit())
        }
    }

    @Test
    fun `centre button never overlaps the ring of icons at maximum settings`() {
        val spec = OrbitLayout.compute(
            availableWidth = 360f,
            availableHeight = 400f,
            config = OrbitGeometryConfig(
                diameterScale = OrbitGeometryConfig.MAX_DIAMETER_SCALE,
                iconScale = OrbitGeometryConfig.MAX_ICON_SCALE,
                centerScale = OrbitGeometryConfig.MAX_CENTER_SCALE,
                spacingScale = OrbitGeometryConfig.MAX_SPACING_SCALE,
                slotCount = 10,
            ),
        )
        val iconInnerEdge = spec.ringRadius - spec.iconSize / 2f
        assertTrue(
            "centre=${spec.centerSize} innerEdge=$iconInnerEdge",
            spec.centerSize / 2f < iconInnerEdge,
        )
    }

    @Test
    fun `small preview box keeps the same proportions without overlap`() {
        val spec = OrbitLayout.compute(
            availableWidth = 300f,
            availableHeight = 240f,
            config = OrbitGeometryConfig(
                diameterScale = OrbitGeometryConfig.MAX_DIAMETER_SCALE,
                iconScale = OrbitGeometryConfig.MAX_ICON_SCALE,
                centerScale = OrbitGeometryConfig.MAX_CENTER_SCALE,
                spacingScale = OrbitGeometryConfig.MAX_SPACING_SCALE,
                slotCount = 10,
            ),
        )
        assertTrue(spec.iconsFit())
        assertTrue(spec.ringRadius - spec.iconSize / 2f > spec.centerSize / 2f)
        val chord = 2.0 * spec.ringRadius * kotlin.math.sin(Math.PI / 10)
        assertTrue(chord > spec.iconSize)
    }

    @Test
    fun `dial never grows past the space it was given`() {
        val spec = OrbitLayout.compute(
            availableWidth = 360f,
            availableHeight = 420f,
            config = OrbitGeometryConfig(diameterScale = OrbitGeometryConfig.MAX_DIAMETER_SCALE),
        )
        assertTrue("diameter=${spec.diameter}", spec.diameter <= 360f * 0.99f)
        // The outermost pixel of a satellite must still be on screen.
        assertTrue(spec.ringRadius + spec.iconSize / 2f <= 360f / 2f)
    }
}
