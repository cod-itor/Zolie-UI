package com.zolie.app

import com.zolie.app.core.image.StableImageCacheKeys
import com.zolie.app.core.media.mediaCacheKey
import com.zolie.app.core.media.preloadLimit
import com.zolie.app.core.media.videoCacheBytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VideoCacheRulesTest {
    private val base = "https://media.example.com/zolie/reels/a1.mp4"

    @Test
    fun `a link that is signed again keeps its key`() {
        val first = mediaCacheKey("$base?X-Amz-Date=20260101&X-Amz-Signature=aaa")
        assertEquals("/zolie/reels/a1.mp4", first)
        assertEquals(first, mediaCacheKey("$base?X-Amz-Date=20260102&X-Amz-Signature=bbb"))
        assertEquals(first, mediaCacheKey(base))
    }

    @Test
    fun `a new version or another video gets another key`() {
        val first = mediaCacheKey("$base?v=1&X-Amz-Signature=aaa")
        assertEquals(first, mediaCacheKey("$base?X-Amz-Signature=bbb&v=1"))
        assertNotEquals(first, mediaCacheKey("$base?v=2&X-Amz-Signature=aaa"))
        assertNotEquals(first, mediaCacheKey("$base?X-Amz-Signature=aaa"))
        assertNotEquals(mediaCacheKey(base), mediaCacheKey(base.replace("a1", "a2")))
    }

    @Test
    fun `local files keep their full address`() {
        assertEquals("content://media/video/7?x=1", mediaCacheKey("content://media/video/7?x=1"))
    }

    @Test
    fun `signed images keep their version`() {
        val url = "https://media.example.com/p.jpg?X-Amz-Signature=aaa"
        assertEquals("https://media.example.com/p.jpg", StableImageCacheKeys.keyFor(url))
        assertEquals("https://media.example.com/p.jpg?v=2", StableImageCacheKeys.keyFor("$url&v=2"))
    }

    @Test
    fun `preloading follows data saver and the network`() {
        assertEquals(0, preloadLimit(dataSaver = true, metered = false))
        assertEquals(0, preloadLimit(dataSaver = true, metered = true))
        assertEquals(1, preloadLimit(dataSaver = false, metered = true))
        assertEquals(2, preloadLimit(dataSaver = false, metered = false))
    }

    @Test
    fun `the cache is smaller when storage is low`() {
        val gb = 1024L * 1024 * 1024
        assertEquals(150L * 1024 * 1024, videoCacheBytes(gb - 1))
        assertEquals(400L * 1024 * 1024, videoCacheBytes(gb))
    }
}
