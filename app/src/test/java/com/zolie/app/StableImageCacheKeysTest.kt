package com.zolie.app

import com.zolie.app.core.image.StableImageCacheKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StableImageCacheKeysTest {
    @Test
    fun stripsQueryFromPresignedUrls() {
        val url = "https://bucket.r2.example.com/avatars/a.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256" +
            "&X-Amz-Credential=abc%2F2026&X-Amz-Expires=3600&X-Amz-Signature=deadbeef"

        assertEquals("https://bucket.r2.example.com/avatars/a.jpg", StableImageCacheKeys.keyFor(url))
    }

    @Test
    fun detectsSignatureParametersCaseInsensitively() {
        assertEquals(
            "https://cdn.example.com/p.png",
            StableImageCacheKeys.keyFor("https://cdn.example.com/p.png?x-amz-signature=abc")
        )
        assertEquals(
            "https://cdn.example.com/p.png",
            StableImageCacheKeys.keyFor("https://cdn.example.com/p.png?a=1&X-AMZ-EXPIRES=60")
        )
    }

    @Test
    fun keepsUrlsWithoutQueryOrWithOrdinaryQuery() {
        assertNull(StableImageCacheKeys.keyFor("https://cdn.example.com/p.png"))
        assertNull(StableImageCacheKeys.keyFor("https://cdn.example.com/p.png?w=200&h=200"))
        assertNull(StableImageCacheKeys.keyFor("https://cdn.example.com/p.png?token=abc"))
    }

    @Test
    fun ignoresSignatureNamesThatAreOnlySubstringsOfOtherParameters() {
        assertNull(StableImageCacheKeys.keyFor("https://cdn.example.com/p.png?not-x-amz-signature-here=1"))
    }
}
