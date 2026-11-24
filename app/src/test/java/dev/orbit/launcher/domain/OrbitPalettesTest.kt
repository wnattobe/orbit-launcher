package dev.orbit.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitPalettesTest {

    private fun spec(mode: ThemeMode, accent: Int = 0) = OrbitPalettes.forMode(mode, null, accent)

    @Test
    fun `vivid wallpaper seed produces a readable dark palette`() {
        val auto = OrbitPalettes.fromWallpaper(
            WallpaperSeed(
                primary = 0xFF7B3DFF.toInt(),
                secondary = 0xFF2E6BFF.toInt(),
                tertiary = 0xFF19C3D8.toInt(),
            ),
        )
        assertTrue("background must stay dark", auto.backgroundLuminance() < 0.16f)
        assertTrue("accent must stay vivid", saturation(auto.primary) > 0.35f)
        assertNotEquals(auto.primary, auto.secondary)
        assertNotEquals(auto.secondary, auto.accent)
        assertTrue("highlight is brighter than the background", luminance(auto.highlight) > luminance(auto.backgroundTop))
    }

    @Test
    fun `monochrome wallpaper collapses to the neutral palette`() {
        val grey = OrbitPalettes.fromWallpaper(
            WallpaperSeed(
                primary = 0xFF8A8A8A.toInt(),
                secondary = 0xFF9A9A9A.toInt(),
                tertiary = 0xFF7A7A7A.toInt(),
            ),
        )
        val neutral = spec(ThemeMode.NEUTRAL)
        assertEquals(neutral.primary, grey.primary)
        assertEquals(neutral.accent, grey.accent)
    }

    @Test
    fun `every manual mode returns a usable palette`() {
        listOf(ThemeMode.PURPLE, ThemeMode.BLUE, ThemeMode.CYAN, ThemeMode.TEAL, ThemeMode.PINK, ThemeMode.NEUTRAL)
            .forEach { mode ->
                val p = spec(mode)
                assertTrue("$mode background", p.backgroundLuminance() < 0.2f)
                assertTrue("$mode primary saturation", saturation(p.primary) > 0.05f)
                assertTrue("$mode highlight", luminance(p.highlight) > luminance(p.backgroundTop))
                assertNotNull("$mode is a preset", OrbitPalettes.preset(mode))
            }
    }

    @Test
    fun `manual accent modes differ from each other`() {
        val primaries = listOf(
            ThemeMode.PURPLE, ThemeMode.BLUE, ThemeMode.CYAN,
            ThemeMode.TEAL, ThemeMode.PINK,
        ).map { spec(it).primary }
        assertEquals(primaries.size, primaries.distinct().size)
    }

    @Test
    fun `custom accent drives the whole palette`() {
        val mint = spec(ThemeMode.CUSTOM, 0xFF35E0A1.toInt())
        assertNotEquals(spec(ThemeMode.PURPLE).primary, mint.primary)
        assertTrue(saturation(mint.primary) > 0.4f)
        assertNotEquals(mint.primary, mint.secondary)
    }

    @Test
    fun `auto mode without a wallpaper seed falls back to the purple palette`() {
        val auto = spec(ThemeMode.AUTO)
        assertEquals(OrbitPalettes.Purple.primary, auto.primary)
    }

    @Test
    fun `colour maths helpers stay in range`() {
        assertEquals(0f, OrbitPalettes.normalizeHue(360f), 0.001f)
        assertEquals(10f, OrbitPalettes.normalizeHue(-350f), 0.001f)
        val blended = OrbitPalettes.blend(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f)
        val r = (blended shr 16) and 0xFF
        assertTrue("blend midpoint channel: $r", r in 125..130)
        val hsv = OrbitPalettes.hsv(0xFFFF0000.toInt())
        assertEquals(0f, hsv[0], 0.01f)
        assertEquals(1f, hsv[1], 0.01f)
        assertEquals(0xFFFF0000.toInt(), OrbitPalettes.fromHsv(0f, 1f, 1f))
    }

    private fun luminance(color: Int): Float {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun saturation(color: Int): Float {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        return if (max <= 0f) 0f else (max - min) / max
    }
}
