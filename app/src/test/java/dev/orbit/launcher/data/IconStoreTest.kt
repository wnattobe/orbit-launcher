package dev.orbit.launcher.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class IconStoreTest {

    private fun icon(): ImageBitmap = object : ImageBitmap {
        override val width: Int = 1
        override val height: Int = 1
        override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888
        override val colorSpace: ColorSpace = ColorSpaces.Srgb
        override val hasAlpha: Boolean = true

        override fun readPixels(
            buffer: IntArray,
            startX: Int,
            startY: Int,
            width: Int,
            height: Int,
            bufferOffset: Int,
            stride: Int,
        ) = Unit

        override fun prepareToDraw() = Unit
    }

    @Test
    fun `pinned visible icon survives unrelated home publications`() {
        val store = IconStore()
        store.pinHome(setOf("dial/A"))
        store.put("dial/A", icon(), IconProfile.HOME)
        repeat(60) { index -> store.put("panel/$index", icon(), IconProfile.HOME) }

        assertNotNull("a pinned dial icon must never be evicted", store["dial/A"])
        assertEquals(48, store.count(IconProfile.HOME))
    }

    @Test
    fun `republishing an icon refreshes its eviction order`() {
        val store = IconStore()
        repeat(48) { index -> store.put("app/$index", icon(), IconProfile.HOME) }
        // Re-publish the oldest key, then publish one more: the refreshed key must survive and
        // its neighbour (the next oldest) must be the one evicted.
        store.put("app/0", icon(), IconProfile.HOME)
        store.put("app/48", icon(), IconProfile.HOME)

        assertNotNull(store["app/0"])
        assertNull(store["app/1"])
        assertEquals(48, store.count(IconProfile.HOME))
    }

    @Test
    fun `remove drops the pinned marker too`() {
        val store = IconStore()
        store.pinHome(setOf("dial/A"))
        store.put("dial/A", icon(), IconProfile.HOME)
        store.remove("dial/A")

        assertNull(store["dial/A"])
    }
}
