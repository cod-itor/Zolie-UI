package com.zolie.app

import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CountDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DatingLikeDto
import com.zolie.app.core.network.dto.DiscoveryDto
import com.zolie.app.core.network.dto.EligibilityDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.sneh.SnehDeckStage
import com.zolie.app.feature.sneh.SnehGate
import com.zolie.app.feature.sneh.SnehNotice
import com.zolie.app.feature.sneh.SnehSection
import com.zolie.app.feature.sneh.SnehViewModel
import com.zolie.app.feature.sneh.apiCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SnehViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = FakeDatingApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val notices = mutableListOf<SnehNotice>()
    private var clock = 1_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.entered(): SnehViewModel {
        val vm = SnehViewModel(snehRepository(api), events) { clock }
        backgroundScope.launch { vm.notices.collect { notices += it } }
        vm.enter()
        runCurrent()
        return vm
    }

    private fun deckOf(vararg ids: String, picksLeft: Int = 5) {
        api.discoveryHandler = { DiscoveryDto(items = ids.map(::snehCard), picksLeft = picksLeft) }
    }

    private val SnehViewModel.cardIds get() = deck.dataOrNull()?.cards?.map { it.userId }
    private val SnehViewModel.picksLeft get() = deck.dataOrNull()?.picksLeft
    private val noticeIds get() = notices.filterIsInstance<SnehNotice.Text>().map { it.resId }
    private val failures get() = notices.filterIsInstance<SnehNotice.Failure>().map { it.error }

    @Test
    fun blockedAccountsNeverLoadPicks() = runTest(dispatcher) {
        val expected = mapOf(
            "under_18" to SnehGate.UNDER_18,
            "no_profile" to SnehGate.NO_PROFILE,
            "paused" to SnehGate.PAUSED,
            "off" to SnehGate.OFF,
            "something_new" to SnehGate.UNAVAILABLE
        )
        expected.forEach { (reason, gate) ->
            api.eligibilityHandler = { EligibilityDto(eligible = false, reason = reason) }
            assertEquals(gate, entered().gate.dataOrNull())
        }
        assertEquals(0, api.count("discovery"))
        assertEquals(0, api.count("count"))
    }

    @Test
    fun eligibleAccountLoadsPicksAndLikeCount() = runTest(dispatcher) {
        deckOf("a", "b", picksLeft = 4)
        api.countHandler = { CountDto(3) }
        val vm = entered()
        assertEquals(SnehGate.ACTIVE, vm.gate.dataOrNull())
        assertEquals(listOf("a", "b"), vm.cardIds)
        assertEquals(4, vm.picksLeft)
        assertEquals(3L, vm.likesCount)
    }

    @Test
    fun gateErrorCanBeRetried() = runTest(dispatcher) {
        api.eligibilityHandler = { offline() }
        val vm = entered()
        assertTrue((vm.gate as UiState.Error).isOffline)
        api.eligibilityHandler = { EligibilityDto(eligible = true) }
        vm.loadGate()
        runCurrent()
        assertEquals(SnehGate.ACTIVE, vm.gate.dataOrNull())
    }

    @Test
    fun failedLikeCountIsFlaggedInsteadOfShowingZero() = runTest(dispatcher) {
        api.countHandler = { offline() }
        val vm = entered()
        assertNull(vm.likesCount)
        assertTrue(vm.likesCountFailed)
    }

    @Test
    fun emptyDecksExplainWhy() = runTest(dispatcher) {
        val expected = mapOf(
            DiscoveryDto(reason = "location_required", picksLeft = 5) to SnehDeckStage.LOCATION_REQUIRED,
            DiscoveryDto(reason = "no_matches_in_range", picksLeft = 5) to SnehDeckStage.NO_ONE_NEARBY,
            DiscoveryDto(reason = "daily_limit_reached") to SnehDeckStage.DAILY_LIMIT,
            DiscoveryDto(picksLeft = 0) to SnehDeckStage.DAILY_LIMIT,
            DiscoveryDto(picksLeft = 2) to SnehDeckStage.NO_ONE_NEARBY
        )
        expected.forEach { (response, stage) ->
            api.discoveryHandler = { response }
            assertEquals(stage, entered().deck.dataOrNull()?.stage)
        }
    }

    @Test
    fun likingMovesToTheNextCardAndUsesOnePick() = runTest(dispatcher) {
        deckOf("a", "b", "c")
        val vm = entered()
        assertTrue(vm.decide(snehCard("a"), like = true))
        assertEquals(listOf("b", "c"), vm.cardIds)
        assertEquals(4, vm.picksLeft)
        assertFalse(vm.decide(snehCard("a"), like = true))
        runCurrent()
        assertEquals(1, api.count("like:a"))
        assertTrue(notices.isEmpty())
    }

    @Test
    fun passingUsesThePassEndpoint() = runTest(dispatcher) {
        deckOf("a", "b")
        val vm = entered()
        vm.decide(snehCard("a"), like = false)
        runCurrent()
        assertEquals(1, api.count("pass:a"))
        assertEquals(0, api.count("like:a"))
        assertEquals(listOf("b"), vm.cardIds)
    }

    @Test
    fun failedDecisionPutsTheCardBack() = runTest(dispatcher) {
        deckOf("a", "b")
        api.likeHandler = { offline() }
        val vm = entered()
        vm.decide(snehCard("a"), like = true)
        assertEquals(listOf("b"), vm.cardIds)
        runCurrent()
        assertEquals(listOf("a", "b"), vm.cardIds)
        assertEquals(5, vm.picksLeft)
        assertEquals(1, vm.deck.dataOrNull()?.restoredCount)
        assertTrue(failures.single() is AppError.Network)
    }

    @Test
    fun usedUpPicksReloadTheDeckAndSayWhy() = runTest(dispatcher) {
        deckOf("a", "b", picksLeft = 1)
        api.likeHandler = { throw testHttpError(429, "DAILY_PICKS_USED", "No picks left", retryAfter = "3600") }
        val vm = entered()
        api.discoveryHandler = { DiscoveryDto(reason = "daily_limit_reached", nextPicksAt = "2026-12-25T01:00:00Z") }
        vm.decide(snehCard("a"), like = true)
        runCurrent()
        assertEquals(SnehDeckStage.DAILY_LIMIT, vm.deck.dataOrNull()?.stage)
        assertNotNull(vm.deck.dataOrNull()?.nextPicksAtMillis)
        assertEquals("DAILY_PICKS_USED", failures.single().apiCode)
    }

    @Test
    fun peopleAlreadyDecidedOnStayOutOfTheDeck() = runTest(dispatcher) {
        deckOf("a", "b")
        api.likeHandler = { throw testHttpError(409, "ALREADY_ACTED", "Already") }
        val vm = entered()
        vm.decide(snehCard("a"), like = true)
        runCurrent()
        vm.loadDeck(showLoading = true)
        runCurrent()
        assertEquals(listOf("b"), vm.cardIds)
        assertEquals(listOf(R.string.sneh_notice_already_decided), noticeIds)
    }

    @Test
    fun losingTheProfileSendsPeopleBackToTheGate() = runTest(dispatcher) {
        deckOf("a", "b")
        api.likeHandler = { throw testHttpError(403, "DATING_PROFILE_REQUIRED", "Profile required") }
        val vm = entered()
        api.eligibilityHandler = { EligibilityDto(eligible = false, reason = "off") }
        vm.decide(snehCard("a"), like = true)
        runCurrent()
        assertEquals(SnehGate.OFF, vm.gate.dataOrNull())
    }

    @Test
    fun matchCelebratesWithTheChatAndDoesNotCostAPick() = runTest(dispatcher) {
        deckOf("a", "b")
        api.likeHandler = { DatingLikeDto(matched = true, matchId = "m1", conversationId = "chat-1") }
        val vm = entered()
        vm.decide(snehCard("a"), like = true)
        runCurrent()
        assertEquals("chat-1", vm.celebration?.conversationId)
        assertEquals("a", vm.celebration?.card?.userId)
        assertEquals(5, vm.picksLeft)
        assertEquals(1, api.count("matches"))
        vm.dismissCelebration()
        assertNull(vm.celebration)
    }

    @Test
    fun decidingOnTheLastCardLoadsMore() = runTest(dispatcher) {
        deckOf("a", picksLeft = 1)
        val vm = entered()
        api.discoveryHandler = { DiscoveryDto(reason = "daily_limit_reached") }
        vm.decide(snehCard("a"), like = false)
        assertEquals(UiState.Loading, vm.deck)
        runCurrent()
        assertEquals(SnehDeckStage.DAILY_LIMIT, vm.deck.dataOrNull()?.stage)
        assertEquals(2, api.count("discovery"))
    }

    @Test
    fun introNeedsAMessageAndIsTrimmed() = runTest(dispatcher) {
        deckOf("a", "b")
        val vm = entered()
        vm.openIntro(snehCard("a"), "answer-1")
        vm.sendIntro("   ", "answer-1")
        vm.sendIntro("x".repeat(501), "answer-1")
        runCurrent()
        assertTrue(api.intros.isEmpty())
        vm.sendIntro("  Hello  ", "answer-1")
        assertTrue(vm.isSendingIntro)
        vm.closeIntro()
        assertNotNull(vm.introTarget)
        runCurrent()
        val sent = api.intros.single()
        assertEquals(Triple("a", "Hello", "answer-1"), Triple(sent.toUserId, sent.message, sent.promptAnswerId))
        assertNull(vm.introTarget)
        assertFalse(vm.isSendingIntro)
        assertEquals(listOf("b"), vm.cardIds)
        assertEquals(listOf(R.string.sneh_notice_intro_sent), noticeIds)
    }

    @Test
    fun failedIntroStaysOpenWithTheError() = runTest(dispatcher) {
        deckOf("a", "b")
        api.introHandler = { offline() }
        val vm = entered()
        vm.openIntro(snehCard("a"))
        vm.sendIntro("Hello", null)
        runCurrent()
        assertNotNull(vm.introTarget)
        assertTrue(vm.introError is AppError.Network)
        assertEquals(listOf("a", "b"), vm.cardIds)
        vm.closeIntro()
        assertNull(vm.introError)
    }

    @Test
    fun repeatedIntroClosesAndRemovesTheCard() = runTest(dispatcher) {
        deckOf("a", "b")
        api.introHandler = { throw testHttpError(409, "INTRO_ALREADY_SENT", "Already sent") }
        val vm = entered()
        vm.openIntro(snehCard("a"))
        vm.sendIntro("Hello", null)
        runCurrent()
        assertNull(vm.introTarget)
        assertEquals(listOf("b"), vm.cardIds)
        assertEquals(listOf(R.string.sneh_notice_intro_already), noticeIds)
    }

    @Test
    fun acceptingAnIntroLikesBackAndDecliningPasses() = runTest(dispatcher) {
        api.introsHandler = { CursorPageDto(listOf(snehReceived("x", "intro"), snehReceived("y", "intro")), null) }
        api.likesHandler = { CursorPageDto(listOf(snehReceived("x", "intro"), snehReceived("z")), null) }
        api.likeHandler = { DatingLikeDto(matched = true, conversationId = "chat-x") }
        val vm = entered()
        vm.show(SnehSection.LIKES)
        runCurrent()
        vm.answer(vm.intros.items.first(), accept = true)
        assertEquals(listOf("y"), vm.intros.items.map { it.profile.userId })
        assertEquals(listOf("z"), vm.likes.items.map { it.profile.userId })
        runCurrent()
        assertEquals("chat-x", vm.celebration?.conversationId)
        vm.answer(vm.intros.items.first(), accept = false)
        runCurrent()
        assertEquals(1, api.count("like:x"))
        assertEquals(1, api.count("pass:y"))
        assertTrue(vm.intros.items.isEmpty())
    }

    @Test
    fun failedAnswerPutsTheRequestBackInPlace() = runTest(dispatcher) {
        api.introsHandler = { CursorPageDto(listOf(snehReceived("x", "intro"), snehReceived("y", "intro")), null) }
        api.passHandler = { testErrorResponse(500, "INTERNAL_ERROR", "Oops") }
        val vm = entered()
        vm.show(SnehSection.LIKES)
        runCurrent()
        vm.answer(vm.intros.items.first(), accept = false)
        runCurrent()
        assertEquals(listOf("x", "y"), vm.intros.items.map { it.profile.userId })
        assertEquals(1, failures.size)
    }

    @Test
    fun unmatchRemovesTheMatchOrRestoresIt() = runTest(dispatcher) {
        api.matchesHandler = { CursorPageDto(listOf(snehMatch("1"), snehMatch("2"), snehMatch("3")), null) }
        val vm = entered()
        vm.show(SnehSection.MATCHES)
        runCurrent()
        vm.unmatch(vm.matches.items[0])
        assertEquals(listOf("2", "3"), vm.matches.items.map { it.id })
        runCurrent()
        assertEquals(listOf(R.string.sneh_notice_unmatched), noticeIds)

        api.unmatchHandler = { offline() }
        vm.unmatch(vm.matches.items[0])
        runCurrent()
        assertEquals(listOf("2", "3"), vm.matches.items.map { it.id })
        assertTrue(failures.single() is AppError.Network)

        api.unmatchHandler = { testErrorResponse(404, "NOT_FOUND", "Gone") }
        vm.unmatch(vm.matches.items[0])
        runCurrent()
        assertEquals(listOf("3"), vm.matches.items.map { it.id })
    }

    @Test
    fun turningOnOpensThePicks() = runTest(dispatcher) {
        api.eligibilityHandler = { EligibilityDto(eligible = false, reason = "paused") }
        deckOf("a")
        val vm = entered()
        vm.turnOn()
        assertTrue(vm.isTurningOn)
        runCurrent()
        assertEquals(1, api.count("status:on"))
        assertEquals(SnehGate.ACTIVE, vm.gate.dataOrNull())
        assertEquals(listOf("a"), vm.cardIds)
        assertFalse(vm.isTurningOn)
    }

    @Test
    fun failedTurnOnKeepsTheGate() = runTest(dispatcher) {
        api.eligibilityHandler = { EligibilityDto(eligible = false, reason = "off") }
        api.statusHandler = { offline() }
        val vm = entered()
        vm.turnOn()
        runCurrent()
        assertEquals(SnehGate.OFF, vm.gate.dataOrNull())
        assertEquals(1, failures.size)
    }

    @Test
    fun comingBackRefreshesOnlyWhenOldOrChanged() = runTest(dispatcher) {
        deckOf("a")
        val vm = entered()
        vm.enter()
        runCurrent()
        assertEquals(1, api.count("eligibility"))
        clock += 60_000
        vm.enter()
        runCurrent()
        assertEquals(2, api.count("eligibility"))
        vm.onProfileChanged()
        assertEquals(2, api.count("eligibility"))
        vm.enter()
        assertEquals(UiState.Loading, vm.gate)
        runCurrent()
        assertEquals(3, api.count("eligibility"))
        assertEquals(listOf("a"), vm.cardIds)
    }

    @Test
    fun reloadAfterAProfileChangeShowsItsError() = runTest(dispatcher) {
        api.eligibilityHandler = { EligibilityDto(eligible = false, reason = "no_profile") }
        val vm = entered()
        api.eligibilityHandler = { offline() }
        vm.onProfileChanged()
        vm.enter()
        runCurrent()
        assertTrue(vm.gate is UiState.Error)
    }

    @Test
    fun realtimeEventsUpdateLikesAndMatches() = runTest(dispatcher) {
        api.matchesHandler = { CursorPageDto(listOf(snehMatch("1"), snehMatch("2")), null) }
        val vm = entered()
        events.tryEmit(RealtimeEvent.Notification(NotificationDto(id = "n1", type = "match", createdAt = "2026-12-24T03:00:00Z"), 1))
        runCurrent()
        assertEquals(listOf("1", "2"), vm.matches.items.map { it.id })
        events.tryEmit(RealtimeEvent.ConversationChanged("chat-1", "removed"))
        runCurrent()
        assertEquals(listOf("2"), vm.matches.items.map { it.id })
        events.tryEmit(RealtimeEvent.Notification(NotificationDto(id = "n2", type = "dating_intro", createdAt = "2026-12-24T03:00:00Z"), 2))
        runCurrent()
        assertEquals(2, api.count("intros"))
        assertEquals(1, api.count("matches"))
    }

    @Test
    fun aDeckLoadedDuringADecisionDoesNotBringThePersonBack() = runTest(dispatcher) {
        deckOf("a", "b")
        val vm = entered()
        val gate = CompletableDeferred<DatingLikeDto>()
        api.likeHandler = { gate.await() }
        vm.decide(snehCard("a"), like = true)
        runCurrent()
        vm.loadDeck(showLoading = false)
        runCurrent()
        assertEquals(listOf("b"), vm.cardIds)
        assertEquals(4, vm.picksLeft)
        gate.complete(DatingLikeDto())
        runCurrent()
        assertEquals(listOf("b"), vm.cardIds)
    }
}
