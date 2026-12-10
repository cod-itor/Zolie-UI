package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkClientTest {

    @Test
    fun keepsEmulatorHostOnEmulatorInDebug() {
        val url = NetworkClient.resolveApiBaseUrl(
            configuredUrl = "http://10.0.2.2:8080/api/v1/",
            isDebug = true,
            isEmulator = true
        )
        assertEquals("http://10.0.2.2:8080/api/v1/", url)
    }

    @Test
    fun rewritesEmulatorHostToLoopbackOnPhysicalDeviceInDebug() {
        val url = NetworkClient.resolveApiBaseUrl(
            configuredUrl = "http://10.0.2.2:8080/api/v1",
            isDebug = true,
            isEmulator = false
        )
        assertEquals("http://127.0.0.1:8080/api/v1/", url)
    }

    @Test
    fun leavesHostedUrlUntouchedOnPhysicalDevice() {
        val url = NetworkClient.resolveApiBaseUrl(
            configuredUrl = "https://api.zolie.app/api/v1",
            isDebug = true,
            isEmulator = false
        )
        assertEquals("https://api.zolie.app/api/v1/", url)
    }

    @Test
    fun neverRewritesInReleaseBuild() {
        val url = NetworkClient.resolveApiBaseUrl(
            configuredUrl = "http://10.0.2.2:8080/api/v1/",
            isDebug = false,
            isEmulator = false
        )
        assertEquals("http://10.0.2.2:8080/api/v1/", url)
    }
}