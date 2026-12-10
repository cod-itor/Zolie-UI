package com.zolie.app

import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.parseErrorBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiResultTest {
    private val json = NetworkClient.createJson()

    @Test
    fun parsesZolieProblemJsonErrors() {
        val body = """{"status":403,"code":"PROFILE_REQUIRED","message":"Finish sign-up with POST /me/sync first."}"""
        val error = parseErrorBody(json, 403, body)

        assertEquals(403, error.status)
        assertEquals(ApiErrorCode.PROFILE_REQUIRED, error.code)
        assertTrue(error.isProfileRequired)
        assertEquals("Finish sign-up with POST /me/sync first.", error.userMessage)
    }

    @Test
    fun parsesRateLimitRetryAfterHeader() {
        val body = """{"status":429,"code":"RATE_LIMITED","message":"Too many requests. Try again later."}"""
        val error = parseErrorBody(json, 429, body, retryAfterHeader = "45")

        assertTrue(error.isRateLimited)
        assertEquals(45L, error.retryAfterSeconds)
    }

    @Test
    fun fallsBackCleanlyOnMalformedErrorBody() {
        val error = parseErrorBody(json, 502, "<html>Bad Gateway</html>")

        assertEquals(502, error.status)
        assertEquals("HTTP_502", error.code)
        assertEquals("Request failed (502).", error.userMessage)
    }

    @Test
    fun mapsKnownApiErrorCodesToLocalizedResources() {
        assertEquals(
            R.string.signup_username_taken,
            parseErrorBody(json, 409, """{"status":409,"code":"USERNAME_TAKEN","message":"Taken"}""").messageResId
        )
        assertEquals(
            R.string.error_auth_email_taken,
            parseErrorBody(json, 409, """{"status":409,"code":"EMAIL_TAKEN","message":"Taken"}""").messageResId
        )
        assertEquals(
            R.string.signup_error_under_13,
            parseErrorBody(json, 422, """{"status":422,"code":"UNDER_13","message":"Too young"}""").messageResId
        )
        assertEquals(
            R.string.error_api_rate_limited,
            parseErrorBody(json, 429, """{"status":429,"code":"RATE_LIMITED","message":"Slow down"}""").messageResId
        )
        assertEquals(
            R.string.error_auth_session_rejected,
            parseErrorBody(json, 401, """{"status":401,"code":"INVALID_TOKEN","message":"Expired"}""").messageResId
        )
    }
}