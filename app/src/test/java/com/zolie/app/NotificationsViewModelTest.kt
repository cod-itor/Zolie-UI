package com.zolie.app

import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.FollowResponseDto
import com.zolie.app.core.network.dto.MuteDto
import com.zolie.app.core.network.dto.MuteRequestDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.realtime.RealtimeConnectionState
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.notifications.FollowRequestState
import com.zolie.app.feature.notifications.NotificationsRepository
import com.zolie.app.feature.notifications.NotificationsViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = FakeNotificationsApi()
    private val profiles = FollowRequestsApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val connection = MutableStateFlow(RealtimeConnectionState.CONNECTED)
    private var readChanges = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(settle: Boolean = true): NotificationsViewModel {
        val vm = NotificationsViewModel(
            repository = NotificationsRepository(api, profiles, NetworkClient.createJson()),
            events = events,
            connection = connection,
            onReadChanged = { readChanges++ }
        )
        if (settle) runCurrent()
        return vm
    }

    private val NotificationsViewModel.ids get() = pager.items.map { it.id }
    private val NotificationsViewModel.unreadIds get() = pager.items.filter { !it.read }.map { it.id }

    private fun at(id: String, hour: Int, read: Boolean = false, type: String = "mention") =
        notification(id, type = type, read = read, createdAt = "2026-12-24T%02d:00:00Z".format(hour))

    private fun request(id: String, userId: String, hour: Int = 10) = notification(
        id, type = "follow_request", actors = listOf(notificationUser(userId)), targetType = "user",
        targetId = userId, createdAt = "2026-12-24T%02d:00:00Z".format(hour)
    )

    @Test
    fun loadsGroupedPagesAndPagesOn() = runTest(dispatcher) {
        api.enqueue(at("a", 12), at("b", 11), next = "c1")
        api.enqueue(at("b", 11), at("c", 10))
        val vm = viewModel(settle = false)
        assertEquals(UiState.Loading, vm.pager.state)
        runCurrent()
        assertEquals(listOf("a", "b"), vm.ids)
        vm.pager.loadMore()
        runCurrent()
        assertEquals(listOf("a", "b", "c"), vm.ids)
        assertTrue(vm.pager.endReached)
        assertEquals(listOf(null, "c1"), api.cursors)
        assertEquals(listOf<Boolean?>(true, true), api.groupedFlags)
    }

    @Test
    fun emptyAndFailedLoadsLookDifferent() = runTest(dispatcher) {
        api.enqueue()
        assertEquals(UiState.Empty, viewModel().pager.state)
        api.enqueueFailure(IOException("offline"))
        val failed = viewModel()
        assertTrue((failed.pager.state as UiState.Error).isOffline)
        api.enqueue(at("a", 12))
        failed.refresh()
        runCurrent()
        assertEquals(listOf("a"), failed.ids)
    }

    @Test
    fun openingMarksThatItemAndOlderOnesRead() = runTest(dispatcher) {
        api.enqueue(at("a", 12), at("b", 11), at("c", 10))
        val vm = viewModel()
        val route = vm.open(vm.pager.items[1])
        assertEquals(ZolieRoute.PostDetail("target-b"), route)
        assertEquals(listOf("a"), vm.unreadIds)
        runCurrent()
        assertEquals(listOf<String?>("b"), api.readRequests)
        assertEquals(1, readChanges)
        vm.open(vm.pager.items[1])
        runCurrent()
        assertEquals(1, api.readRequests.size)
    }

    @Test
    fun failedMarkReadRollsBackAndShowsTheError() = runTest(dispatcher) {
        api.enqueue(at("a", 12), at("b", 11), at("c", 10, read = true))
        api.markReadHandler = { testErrorResponse(500, "INTERNAL_ERROR", "boom") }
        val vm = viewModel()
        vm.open(vm.pager.items[0])
        assertTrue(vm.unreadIds.isEmpty())
        runCurrent()
        assertEquals(listOf("a", "b"), vm.unreadIds)
        assertNotNull(vm.actionError)
        assertEquals(0, readChanges)
        vm.consumeActionError()
        assertNull(vm.actionError)
    }

    @Test
    fun markAllReadUsesTheNewestItem() = runTest(dispatcher) {
        api.enqueue(at("a", 12), at("b", 11))
        val vm = viewModel()
        assertTrue(vm.hasUnread)
        vm.markAllRead()
        assertFalse(vm.hasUnread)
        runCurrent()
        assertEquals(listOf<String?>("a"), api.readRequests)
        vm.markAllRead()
        runCurrent()
        assertEquals(1, api.readRequests.size)
    }

    @Test
    fun olderFailureDoesNotUndoANewerSuccess() = runTest(dispatcher) {
        api.enqueue(at("a", 12), at("b", 11))
        val slow = CompletableDeferred<Response<Unit>>()
        api.markReadHandler = { upToId -> if (upToId == "b") slow.await() else Response.success(Unit) }
        val vm = viewModel()
        vm.open(vm.pager.items[1])
        runCurrent()
        vm.markAllRead()
        runCurrent()
        slow.complete(testErrorResponse(500, "INTERNAL_ERROR", "boom"))
        runCurrent()
        assertTrue(vm.unreadIds.isEmpty())
    }

    @Test
    fun staleRefreshKeepsConfirmedReads() = runTest(dispatcher) {
        api.enqueue(at("a", 12))
        val vm = viewModel()
        vm.markAllRead()
        runCurrent()
        api.enqueue(at("n", 13), at("a", 12))
        vm.refresh()
        runCurrent()
        assertEquals(listOf("n"), vm.unreadIds)
    }

    @Test
    fun liveItemsArePrependedWithoutDuplicates() = runTest(dispatcher) {
        api.enqueue(at("a", 12))
        val vm = viewModel()
        repeat(2) { events.tryEmit(RealtimeEvent.Notification(at("live", 13), 2)) }
        runCurrent()
        assertEquals(listOf("live", "a"), vm.ids)
    }

    @Test
    fun liveItemFillsAnEmptyScreen() = runTest(dispatcher) {
        api.enqueue()
        val vm = viewModel()
        events.tryEmit(RealtimeEvent.Notification(at("live", 13), 1))
        runCurrent()
        assertEquals(listOf("live"), vm.ids)
        assertTrue(vm.pager.state is UiState.Content)
    }

    @Test
    fun liveItemDuringTheFirstLoadIsKept() = runTest(dispatcher) {
        val gate = CompletableDeferred<CursorPageDto<NotificationDto>>()
        api.pages.addLast { gate.await() }
        val vm = viewModel()
        events.tryEmit(RealtimeEvent.Notification(at("live", 13), 1))
        runCurrent()
        assertEquals(UiState.Loading, vm.pager.state)
        gate.complete(CursorPageDto(items = listOf(at("a", 12))))
        runCurrent()
        assertEquals(listOf("live", "a"), vm.ids)
    }

    @Test
    fun reconnectReloadsTheFirstPageOnly() = runTest(dispatcher) {
        api.enqueue(at("a", 12), next = "c1")
        api.enqueue(at("b", 13), at("a", 12), next = "c1")
        val vm = viewModel()
        assertEquals(1, api.cursors.size)
        connection.value = RealtimeConnectionState.DISCONNECTED
        runCurrent()
        connection.value = RealtimeConnectionState.CONNECTED
        runCurrent()
        assertEquals(listOf("b", "a"), vm.ids)
        api.enqueue(at("z", 9))
        vm.pager.loadMore()
        runCurrent()
        connection.value = RealtimeConnectionState.DISCONNECTED
        runCurrent()
        connection.value = RealtimeConnectionState.CONNECTED
        runCurrent()
        assertEquals(3, api.cursors.size)
        assertEquals(listOf("b", "a", "z"), vm.ids)
    }

    @Test
    fun onlyStillPendingRequestsCanBeAnswered() = runTest(dispatcher) {
        profiles.pending = listOf("u1")
        api.enqueue(request("r1", "u1", 12), request("r2", "u2", 11), request("old", "u1", 9), at("a", 8))
        val vm = viewModel()
        assertEquals(
            listOf(FollowRequestState.PENDING, null, null, null),
            vm.pager.items.map(vm::followRequestState)
        )
        vm.respondToFollowRequest("u2", accept = true)
        vm.respondToFollowRequest("u1", accept = true)
        assertEquals(FollowRequestState.ACCEPTED, vm.followRequests["u1"])
        vm.respondToFollowRequest("u1", accept = false)
        runCurrent()
        assertEquals(listOf("accept u1"), profiles.calls)
    }

    @Test
    fun failedAnswerBringsTheButtonsBackUnlessTheRequestIsGone() = runTest(dispatcher) {
        profiles.pending = listOf("u1")
        api.enqueue(request("r1", "u1"))
        val vm = viewModel()
        profiles.answer = { testErrorResponse(500, "INTERNAL_ERROR", "boom") }
        vm.respondToFollowRequest("u1", accept = false)
        assertEquals(FollowRequestState.DECLINED, vm.followRequests["u1"])
        runCurrent()
        assertEquals(FollowRequestState.PENDING, vm.followRequests["u1"])
        assertNotNull(vm.actionError)
        profiles.answer = { testErrorResponse(404, "NOT_FOUND", "gone") }
        vm.respondToFollowRequest("u1", accept = false)
        runCurrent()
        assertNull(vm.followRequests["u1"])
    }

    @Test
    fun liveFollowRequestCanBeAnsweredAtOnce() = runTest(dispatcher) {
        api.enqueue(at("a", 9))
        val vm = viewModel()
        events.tryEmit(RealtimeEvent.Notification(request("r1", "u9"), 1))
        runCurrent()
        assertEquals(FollowRequestState.PENDING, vm.followRequestState(vm.pager.items.first()))
        assertEquals(0, profiles.listCalls)
    }

    @Test
    fun failedRequestLookupIsShown() = runTest(dispatcher) {
        profiles.listFailure = IOException("offline")
        api.enqueue(request("r1", "u1"))
        val vm = viewModel()
        assertNotNull(vm.actionError)
        assertNull(vm.followRequestState(vm.pager.items.first()))
    }
}

