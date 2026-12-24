package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.feature.sneh.SnehLocationResult
import com.zolie.app.feature.today.CachedToday
import com.zolie.app.feature.today.IntroChoice
import com.zolie.app.feature.today.LocateIssue
import com.zolie.app.feature.today.ProvinceDto
import com.zolie.app.feature.today.TodayCache
import com.zolie.app.feature.today.TodayDto
import com.zolie.app.feature.today.TodayPreferences
import com.zolie.app.feature.today.TodayRepository
import com.zolie.app.feature.today.TodayRules
import com.zolie.app.feature.today.TodaySettings
import com.zolie.app.feature.today.TodayViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOW = 1_798_081_200_000L

private fun dto(tag: String) = TodayDto(updatedAt = tag)

private class FakeTodayPreferences(initial: TodaySettings) : TodayPreferences {
    override val settings = MutableStateFlow(initial)
    override suspend fun update(change: (TodaySettings) -> TodaySettings) {
        settings.value = change(settings.value)
    }
}

private class FakeTodayCache : TodayCache {
    val saved = mutableMapOf<String?, CachedToday>()
    override suspend fun read(province: String?) = saved[province]
    override suspend fun write(province: String?, value: CachedToday) {
        saved[province] = value
    }
    override suspend fun readProvinces(): List<ProvinceDto>? = null
    override suspend fun writeProvinces(provinces: List<ProvinceDto>) = Unit
}

private class FakeTodayRepository : TodayRepository {
    val asked = mutableListOf<String?>()
    var handler: suspend (String?) -> ApiResult<TodayDto> = { ApiResult.Success(dto("server-$it")) }

    override suspend fun today(province: String?): ApiResult<TodayDto> {
        asked += province
        return handler(province)
    }

