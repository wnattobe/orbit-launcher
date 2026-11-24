package dev.orbit.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Priority, dedupe and bounding rules of the icon request queue. */
class IconRequestQueueTest {

    private fun app(key: String) = AppEntry(
        key = key,
        packageName = key.substringBefore('/'),
        activityName = key.substringAfter('/'),
        label = key,
    )

    private fun request(key: String, profile: IconProfile = IconProfile.PANEL) =
        IconRequestQueue.Request(app(key), profile)

    @Test
    fun `a key is queued at most once`() {
        val queue = IconRequestQueue()
        assertTrue(queue.enqueue(app("a/A"), IconProfile.PANEL, IconRequestQueue.VISIBLE))
        assertTrue(queue.enqueue(app("a/A"), IconProfile.PANEL, IconRequestQueue.VISIBLE))
        assertEquals(1, queue.size())
    }

    @Test
    fun `asking again with a better priority upgrades the pending request`() {
        val queue = IconRequestQueue()
        queue.enqueue(app("a/A"), IconProfile.PANEL, IconRequestQueue.BACKGROUND)
        queue.enqueue(app("b/B"), IconProfile.PANEL, IconRequestQueue.BACKGROUND)
        queue.enqueue(app("b/B"), IconProfile.PANEL, IconRequestQueue.VISIBLE)

        // b was queued last but became visible, so it must be served first.
        assertEquals("b/B", queue.take()?.app?.key)
        assertEquals("a/A", queue.take()?.app?.key)
    }

    @Test
    fun `visible work is served before the fling destination, nearby and background work`() {
        val queue = IconRequestQueue()
        queue.enqueue(app("bg/Bg"), IconProfile.PANEL, IconRequestQueue.BACKGROUND)
        queue.enqueue(app("near/Near"), IconProfile.PANEL, IconRequestQueue.NEARBY)
        queue.enqueue(app("dest/Dest"), IconProfile.PANEL, IconRequestQueue.DESTINATION)
        queue.enqueue(app("vis/Vis"), IconProfile.PANEL, IconRequestQueue.VISIBLE)

        assertEquals("vis/Vis", queue.take()?.app?.key)
        assertEquals("dest/Dest", queue.take()?.app?.key)
        assertEquals("near/Near", queue.take()?.app?.key)
        assertEquals("bg/Bg", queue.take()?.app?.key)
    }

    @Test
    fun `requests of the same priority keep their order`() {
        val queue = IconRequestQueue()
        listOf("one/One", "two/Two", "three/Three").forEach {
            queue.enqueue(app(it), IconProfile.PANEL, IconRequestQueue.VISIBLE)
        }
        assertEquals("one/One", queue.take()?.app?.key)
        assertEquals("two/Two", queue.take()?.app?.key)
        assertEquals("three/Three", queue.take()?.app?.key)
        assertNull(queue.take())
    }

    @Test
    fun `background prefetch can be dropped without touching visible work`() {
        val queue = IconRequestQueue()
        queue.enqueue(app("vis/Vis"), IconProfile.PANEL, IconRequestQueue.VISIBLE)
        queue.enqueue(app("near/Near"), IconProfile.PANEL, IconRequestQueue.NEARBY)
        queue.enqueue(app("bg1/Bg"), IconProfile.PANEL, IconRequestQueue.BACKGROUND)
        queue.enqueue(app("bg2/Bg"), IconProfile.PANEL, IconRequestQueue.BACKGROUND)

        assertEquals(2, queue.dropBelow(IconRequestQueue.BACKGROUND))
        assertEquals(2, queue.size())
        assertEquals("vis/Vis", queue.take()?.app?.key)
        assertEquals("near/Near", queue.take()?.app?.key)
    }

    @Test
    fun `the same app can be queued at both resolutions`() {
        val queue = IconRequestQueue()
        assertTrue(queue.enqueue(app("a/A"), IconProfile.HOME, IconRequestQueue.VISIBLE))
        assertTrue(queue.enqueue(app("a/A"), IconProfile.PANEL, IconRequestQueue.VISIBLE))
        assertEquals(2, queue.size())
        assertTrue(queue.contains("a/A", IconProfile.HOME))
        assertTrue(queue.contains("a/A", IconProfile.PANEL))
    }

    @Test
    fun `dropOutside removes the rows a fling flew past but keeps the landing window`() {
        val queue = IconRequestQueue()
        queue.enqueue(app("vis/Vis"), IconProfile.PANEL, IconRequestQueue.VISIBLE)
        queue.enqueue(app("dest/Dest"), IconProfile.PANEL, IconRequestQueue.DESTINATION)
        queue.enqueue(app("pass1/Pass"), IconProfile.PANEL, IconRequestQueue.NEARBY)
        queue.enqueue(app("pass2/Pass"), IconProfile.PANEL, IconRequestQueue.BACKGROUND)

        val keep = setOf(
            IconProfile.cacheKey("vis/Vis", IconProfile.PANEL),
            IconProfile.cacheKey("dest/Dest", IconProfile.PANEL),
        )
        assertEquals(2, queue.dropOutside(keep))
        assertEquals(2, queue.size())
        // Visible work is never dropped, even when the caller forgets to list it.
        assertTrue(queue.contains("vis/Vis", IconProfile.PANEL))
        assertTrue(queue.contains("dest/Dest", IconProfile.PANEL))
        assertFalse(queue.contains("pass1/Pass", IconProfile.PANEL))
        assertFalse(queue.contains("pass2/Pass", IconProfile.PANEL))
    }

    @Test
    fun `the queue refuses extra background work instead of growing`() {
        val queue = IconRequestQueue(capacity = 4)
        repeat(4) { index ->
            assertTrue(queue.enqueue(app("bg$index/Bg"), IconProfile.PANEL, IconRequestQueue.BACKGROUND))
        }
        assertFalse(queue.enqueue(app("more/More"), IconProfile.PANEL, IconRequestQueue.BACKGROUND))
        assertEquals(4, queue.size())

        // Visible work still gets in: the oldest background request is pushed out.
        assertTrue(queue.enqueue(app("vis/Vis"), IconProfile.PANEL, IconRequestQueue.VISIBLE))
        assertEquals(4, queue.size())
        assertFalse(queue.contains("bg0/Bg", IconProfile.PANEL))
        assertEquals("vis/Vis", queue.take()?.app?.key)
    }

    @Test
    fun `an empty queue returns null`() {
        assertNull(IconRequestQueue().take())
    }

    @Test
    fun `contains and clear follow the queue contents`() {
        val queue = IconRequestQueue()
        queue.enqueue(request("a/A"), IconRequestQueue.VISIBLE)
        assertTrue(queue.contains("a/A", IconProfile.PANEL))
        queue.clear()
        assertFalse(queue.contains("a/A", IconProfile.PANEL))
        assertEquals(0, queue.size())
    }
}
