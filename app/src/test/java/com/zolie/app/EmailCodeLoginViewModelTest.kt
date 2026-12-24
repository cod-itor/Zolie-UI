package com.zolie.app

import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.feature.auth.EmailCodeLoginViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmailCodeLoginViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sendingACodeStartsWaitingAndTheCountdown() = runTest(dispatcher) {
        val api = RecordingAuthApi()
        val viewModel = viewModel(api)

        viewModel.sendCode("sreypich@gmail.com")
        runCurrent()

        assertTrue(viewModel.waitingForCode)
        assertFalse(viewModel.isSending)
        assertEquals("sreypich@gmail.com", api.lastEmailCodeRequest?.identifier)
        assertEquals(60, viewModel.sendBlockedSeconds(" SreyPich@gmail.com "))
        assertEquals(0, viewModel.sendBlockedSeconds("dara@gmail.com"))
        advanceUntilIdle()
        assertEquals(0, viewModel.sendBlockedSeconds("sreypich@gmail.com"))
    }

    @Test
    fun wrongCodeIsClearedAndReported() = runTest(dispatcher) {
        val api = RecordingAuthApi(
            loginThrows = testHttpError(422, "INVALID_CODE", "This code is not right. You have 1 try left.")
        )
        val viewModel = viewModel(api)
        viewModel.sendCode("sreypich@gmail.com")
        advanceUntilIdle()
        viewModel.updateCode("123456")

        viewModel.verify()
        runCurrent()

        assertEquals("123456", api.lastLoginRequest?.code)
        assertEquals("", viewModel.code)
        assertEquals(1, (viewModel.codeError as AppError.Api).triesLeft)
        assertFalse(viewModel.isVerifying)
    }

    private fun TestScope.viewModel(api: RecordingAuthApi): EmailCodeLoginViewModel {
        val repository = AuthRepository(
            authGateway = RecordingAuthGateway(),
            authApi = api,
            accountApi = StubAccountApi(),
            interestsApi = StubInterestsApi(),
            json = NetworkClient.createJson()
        )
        val sessionManager = SessionManager(repository, FakePreferences(), SessionEventBus(), backgroundScope)
        return EmailCodeLoginViewModel(repository, sessionManager)
    }
}
