package com.zolie.app

import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.feature.auth.CODE_ACCEPTED_PAUSE_MS
import com.zolie.app.feature.auth.ForgotPasswordViewModel
import com.zolie.app.feature.auth.ForgotStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class ForgotPasswordViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = RecordingAuthApi()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun acceptedCodeShowsAcceptedThenMovesToNewPassword() = runTest(dispatcher) {
        val viewModel = viewModelAtCodeStep()

        viewModel.continueToNewPassword()
        assertTrue(viewModel.isChecking)
        runCurrent()
        assertTrue(viewModel.codeAccepted)
        assertEquals(ForgotStep.CODE, viewModel.step)

        advanceTimeBy(CODE_ACCEPTED_PAUSE_MS - 1)
        runCurrent()
        assertEquals(ForgotStep.CODE, viewModel.step)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(ForgotStep.NEW_PASSWORD, viewModel.step)
        assertFalse(viewModel.isChecking)
        assertEquals("123456", viewModel.code)
        assertEquals("123456", api.checkRequests.single().code)
    }

    @Test
    fun wrongCodeStaysOnCodeStepAndClearsIt() = runTest(dispatcher) {
        api.checkHandler = {
            testErrorResponse(422, "INVALID_CODE", "This code is not right. You have 3 tries left.")
        }
        val viewModel = viewModelAtCodeStep()

        viewModel.continueToNewPassword()
        advanceUntilIdle()

        assertEquals(ForgotStep.CODE, viewModel.step)
        assertEquals("", viewModel.code)
        assertEquals(3, (viewModel.codeError as AppError.Api).triesLeft)
        assertFalse(viewModel.codeAccepted)
        assertFalse(viewModel.isChecking)
    }

    @Test
    fun expiredOrLockedCodeStaysOnCodeStepAndClearsIt() = runTest(dispatcher) {
        listOf(422 to "CODE_EXPIRED", 429 to "TOO_MANY_ATTEMPTS").forEach { (status, errorCode) ->
            api.checkHandler = { testErrorResponse(status, errorCode, "nope") }
            val viewModel = viewModelAtCodeStep()

            viewModel.continueToNewPassword()
            advanceUntilIdle()

            assertEquals(ForgotStep.CODE, viewModel.step)
            assertEquals("", viewModel.code)
            assertTrue((viewModel.codeError as AppError.Api).requiresNewCode)
            assertFalse(viewModel.codeAccepted)
        }
    }

    @Test
    fun serverFailureKeepsTheTypedCode() = runTest(dispatcher) {
        api.checkHandler = { testErrorResponse(500, "INTERNAL_ERROR", "nope") }
        val viewModel = viewModelAtCodeStep()

        viewModel.continueToNewPassword()
        advanceUntilIdle()

        assertEquals(ForgotStep.CODE, viewModel.step)
        assertEquals("123456", viewModel.code)
        assertEquals("INTERNAL_ERROR", (viewModel.codeError as AppError.Api).code)
    }

    @Test
    fun shortCodeIsRejectedWithoutARequest() = runTest(dispatcher) {
        val viewModel = viewModelAtCodeStep()
        viewModel.updateCode("123")

        viewModel.continueToNewPassword()
        advanceUntilIdle()

        assertEquals(R.string.error_auth_enter_otp, viewModel.codeError?.messageResId)
        assertTrue(api.checkRequests.isEmpty())
    }

    @Test
    fun doubleTapSendsOneCheck() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        api.checkHandler = {
            gate.await()
            Response.success(Unit)
        }
        val viewModel = viewModelAtCodeStep()

        viewModel.continueToNewPassword()
        viewModel.continueToNewPassword()
        runCurrent()
        viewModel.continueToNewPassword()
        gate.complete(Unit)
        runCurrent()
        viewModel.continueToNewPassword()
        advanceUntilIdle()

        assertEquals(1, api.checkRequests.size)
        assertEquals(ForgotStep.NEW_PASSWORD, viewModel.step)
    }

    @Test
    fun goingBackClearsTheAcceptedMark() = runTest(dispatcher) {
        val viewModel = viewModelAtNewPassword()
        viewModel.backToCode()
        assertFalse(viewModel.codeAccepted)
        assertEquals(ForgotStep.CODE, viewModel.step)

        viewModel.continueToNewPassword()
        advanceUntilIdle()
        viewModel.backToIdentifier()
        assertFalse(viewModel.codeAccepted)
        assertEquals(ForgotStep.IDENTIFIER, viewModel.step)

        viewModel.sendCode(IDENTIFIER)
        advanceUntilIdle()
        viewModel.updateCode("123456")
        viewModel.continueToNewPassword()
        advanceUntilIdle()
        viewModel.sendCode(IDENTIFIER)
        assertFalse(viewModel.codeAccepted)
        advanceUntilIdle()
        assertEquals(ForgotStep.CODE, viewModel.step)
    }

    @Test
    fun resetSendsTheCheckedCodeAndFinishes() = runTest(dispatcher) {
        val viewModel = viewModelAtNewPassword()
        viewModel.updateNewPassword("NewPass123!")
        viewModel.updateConfirmPassword("NewPass123!")

        viewModel.resetPassword()
        advanceUntilIdle()

        assertEquals(api.checkRequests.single().code, api.lastResetRequest?.code)
        assertEquals("123456", api.lastResetRequest?.code)
        assertEquals(ForgotStep.DONE, viewModel.step)
        assertEquals("", viewModel.code)
        assertEquals("", viewModel.newPassword)
    }

    @Test
    fun resendWaitAppliesOnlyToTheRequestedIdentifier() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.sendCode(IDENTIFIER)
        runCurrent()

        assertEquals(60, viewModel.sendBlockedSeconds(IDENTIFIER))
        assertEquals(60, viewModel.sendBlockedSeconds("  @Sreypich@Gmail.com "))
        assertEquals(0, viewModel.sendBlockedSeconds("dara@gmail.com"))
        advanceUntilIdle()
        assertEquals(0, viewModel.sendBlockedSeconds(IDENTIFIER))
    }

    private fun viewModel() = ForgotPasswordViewModel(
        AuthRepository(
            authGateway = RecordingAuthGateway(),
            authApi = api,
            accountApi = StubAccountApi(),
            interestsApi = StubInterestsApi(),
            json = NetworkClient.createJson()
        )
    )

    private fun TestScope.viewModelAtCodeStep(): ForgotPasswordViewModel {
        val viewModel = viewModel()
        viewModel.sendCode(IDENTIFIER)
        advanceUntilIdle()
        assertEquals(ForgotStep.CODE, viewModel.step)
        assertNull(viewModel.codeError)
        viewModel.updateCode("123456")
        return viewModel
    }

    private fun TestScope.viewModelAtNewPassword(): ForgotPasswordViewModel {
        val viewModel = viewModelAtCodeStep()
        viewModel.continueToNewPassword()
        advanceUntilIdle()
        assertEquals(ForgotStep.NEW_PASSWORD, viewModel.step)
        return viewModel
    }

    private companion object {
        const val IDENTIFIER = "sreypich@gmail.com"
    }
}