    override suspend fun provinces(): ApiResult<List<ProvinceDto>> = ApiResult.Success(emptyList())
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest : MainDispatcherTest() {
    private val repository = FakeTodayRepository()
    private val preferences = FakeTodayPreferences(TodaySettings(provinceCode = "12"))
    private val cache = FakeTodayCache()
    private var located: suspend () -> SnehLocationResult = { SnehLocationResult.NotFound }

    private fun viewModel() =
        TodayViewModel(repository, preferences, cache, { located() }, { true }, { NOW })

    private fun stale(tag: String) = CachedToday(dto(tag), NOW - TodayRules.STALE_MS)

    @Test
    fun cachedCopyShowsFirstThenIsRefreshed() = test {
        cache.saved["12"] = stale("cached")
        val answer = CompletableDeferred<ApiResult<TodayDto>>()
        repository.handler = { answer.await() }
        val vm = viewModel()
        runCurrent()
        vm.onOpen()
        runCurrent()
        assertEquals("cached", vm.data?.data?.updatedAt)
        assertTrue(vm.isLoading)

        answer.complete(ApiResult.Success(dto("fresh")))
        runCurrent()
        assertEquals("fresh", vm.data?.data?.updatedAt)
        assertFalse(vm.isLoading)
        assertEquals("fresh", cache.saved["12"]?.data?.updatedAt)
    }

    @Test
    fun openingBeforeSettingsAreReadStillLoads() = test {
        val vm = viewModel()
        vm.onOpen()
        runCurrent()
        assertEquals(listOf<String?>("12"), repository.asked)
        assertEquals("server-12", vm.data?.data?.updatedAt)
    }

    @Test
    fun aFreshCopyIsNotReloadedOnOpenButRefreshForcesIt() = test {
        cache.saved["12"] = CachedToday(dto("cached"), NOW - 60_000)
        val vm = viewModel()
        runCurrent()
        vm.onOpen()
        runCurrent()
        assertTrue(repository.asked.isEmpty())

        vm.refresh()
        runCurrent()
        assertEquals("server-12", vm.data?.data?.updatedAt)
    }

    @Test
    fun aFailureKeepsTheCachedCopyAndSaysWhy() = test {
        cache.saved["12"] = stale("cached")
        val failure = AppError.Network(IOException("offline"))
        repository.handler = { ApiResult.Failure(failure) }
        val vm = viewModel()
        runCurrent()
        vm.onOpen()
        runCurrent()
        assertEquals("cached", vm.data?.data?.updatedAt)
        assertEquals(failure, vm.error)
        assertFalse(vm.isLoading)
    }

    @Test
    fun changingProvinceWhileOpenLoadsTheNewOne() = test {
        val vm = viewModel()
        runCurrent()
        vm.onOpen()
        runCurrent()

        val answer = CompletableDeferred<ApiResult<TodayDto>>()
        repository.handler = { answer.await() }
        vm.pickProvince("17")
        runCurrent()
        assertNull(vm.data)
        assertTrue(vm.isLoading)

        answer.complete(ApiResult.Success(dto("siem-reap")))
        runCurrent()
        assertEquals("siem-reap", vm.data?.data?.updatedAt)
        assertEquals(listOf<String?>("12", "17"), repository.asked)
    }

    @Test
    fun changingProvinceWhileClosedShowsItsCopyAndLoadsOnTheNextOpen() = test {
        cache.saved["12"] = stale("pp")
        cache.saved["17"] = stale("sr-cached")
        val vm = viewModel()
        runCurrent()

        vm.pickProvince("17")
        runCurrent()
        assertEquals("sr-cached", vm.data?.data?.updatedAt)
        assertTrue(repository.asked.isEmpty())

        vm.onOpen()
        runCurrent()
        assertEquals(listOf<String?>("17"), repository.asked)
        assertEquals("server-17", vm.data?.data?.updatedAt)
    }

    @Test
    fun aLateAnswerForTheOldProvinceIsIgnored() = test {
        val answers = mapOf("12" to CompletableDeferred<ApiResult<TodayDto>>(), "17" to CompletableDeferred())
        repository.handler = { answers.getValue(it!!).await() }
        val vm = viewModel()
        runCurrent()
        vm.onOpen()
        runCurrent()

        vm.pickProvince("17")
        runCurrent()
        answers.getValue("17").complete(ApiResult.Success(dto("new")))
        runCurrent()
        answers.getValue("12").complete(ApiResult.Success(dto("old")))
        runCurrent()

        assertEquals("new", vm.data?.data?.updatedAt)
        assertNull(cache.saved["12"])
    }

    @Test
    fun theIntroChoiceIsSaved() = test {
        val vm = viewModel()
        runCurrent()
        vm.choose(IntroChoice.NOT_NOW)
        runCurrent()
        assertFalse(preferences.settings.value.enabled)
        assertTrue(preferences.settings.value.introSeen)
        assertEquals(preferences.settings.value, vm.settings)
    }

    @Test
    fun aFoundLocationSetsTheProvinceAndFollowsIt() = test {
        located = { SnehLocationResult.Found(13.36, 103.86) }
        val vm = viewModel()
        runCurrent()
        var found: Boolean? = null
        vm.useLocation { found = it }
        runCurrent()

        assertEquals(true, found)
        assertNull(vm.locateIssue)
        assertFalse(vm.isLocating)
        assertEquals("17", preferences.settings.value.provinceCode)
        assertTrue(preferences.settings.value.autoProvince)
    }

    private fun assertLocateFails(issue: LocateIssue, source: suspend () -> SnehLocationResult) = test {
        located = source
        val vm = viewModel()
        runCurrent()
        var found: Boolean? = null
        vm.useLocation { found = it }
        advanceUntilIdle()

        assertEquals(false, found)
        assertEquals(issue, vm.locateIssue)
        assertFalse(vm.isLocating)
        assertEquals(TodaySettings(provinceCode = "12"), preferences.settings.value)
    }

    @Test
    fun locationTurnedOffChangesNothing() = assertLocateFails(LocateIssue.TURNED_OFF) { SnehLocationResult.TurnedOff }

    @Test
    fun locationNotFoundChangesNothing() = assertLocateFails(LocateIssue.NOT_FOUND) { SnehLocationResult.NotFound }

    @Test
    fun locationThatNeverAnswersIsNotFound() = assertLocateFails(LocateIssue.NOT_FOUND) { awaitCancellation() }

    @Test
    fun aPlaceOutsideCambodiaChangesNothing() =
        assertLocateFails(LocateIssue.OUTSIDE) { SnehLocationResult.Found(1.35, 103.82) }

    @Test
    fun pickingByHandStopsFollowingAndClearsTheIssue() = test {
        preferences.settings.value = TodaySettings(provinceCode = "17", autoProvince = true)
        val vm = viewModel()
        runCurrent()
        vm.onLocationDenied()
        assertEquals(LocateIssue.DENIED, vm.locateIssue)

        vm.pickProvince("2")
        runCurrent()
        assertNull(vm.locateIssue)
        assertEquals("2", preferences.settings.value.provinceCode)
        assertFalse(preferences.settings.value.autoProvince)
    }
}
