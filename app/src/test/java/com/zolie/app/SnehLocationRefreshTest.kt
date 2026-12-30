package com.zolie.app

import com.zolie.app.core.network.dto.DiscoveryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.sneh.SnehLocationRefresher
import com.zolie.app.feature.sneh.SnehLocationResult
import com.zolie.app.feature.sneh.SnehViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
class SnehLocationRefreshTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = FakeDatingApi().apply { discoveryHandler = { DiscoveryDto(items = listOf(snehCard("a")), picksLeft = 5) } }
    private var clock = 1_000_000L
    private var permitted = true
    private var located: SnehLocationResult = SnehLocationResult.Found(11.5564, 104.9282)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val refresher get() = SnehLocationRefresher(snehRepository(api), { located }) { permitted }

    private fun TestScope.loaded(): SnehViewModel {
        val vm = SnehViewModel(snehRepository(api), MutableSharedFlow<RealtimeEvent>(), refresher) { clock }
        vm.loadDeck()
        runCurrent()
        return vm
    }

    @Test
    fun openingTheDeckSavesTheCurrentLocationRoundedFirst() = runTest(dispatcher) {
        loaded()
        assertEquals(1, api.savedLocations.size)
        assertEquals(11.56, api.savedLocations.single().lat, 0.0001)
        assertEquals(104.93, api.savedLocations.single().lng, 0.0001)
        assertEquals(1, api.count("discovery"))
    }

    @Test
    fun locationIsRefreshedAtMostEveryThirtyMinutesUnlessAsked() = runTest(dispatcher) {
        val vm = loaded()
        clock += 10 * 60_000L
        vm.loadDeck(); runCurrent()
        assertEquals(1, api.savedLocations.size)
        vm.loadDeck(refreshLocation = true); runCurrent()
        assertEquals(2, api.savedLocations.size)
        clock += 31 * 60_000L
        vm.loadDeck(); runCurrent()
        assertEquals(3, api.savedLocations.size)
    }

    @Test
    fun withoutPermissionOrAFixNothingIsSavedAndTheDeckStillLoads() = runTest(dispatcher) {
        permitted = false
        loaded()
        assertEquals(0, api.savedLocations.size)
        permitted = true
        located = SnehLocationResult.NotFound
        loaded()
        assertEquals(0, api.savedLocations.size)
        assertEquals(2, api.count("discovery"))
    }

    @Test
    fun anEmptyDeckIsLoadedAgainOnceTheNewLocationIsSaved() = runTest(dispatcher) {
        api.discoveryHandler = { DiscoveryDto(reason = "no_matches_in_range", picksLeft = 5) }
        loaded()
        assertEquals(1, api.savedLocations.size)
        assertEquals(2, api.count("discovery"))
    }

    @Test
    fun dailyPicksFollowTheServerWhenItAllowsMoreThanFive() = runTest(dispatcher) {
        api.discoveryHandler = { DiscoveryDto(items = listOf(snehCard("a")), picksLeft = 25) }
        val vm = loaded()
        assertEquals(25, vm.dailyPicks)
        api.discoveryHandler = { DiscoveryDto(items = listOf(snehCard("b")), picksLeft = 20) }
        vm.loadDeck(); runCurrent()
        assertEquals(25, vm.dailyPicks)
    }

    @Test
    fun refresherReportsWhetherItSaved() = runTest(dispatcher) {
        assertEquals(true, refresher.refresh())
        located = SnehLocationResult.TurnedOff
        assertFalse(refresher.refresh())
    }
}
