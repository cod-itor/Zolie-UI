package com.zolie.app

import com.zolie.app.core.realtime.StompCodec
import com.zolie.app.core.realtime.StompFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StompCodecTest {
    private val nul = "\u0000"

    @Test
    fun connectFrameIsEncodedWithoutEscapingAndEndsWithNul() {
        val encoded = StompCodec.encode(
            StompFrame(StompFrame.CONNECT, mapOf("accept-version" to "1.2", "Authorization" to "Bearer a:b"))
        )
        assertEquals("CONNECT\naccept-version:1.2\nAuthorization:Bearer a:b\n\n$nul", encoded)
    }

    @Test
    fun subscribeFrameEndsWithNul() {
        val encoded = StompCodec.encode(
            StompFrame(StompFrame.SUBSCRIBE, mapOf("id" to "sub-1", "destination" to "/user/queue/messages"))
        )
        assertEquals("SUBSCRIBE\nid:sub-1\ndestination:/user/queue/messages\n\n$nul", encoded)
    }

    @Test
    fun sendFrameCarriesBodyAndEndsWithNul() {
        val encoded = StompCodec.encode(
            StompFrame(StompFrame.SEND, mapOf("destination" to "/app/watch"), """{"posts":[]}""")
        )
        assertEquals("SEND\ndestination:/app/watch\n\n{\"posts\":[]}$nul", encoded)
    }

    @Test
    fun messageFrameDecodesHeadersAndBody() {
        val frame = StompCodec.decode(
            "MESSAGE\ndestination:/user/queue/acks\ncontent-type:application/json\n\n{\"a\":1}$nul"
        ).single()
        assertEquals(StompFrame.MESSAGE, frame.command)
        assertEquals("/user/queue/acks", frame.header("destination"))
        assertEquals("application/json", frame.header("content-type"))
        assertEquals("""{"a":1}""", frame.body)
    }

    @Test
    fun severalFramesDecodeFromOneText() {
        val frames = StompCodec.decode(
            "CONNECTED\nversion:1.2\n\n${nul}MESSAGE\ndestination:/a\n\none$nul\nMESSAGE\ndestination:/b\n\ntwo$nul"
        )
        assertEquals(listOf("CONNECTED", "MESSAGE", "MESSAGE"), frames.map { it.command })
        assertEquals(listOf("", "one", "two"), frames.map { it.body })
    }

    @Test
    fun heartbeatNewlinesAreIgnored() {
        assertTrue(StompCodec.decode(StompCodec.HEARTBEAT).isEmpty())
        assertTrue(StompCodec.decode("\r\n\n").isEmpty())
        val frame = StompCodec.decode("\n\r\nMESSAGE\ndestination:/a\n\nx$nul\n").single()
        assertEquals("x", frame.body)
    }

    @Test
    fun crlfLineEndingsDecode() {
        val frame = StompCodec.decode(
            "MESSAGE\r\ndestination:/a\r\ncontent-type:application/json\r\n\r\n{}$nul"
        ).single()
        assertEquals("MESSAGE", frame.command)
        assertEquals("/a", frame.header("destination"))
        assertEquals("application/json", frame.header("content-type"))
        assertEquals("{}", frame.body)
    }

    @Test
    fun headerEscapingRoundTripsForNonConnectFrames() {
        val value = "a:b\nc\\d\re\\n"
        val original = StompFrame(StompFrame.SEND, mapOf("x:key" to value), "body")
        val encoded = StompCodec.encode(original)
        assertTrue(encoded.contains("x\\ckey:a\\cb\\nc\\\\d\\re\\\\n\n"))
        assertEquals(original, StompCodec.decode(encoded).single())
    }

    @Test
    fun repeatedHeaderKeepsFirstValue() {
        val frame = StompCodec.decode("MESSAGE\nfoo:first\nfoo:second\n\n$nul").single()
        assertEquals("first", frame.header("foo"))
    }
}
