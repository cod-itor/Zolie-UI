package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.InsightsApi
import com.zolie.app.core.network.dto.AudiencePlaceDto
import com.zolie.app.core.network.dto.DailyInsightDto
import com.zolie.app.core.network.dto.InsightsDto
import com.zolie.app.core.network.dto.TopPostDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.insights.InsightMetric
import com.zolie.app.feature.insights.InsightsRules
import com.zolie.app.feature.insights.InsightsViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeInsightsApi : InsightsApi by unimplemented() {
    val requested = mutableListOf<Int?>()
    var handler: suspend (Int?) -> InsightsDto = { InsightsDto(days = it ?: 7, accountsReached = 10) }

    override suspend fun mine(days: Int?): InsightsDto {
        requested += days
        return handler(days)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModelTest : MainDispatcherTest() {
    private val api = FakeInsightsApi()

    private fun viewModel() = InsightsViewModel(api, NetworkClient.createJson())

    @Test
    fun initialLoadUsesSevenDaysAndShowsContent() = test {
        val vm = viewModel()
        assertTrue(vm.state is UiState.Loading)
        runCurrent()

        assertEquals(listOf<Int?>(7), api.requested)
        assertEquals(7, vm.days)
        assertEquals(10L, ((vm.state as UiState.Content).data).accountsReached)
    }

    @Test
    fun selectingAnotherPeriodReloadsWithThatPeriod() = test {
        val vm = viewModel()
        runCurrent()

        vm.select(14)
        runCurrent()

        assertEquals(listOf<Int?>(7, 14), api.requested)
        assertEquals(14, vm.days)
        assertEquals(14, (vm.state as UiState.Content).data.days)
    }

    @Test
    fun selectingTheSamePeriodDoesNothing() = test {
        val vm = viewModel()
        runCurrent()

        vm.select(7)
        runCurrent()

        assertEquals(listOf<Int?>(7), api.requested)
    }

    @Test
    fun allZeroInsightsShowEmpty() = test {
        api.handler = { InsightsDto(days = 7, daily = listOf(DailyInsightDto("2026-12-20"))) }
        val vm = viewModel()
        runCurrent()

        assertTrue(vm.state is UiState.Empty)
    }

    @Test
    fun failureShowsError() = test {
        api.handler = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()

        assertTrue(vm.state is UiState.Error)
        assertFalse(vm.refreshing)
    }

    @Test
    fun reloadingKeepsContentAndFlagsRefreshing() = test {
        val vm = viewModel()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        api.handler = { gate.await(); InsightsDto(days = it ?: 7, accountsReached = 99) }

        vm.select(28)
        runCurrent()

        assertTrue(vm.refreshing)
        assertEquals(10L, (vm.state as UiState.Content).data.accountsReached)

        gate.complete(Unit)
        runCurrent()

        assertFalse(vm.refreshing)
        assertEquals(99L, (vm.state as UiState.Content).data.accountsReached)
    }

    @Test
    fun aFailedReloadReplacesContentWithError() = test {
        val vm = viewModel()
        runCurrent()
        api.handler = { throw IOException("offline") }

        vm.select(90)
        runCurrent()

        assertTrue(vm.state is UiState.Error)
        assertFalse(vm.refreshing)
    }

    @Test
    fun anOlderResponseNeverOverwritesANewerSelection() = test {
        val slow = CompletableDeferred<Unit>()
        api.handler = { days -> if (days == 7) slow.await(); InsightsDto(days = days ?: 7, accountsReached = days?.toLong() ?: 0) }
        val vm = viewModel()
        runCurrent()

        vm.select(14)
        runCurrent()
        slow.complete(Unit)
        runCurrent()

        assertEquals(14, (vm.state as UiState.Content).data.days)
    }
}

class InsightsRulesTest {
    private fun day(date: String, reach: Long = 0, visits: Long = 0, followers: Long = 0) =
        DailyInsightDto(date, reach, visits, followers)

    @Test
    fun emptyOnlyWhenEverythingIsZero() {
        assertTrue(InsightsRules.isEmpty(InsightsDto(daily = listOf(day("2026-12-20")))))
        assertTrue(InsightsRules.isEmpty(InsightsDto(audience = listOf(AudiencePlaceDto("Phnom Penh", 5)))))
    }

    @Test
    fun anyTotalDailyValueOrTopPostMakesItNonEmpty() {
        assertFalse(InsightsRules.isEmpty(InsightsDto(accountsReached = 1)))
        assertFalse(InsightsRules.isEmpty(InsightsDto(profileVisits = 1)))
        assertFalse(InsightsRules.isEmpty(InsightsDto(newFollowers = 1)))
        assertFalse(InsightsRules.isEmpty(InsightsDto(topPosts = listOf(TopPostDto("p1")))))
        assertFalse(InsightsRules.isEmpty(InsightsDto(daily = listOf(day("2026-12-20", visits = 3)))))
    }

    @Test
    fun seriesIsSortedByDateForEachMetric() {
        val daily = listOf(
            day("2026-12-22", reach = 3, visits = 30, followers = 300),
            day("2026-12-20", reach = 1, visits = 10, followers = 100),
            day("2026-12-21", reach = 2, visits = 20, followers = 200)
        )
        assertEquals(listOf(1L, 2L, 3L), InsightsRules.series(daily, InsightMetric.REACH))
        assertEquals(listOf(10L, 20L, 30L), InsightsRules.series(daily, InsightMetric.VISITS))
        assertEquals(listOf(100L, 200L, 300L), InsightsRules.series(daily, InsightMetric.FOLLOWERS))
        assertEquals(emptyList<Long>(), InsightsRules.series(emptyList(), InsightMetric.REACH))
    }

    @Test
    fun audienceShareIsAFractionClampedToZeroAndOne() {
        assertEquals(0.25f, InsightsRules.audienceShare(5, 20), 0.0001f)
        assertEquals(0f, InsightsRules.audienceShare(5, 0), 0f)
        assertEquals(0f, InsightsRules.audienceShare(5, -3), 0f)
        assertEquals(1f, InsightsRules.audienceShare(50, 20), 0f)
        assertEquals(0f, InsightsRules.audienceShare(0, 20), 0f)
    }
}
