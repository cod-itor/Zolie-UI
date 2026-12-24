package com.zolie.app

import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.parseErrorBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun mapsEmailCodeErrorsToDedicatedResources() {
        val tooMany = parseErrorBody(json, 429, """{"status":429,"code":"TOO_MANY_ATTEMPTS","message":"Locked"}""")
        assertEquals(R.string.error_code_too_many_attempts, tooMany.messageResId)
        assertTrue(tooMany.isTooManyAttempts)
        assertTrue(tooMany.requiresNewCode)

        val invalid = parseErrorBody(json, 422, """{"status":422,"code":"INVALID_CODE","message":"Wrong"}""")
        assertEquals(R.string.error_code_invalid, invalid.messageResId)
        assertTrue(invalid.isInvalidCode)
        assertFalse(invalid.requiresNewCode)

        val expired = parseErrorBody(json, 422, """{"status":422,"code":"CODE_EXPIRED","message":"Old"}""")
        assertEquals(R.string.error_code_expired, expired.messageResId)
        assertTrue(expired.isCodeExpired)
        assertTrue(expired.requiresNewCode)

        val rateLimited = parseErrorBody(json, 429, """{"status":429,"code":"RATE_LIMITED","message":"Slow"}""")
        assertEquals(R.string.error_api_rate_limited, rateLimited.messageResId)
        assertFalse(rateLimited.requiresNewCode)
    }

    @Test
    fun parsesTriesLeftFromInvalidCodeMessages() {
        fun triesFor(code: String, message: String) =
            parseErrorBody(json, 422, """{"status":422,"code":"$code","message":"$message"}""").triesLeft

        assertEquals(3, triesFor("INVALID_CODE", "This code is not right. You have 3 tries left."))
        assertEquals(1, triesFor("INVALID_CODE", "This code is not right. You have 1 try left."))
        assertNull(triesFor("INVALID_CODE", "This code is not right."))
        assertNull(triesFor("CODE_EXPIRED", "You have 3 tries left."))
    }

    @Test
    fun invalidCodeAskingForANewOneMeansTheCodeIsGone() {
        val gone = parseErrorBody(
            json, 422, """{"status":422,"code":"INVALID_CODE","message":"This code is not right. Ask for a new one."}"""
        )
        assertTrue(gone.isCodeGone)
        assertTrue(gone.requiresNewCode)
        assertNull(gone.triesLeft)
        assertEquals(R.string.error_code_gone, gone.messageResId)

        val expired = parseErrorBody(
            json, 422, """{"status":422,"code":"CODE_EXPIRED","message":"Ask for a new one."}"""
        )
        assertFalse(expired.isCodeGone)
        assertEquals(R.string.error_code_expired, expired.messageResId)
    }

    @Test
    fun invalidCredentialsIsNotAnAuthErrorEvenOn401() {
        val error = parseErrorBody(json, 401, """{"status":401,"code":"INVALID_CREDENTIALS","message":"Wrong"}""")

        assertTrue(error.isInvalidCredentials)
        assertFalse(error.isAuthError)
        assertEquals(R.string.error_auth_invalid_credentials, error.messageResId)
    }

    @Test
    fun authErrorsAreRecognisedByStatusOrCode() {
        assertTrue(parseErrorBody(json, 401, """{"status":401,"code":"INVALID_TOKEN","message":"x"}""").isAuthError)
        assertTrue(parseErrorBody(json, 400, """{"status":400,"code":"AUTH_REQUIRED","message":"x"}""").isAuthError)
        assertTrue(parseErrorBody(json, 401, "").isAuthError)
        assertFalse(parseErrorBody(json, 403, """{"status":403,"code":"FORBIDDEN","message":"x"}""").isAuthError)
    }

    @Test
    fun mapsServiceUnavailableCodesToDedicatedResources() {
        fun resFor(status: Int, code: String) =
            parseErrorBody(json, status, """{"status":$status,"code":"$code","message":"m"}""").messageResId

        assertEquals(R.string.error_email_unavailable, resFor(503, "EMAIL_UNAVAILABLE"))
        assertEquals(R.string.error_login_unavailable, resFor(503, "LOGIN_UNAVAILABLE"))
        assertEquals(R.string.error_storage_unavailable, resFor(503, "STORAGE_UNAVAILABLE"))
        assertEquals(R.string.error_conflict, resFor(409, "CONFLICT"))
        assertEquals(R.string.error_file_too_large, resFor(413, "FILE_TOO_LARGE"))
        assertEquals(R.string.error_not_found, resFor(404, "NOT_FOUND"))
        assertEquals(R.string.error_account_suspended, resFor(403, "ACCOUNT_SUSPENDED"))
    }

    @Test
    fun fallsBackOnStatusWhenCodeIsUnknown() {
        fun resFor(status: Int, code: String) =
            parseErrorBody(json, status, """{"status":$status,"code":"$code","message":"m"}""").messageResId

        assertEquals(R.string.error_file_too_large, resFor(413, "SOMETHING_ELSE"))
        assertEquals(R.string.error_not_found, resFor(404, "SOMETHING_ELSE"))
        assertEquals(R.string.error_server_unavailable, resFor(500, "SOMETHING_ELSE"))
        assertEquals(R.string.error_server_unavailable, resFor(503, "SOMETHING_ELSE"))
        assertEquals(R.string.error_server_unavailable, resFor(400, "INTERNAL_ERROR"))
        assertNull(resFor(400, "SOMETHING_ELSE"))
        assertNull(resFor(403, "FORBIDDEN"))
    }

    @Test
    fun nonJsonBodiesFallBackToGenericMessageExceptServerErrors() {
        assertEquals(R.string.state_error_generic, parseErrorBody(json, 400, "<html>bad</html>").messageResId)
        assertEquals(R.string.state_error_generic, parseErrorBody(json, 418, null).messageResId)
        assertEquals(R.string.error_server_unavailable, parseErrorBody(json, 502, "<html>Bad Gateway</html>").messageResId)
        assertEquals(R.string.error_not_found, parseErrorBody(json, 404, "not json").messageResId)
        assertEquals(R.string.error_file_too_large, parseErrorBody(json, 413, "").messageResId)
    }

    @Test
    fun specificCodesWinOverStatusFallbacks() {
        val error = parseErrorBody(json, 404, """{"status":404,"code":"USERNAME_TAKEN","message":"m"}""")
        assertEquals(R.string.signup_username_taken, error.messageResId)

        val suspended = parseErrorBody(json, 500, """{"status":500,"code":"ACCOUNT_SUSPENDED","message":"m"}""")
        assertEquals(R.string.error_account_suspended, suspended.messageResId)
    }
}
