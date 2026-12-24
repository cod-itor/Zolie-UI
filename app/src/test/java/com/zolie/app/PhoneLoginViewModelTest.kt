package com.zolie.app

import android.app.Activity
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.PhoneOtpEvent
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.feature.auth.PhoneLoginViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneLoginViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val gateway = RecordingAuthGateway().apply {
        otpEvent = PhoneOtpEvent.CodeSent("verification-1", "+85512345678")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun codesThatAreNotSixDigitsAreIgnored() = runTest(dispatcher) {
        val viewModel = viewModelWithSentCode()

        listOf("", "12345", "1234567").forEach {
            viewModel.updateCode(it)
            viewModel.verifyCode()
            runCurrent()
        }

        assertEquals(0, gateway.verifyOtpCalls)
        assertFalse(viewModel.isVerifying)
    }

    @Test
    fun verifyWithoutASentCodeDoesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.updateCode("123456")

        viewModel.verifyCode()
        runCurrent()

        assertEquals(0, gateway.verifyOtpCalls)
    }

    @Test
    fun wrongOrExpiredOtpClearsTheCode() = runTest(dispatcher) {
        listOf(R.string.error_auth_invalid_otp, R.string.error_auth_otp_expired).forEach { resId ->
            gateway.verifyOtpResult = failure(resId)
            val viewModel = viewModelWithSentCode()
            viewModel.updateCode("123456")

            viewModel.verifyCode()
            runCurrent()

            assertEquals("", viewModel.code)
            assertEquals(resId, viewModel.error?.messageResId)
        }
    }

    @Test
    fun otherVerifyFailuresKeepTheCodeAndDoubleTapVerifiesOnce() = runTest(dispatcher) {
        gateway.verifyOtpResult = failure(R.string.state_error_generic)
        val viewModel = viewModelWithSentCode()
        viewModel.updateCode("123456")

        viewModel.verifyCode()
        viewModel.verifyCode()
        runCurrent()

        assertEquals(1, gateway.verifyOtpCalls)
        assertEquals("123456", viewModel.code)
        assertFalse(viewModel.isVerifying)
    }

    private fun failure(resId: Int) = ApiResult.Failure(AppError.Auth("nope", messageResId = resId))

    private fun TestScope.viewModelWithSentCode(): PhoneLoginViewModel {
        val viewModel = viewModel()
        viewModel.sendCode(unconstructedActivity(), "+85512345678", forceResend = false)
        advanceUntilIdle()
        assertEquals("verification-1", viewModel.verificationId)
        return viewModel
    }

    private fun TestScope.viewModel(): PhoneLoginViewModel {
        val repository = AuthRepository(
            authGateway = gateway,
            authApi = RecordingAuthApi(),
            accountApi = StubAccountApi(),
            interestsApi = StubInterestsApi(),
            json = NetworkClient.createJson()
        )
        val sessionManager = SessionManager(repository, FakePreferences(), SessionEventBus(), backgroundScope)
        return PhoneLoginViewModel(repository, sessionManager)
    }

    private fun unconstructedActivity(): Activity {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        return unsafeClass.getMethod("allocateInstance", Class::class.java)
            .invoke(unsafe, Activity::class.java) as Activity
    }
}