private class FollowRequestsApi : ProfilesApi {
    var pending: List<String> = emptyList()
    var listFailure: Throwable? = null
    var listCalls = 0
    var answer: suspend () -> Response<Unit> = { Response.success(Unit) }
    val calls = mutableListOf<String>()

    override suspend fun listFollowRequests(cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> {
        listCalls++
        listFailure?.let { throw it }
        return CursorPageDto(items = pending.map { notificationUser(it) })
    }

    override suspend fun acceptFollowRequest(userId: String): Response<Unit> {
        calls += "accept $userId"
        return answer()
    }

    override suspend fun declineFollowRequest(userId: String): Response<Unit> {
        calls += "decline $userId"
        return answer()
    }

    override suspend fun getProfile(username: String): ProfileDto = unused()
    override suspend fun listFollowers(userId: String, cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> = unused()
    override suspend fun listFollowing(userId: String, cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> = unused()
    override suspend fun follow(userId: String): FollowResponseDto = unused()
    override suspend fun unfollow(userId: String): FollowResponseDto = unused()
    override suspend fun removeFollower(userId: String): Response<Unit> = unused()
    override suspend fun block(userId: String): Response<Unit> = unused()
    override suspend fun unblock(userId: String): Response<Unit> = unused()
    override suspend fun listBlocked(cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> = unused()
    override suspend fun mute(userId: String, body: MuteRequestDto): MuteDto = unused()
    override suspend fun unmute(userId: String): Response<Unit> = unused()
    override suspend fun listMuted(cursor: String?, limit: Int?): CursorPageDto<MuteDto> = unused()
    override suspend fun restrict(userId: String): Response<Unit> = unused()
    override suspend fun unrestrict(userId: String): Response<Unit> = unused()
    override suspend fun listRestricted(cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> = unused()
    override suspend fun listCloseFriends(cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> = unused()
    override suspend fun addCloseFriend(userId: String): Response<Unit> = unused()
    override suspend fun removeCloseFriend(userId: String): Response<Unit> = unused()

    private fun unused(): Nothing = error("Not configured")
}
