package dev.orbit.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the promise of the wallpaper appearance feature: choosing "Orijinal" must leave nothing
 * between the Android wallpaper and the ORBIT controls, no matter what the store still holds.
 */
class WallpaperAppearanceTest {

    @Test
    fun `original mode removes dim tint waves glow and vignette`() {
        val look = WallpaperAppearance(
            mode = WallpaperMode.ORIGINAL,
            dim = 0.7f,
            tint = 1f,
            layerOpacity = 1f,
            waves = true,
            glow = true,
            vignette = true,
        ).effective()

        assertEquals(0f, look.dim, 0f)
        assertEquals(0f, look.tint, 0f)
        assertFalse("waves must be off", look.waves)
        assertFalse("ambient glow must be off", look.glow)
        assertFalse("vignette must be off", look.vignette)
        assertTrue("localised glass surfaces stay on for readability", look.glass)
    }

    @Test
    fun `original mode survives stale stored alphas`() {
        // A build where the user had 80 % dimming and every effect on.
        val stored = WallpaperAppearance(
            mode = WallpaperMode.ORIGINAL,
            dim = WallpaperAppearance.MAX_DIM,
            tint = 1f,
            layerOpacity = 1f,
        )
        assertTrue(stored.isCleanWallpaper)
        assertEquals(WallpaperMode.ORIGINAL, stored.effective().mode)
    }

    @Test
    fun `balanced keeps the orbit identity over the wallpaper`() {
        val look = WallpaperAppearance.presetOf(WallpaperMode.BALANCED)
        assertTrue("balanced darkens a little", look.dim > 0f)
        assertTrue("balanced keeps the colour layer", look.tint > 0f)
        assertTrue("balanced keeps its decorative identity", look.waves && look.glow && look.vignette)
        assertTrue("balanced still shows the photo", look.dim <= 0.35f)
        assertFalse(look.isCleanWallpaper)
    }

    @Test
    fun `readable dims more than balanced but stays transparent`() {
        val balanced = WallpaperAppearance.presetOf(WallpaperMode.BALANCED)
        val readable = WallpaperAppearance.presetOf(WallpaperMode.READABLE)
        assertTrue(readable.dim > balanced.dim)
        assertTrue(readable.tint > balanced.tint)
        assertTrue("readable must never become an opaque screen", readable.dim < 0.5f)
    }

    @Test
    fun `custom keeps the manual values`() {
        val custom = WallpaperAppearance(
            mode = WallpaperMode.CUSTOM,
            dim = 0.12f,
            tint = 0.08f,
            layerOpacity = 0.4f,
            waves = false,
            glow = true,
            vignette = false,
            glass = false,
        ).effective()

        assertEquals(0.12f, custom.dim, 1e-6f)
        assertEquals(0.08f, custom.tint, 1e-6f)
        assertEquals(0.4f, custom.layerOpacity, 1e-6f)
        assertFalse(custom.waves)
        assertTrue(custom.glow)
        assertFalse(custom.vignette)
        assertFalse(custom.glass)
    }

    @Test
    fun `alphas are clamped into their supported range`() {
        val wild = WallpaperAppearance(
            mode = WallpaperMode.CUSTOM,
            dim = 9f,
            tint = -3f,
            layerOpacity = 12f,
        ).sanitized()

        assertEquals(WallpaperAppearance.MAX_DIM, wild.dim, 1e-6f)
        assertEquals(0f, wild.tint, 1e-6f)
        assertEquals(1f, wild.layerOpacity, 1e-6f)
    }

    @Test
    fun `unknown or missing mode ids fall back to balanced`() {
        assertEquals(WallpaperMode.BALANCED, WallpaperMode.fromId(null))
        assertEquals(WallpaperMode.BALANCED, WallpaperMode.fromId(""))
        assertEquals(WallpaperMode.BALANCED, WallpaperMode.fromId("SOMETHING_ELSE"))
        assertEquals(WallpaperMode.ORIGINAL, WallpaperMode.fromId("ORIGINAL"))
    }

    @Test
    fun `preset written by the repository describes itself`() {
        WallpaperMode.entries.forEach { mode ->
            val preset = WallpaperAppearance.presetOf(mode)
            assertEquals(mode, preset.mode)
            assertEquals("a preset must survive a round trip through effective()", preset, preset.effective())
        }
    }

    @Test
    fun `clean wallpaper flag follows the visible layers`() {
        assertTrue(WallpaperAppearance(mode = WallpaperMode.ORIGINAL).isCleanWallpaper)
        assertFalse(WallpaperAppearance(mode = WallpaperMode.BALANCED).isCleanWallpaper)
        assertFalse(WallpaperAppearance(mode = WallpaperMode.READABLE).isCleanWallpaper)
        // Custom with everything at zero is as clean as Original.
        assertTrue(
            WallpaperAppearance(
                mode = WallpaperMode.CUSTOM,
                dim = 0f,
                tint = 0f,
                waves = false,
                glow = false,
                vignette = false,
            ).isCleanWallpaper,
        )
    }
}
