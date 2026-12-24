package com.zolie.app

import com.zolie.app.core.network.api.AccountExtrasApi
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.NotificationsApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.dto.DataExportDto
import com.zolie.app.core.network.dto.DataExportStatusValues
import com.zolie.app.core.network.dto.HiddenWordsDto
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.network.dto.UpdateNotificationPreferencesRequestDto
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.people.PeopleMessage
import com.zolie.app.feature.people.PeopleRepository
import com.zolie.app.feature.settings.CloseFriendsViewModel
import com.zolie.app.feature.settings.DataExportViewModel
import com.zolie.app.feature.settings.HiddenWordsViewModel
import com.zolie.app.feature.settings.NotificationPreferencesViewModel
import com.zolie.app.feature.settings.NotificationTopic
import com.zolie.app.feature.settings.PeopleListKind
import com.zolie.app.feature.settings.SafetyListViewModel
import com.zolie.app.feature.settings.SafetyRepository
import com.zolie.app.feature.settings.addHiddenWords
import com.zolie.app.feature.settings.isoInstant
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val fake = FakeApi()
    private val now = 1_798_100_000_000L
    private val safety = SafetyRepository(fake.api<AccountExtrasApi>(), fake.api<NotificationsApi>(), testJson)
    private val people = PeopleRepository(
        fake.api<ProfilesApi>(), fake.api<ExploreApi>(), fake.api<ReportsApi>(), testJson
    )
    private val preferences = NotificationPreferencesDto(
        follows = true, likes = true, comments = true, mentions = true,
        matches = true, messages = true, storyInteractions = true, events = true
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun hiddenWordsAreSplitAndKeptWithinTheLimits() {
        assertEquals(listOf("spam", "bad word", "ugly"), addHiddenWords(listOf("spam"), " SPAM, bad word\nugly,, "))
        assertEquals(50, addHiddenWords(emptyList(), "a".repeat(80)).single().length)
        assertEquals(100, addHiddenWords(List(100) { "w$it" }, "more").size)
    }

    @Test
    fun failedHiddenWordSaveRestoresTheListAndTheDraft() = runTest(dispatcher) {
        fake.on("getHiddenWords") { HiddenWordsDto(listOf("spam")) }
        fake.on("setHiddenWords") { throw IOException("offline") }
        val vm = HiddenWordsViewModel(safety)
        val messages = messagesOf(vm)
        runCurrent()
        vm.draft = "ugly"

        vm.add()
        assertEquals(listOf("spam", "ugly"), vm.state.dataOrNull()?.words)
        assertEquals("", vm.draft)
        runCurrent()

        assertEquals(listOf("spam"), vm.state.dataOrNull()?.words)
        assertEquals("ugly", vm.draft)
        assertTrue(messages.single() is PeopleMessage.Error)
    }

    private fun sentChanges() =
        fake.callsTo("updatePreferences").map { it.args[0] as UpdateNotificationPreferencesRequestDto }

    @Test
    fun onlyTheChangedNotificationFieldIsSent() = runTest(dispatcher) {
        fake.on("getPreferences") { preferences }
        fake.on("updatePreferences") { preferences.copy(likes = false) }
        val vm = NotificationPreferencesViewModel(safety) { now }
        runCurrent()

        vm.set(NotificationTopic.LIKES, false)
        runCurrent()

        assertEquals(listOf(UpdateNotificationPreferencesRequestDto(likes = false)), sentChanges())
        assertEquals(false, vm.state.dataOrNull()?.likes)
    }

    @Test
    fun failedNotificationChangeIsRolledBack() = runTest(dispatcher) {
        fake.on("getPreferences") { preferences }
        fake.on("updatePreferences") { throw IOException("offline") }
        val vm = NotificationPreferencesViewModel(safety) { now }
        runCurrent()

        vm.set(NotificationTopic.EVENTS, false)
        assertEquals(false, vm.state.dataOrNull()?.events)
        runCurrent()

        assertEquals(preferences, vm.state.dataOrNull())
    }

    @Test
    fun resumingSendsADateThatHasPassed() = runTest(dispatcher) {
        fake.on("getPreferences") { preferences.copy(pausedUntil = isoInstant(now + 3_600_000)) }
        fake.on("updatePreferences") { preferences }
        val vm = NotificationPreferencesViewModel(safety) { now }
        runCurrent()
        assertTrue(vm.isPaused(vm.state.dataOrNull()!!))

        vm.resume()
        assertFalse(vm.isPaused(vm.state.dataOrNull()!!))
        runCurrent()

        assertEquals(isoInstant(now - 60_000), sentChanges().single().pausedUntil)
    }

    @Test
    fun dataExportIsCheckedUntilItIsReady() = runTest(dispatcher) {
        fake.on("getDataExport") {
            val preparing = fake.callsTo("getDataExport").size < 3
            DataExportDto(status = if (preparing) DataExportStatusValues.RUNNING else DataExportStatusValues.READY)
        }
        val vm = DataExportViewModel(safety) { now }
        runCurrent()

        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(DataExportStatusValues.READY, vm.state.dataOrNull()?.status)
        assertEquals(3, fake.callsTo("getDataExport").size)
    }

    @Test
    fun aNewExportNeedsTheLastOneDoneAndTheWaitOver() = runTest(dispatcher) {
        val ready = DataExportDto(status = DataExportStatusValues.READY)
        fake.on("getDataExport") { ready }
        val vm = DataExportViewModel(safety) { now }
        runCurrent()

        assertTrue(vm.canRequest(ready))
        assertTrue(vm.canRequest(ready.copy(nextAllowedAt = isoInstant(now - 1_000))))
        assertFalse(vm.canRequest(ready.copy(nextAllowedAt = isoInstant(now + 60_000))))
        assertFalse(vm.canRequest(ready.copy(status = DataExportStatusValues.QUEUED)))
    }

    @Test
    fun failedUnblockPutsThePersonBack() = runTest(dispatcher) {
        fake.on("listBlocked") { testPage(testUser("u1"), testUser("u2"), testUser("u3")) }
        fake.on("unblock") { testErrorResponse<Unit>(500, "INTERNAL_ERROR", "boom") }
        val vm = SafetyListViewModel(PeopleListKind.BLOCKED, people)
        val messages = messagesOf(vm)
        runCurrent()

        vm.undo(vm.people.items[1])
        assertEquals(listOf("u1", "u3"), vm.people.items.map { it.user.id })
        runCurrent()

        assertEquals(listOf("u1", "u2", "u3"), vm.people.items.map { it.user.id })
        assertTrue(messages.single() is PeopleMessage.Error)
    }

    @Test
    fun closeFriendsToggleAddsAndRemovesAndRollsBack() = runTest(dispatcher) {
        fake.on("listCloseFriends") { testPage(testUser("u1")) }
        fake.on("listFollowing") { testPage(testUser("u1"), testUser("u2")) }
        fake.on("addCloseFriend") { Response.success(Unit) }
        fake.on("removeCloseFriend") { throw IOException("offline") }
        val vm = CloseFriendsViewModel("me", people)
        runCurrent()

        vm.toggle(testUser("u2"))
        runCurrent()
        assertTrue(vm.isFriend("u2"))

        vm.toggle(testUser("u1"))
        assertFalse(vm.isFriend("u1"))
        runCurrent()
        assertTrue(vm.isFriend("u1"))
    }
}
