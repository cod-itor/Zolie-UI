package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.dto.BulkFollowItemDto
import com.zolie.app.core.network.dto.BulkFollowResponseDto
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.FollowResponseDto
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.OnboardingSuggestionsDto
import com.zolie.app.core.network.dto.SuggestionGroupDto
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.people.CommentsRepository
import com.zolie.app.feature.people.CommentsViewModel
import com.zolie.app.feature.people.FollowRequestsViewModel
import com.zolie.app.feature.people.FollowStore
import com.zolie.app.feature.people.OnboardingPeopleViewModel
import com.zolie.app.feature.people.PeopleMessage
import com.zolie.app.feature.people.PeopleRepository
import com.zolie.app.feature.people.captionLinks
import com.zolie.app.feature.people.compactCount
import com.zolie.app.feature.people.mergePinned
import com.zolie.app.feature.people.uniqueGroups
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val fake = FakeApi()
    private val deltas = mutableListOf<Int>()
    private val repository = PeopleRepository(
        fake.api<ProfilesApi>(), fake.api<ExploreApi>(), fake.api<ReportsApi>(), testJson
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.followStore() = FollowStore(backgroundScope, repository) { deltas += it }

    @Test
    fun followShowsAtOnceAndCountsIt() = runTest(dispatcher) {
        fake.on("follow") { FollowResponseDto(FollowStatusValues.FOLLOWING) }
        val store = followStore()

        store.toggle("u1", null) {}
        assertEquals(FollowStatusValues.FOLLOWING, store.status("u1", null))
        runCurrent()

        assertEquals(listOf(1), deltas)
    }

    @Test
    fun followingAPrivateAccountIsARequest() = runTest(dispatcher) {
        fake.on("follow") { FollowResponseDto(FollowStatusValues.REQUESTED) }
        val store = followStore()
        var requested = false

        store.toggle("u1", null, isPrivate = true, onRequested = { requested = true }) {}
        assertEquals(FollowStatusValues.REQUESTED, store.status("u1", null))
        runCurrent()

        assertTrue(requested)
        assertTrue(deltas.isEmpty())
    }

    @Test
    fun failedUnfollowIsRolledBack() = runTest(dispatcher) {
        fake.on("unfollow") { throw IOException("offline") }
        val store = followStore()
        var failures = 0

        store.toggle("u1", FollowStatusValues.FOLLOWING) { failures++ }
        assertEquals(FollowStatusValues.NONE, store.status("u1", FollowStatusValues.FOLLOWING))
        runCurrent()

        assertEquals(FollowStatusValues.FOLLOWING, store.status("u1", null))
        assertEquals(1, failures)
        assertTrue(deltas.isEmpty())
    }

    @Test
    fun followManyRemembersEachStatusAndTheNewCount() = runTest(dispatcher) {
        fake.on("followMany") {
            BulkFollowResponseDto(
                results = listOf(
                    BulkFollowItemDto("u1", FollowStatusValues.FOLLOWING),
                    BulkFollowItemDto("u2", FollowStatusValues.REQUESTED)
                ),
                following = 1, requested = 1
            )
        }
        val store = followStore()

        assertTrue(store.followMany(listOf("u1", "u2")) is ApiResult.Success)

        assertEquals(FollowStatusValues.FOLLOWING, store.status("u1", null))
        assertEquals(FollowStatusValues.REQUESTED, store.status("u2", null))
        assertEquals(listOf(1), deltas)
    }

    private fun comment(id: String) =
        CommentDto(id = id, author = testUser("u1"), text = "Comment $id", createdAt = "2026-12-01T00:00:00Z")

    private fun TestScope.comments(): CommentsViewModel {
        fake.on("listCommentsPage") { testPage(comment("c1"), comment("c2"), comment("c3")) }
        val vm = CommentsViewModel(
            CommentsRepository("p1", false, fake.api<PostsApi>(), fake.api<ReelsApi>(), testJson)
        ) { deltas += it }
        runCurrent()
        return vm
    }

    @Test
    fun sentCommentAppearsFirstAndIsCounted() = runTest(dispatcher) {
        fake.on("addComment") { comment("new") }
        val vm = comments()
        vm.draft = "  Hello  "

        vm.send()
        runCurrent()

        assertEquals(listOf("new", "c1", "c2", "c3"), vm.comments.items.map { it.id })
        assertEquals("", vm.draft)
        assertEquals(listOf(1), deltas)
    }

    @Test
    fun failedDeletePutsTheCommentBackInPlace() = runTest(dispatcher) {
        fake.on("deleteComment") { throw IOException("offline") }
        val vm = comments()

        vm.delete(vm.comments.items[1])
        assertEquals(listOf("c1", "c3"), vm.comments.items.map { it.id })
        runCurrent()

        assertEquals(listOf("c1", "c2", "c3"), vm.comments.items.map { it.id })
        assertEquals(listOf(-1, 1), deltas)
        assertNotNull(vm.error)
    }

    @Test
    fun failedCommentLikeIsRolledBack() = runTest(dispatcher) {
        fake.on("likeComment") { throw IOException("offline") }
        val vm = comments()

        vm.toggleLike(vm.comments.items[0])
        assertEquals(1, vm.comments.items[0].likeCount)
        runCurrent()

        assertEquals(comment("c1"), vm.comments.items[0])
        assertNotNull(vm.error)
    }

    private fun TestScope.requests(onAccepted: () -> Unit = {}): FollowRequestsViewModel {
        fake.on("listFollowRequests") { testPage(testUser("u1"), testUser("u2"), testUser("u3")) }
        val vm = FollowRequestsViewModel(repository, followStore(), emptyFlow<RealtimeEvent>(), onAccepted)
        runCurrent()
        return vm
    }

    @Test
    fun acceptedRequestLeavesTheList() = runTest(dispatcher) {
        fake.on("acceptFollowRequest") { Response.success(Unit) }
        var accepted = 0
        val vm = requests { accepted++ }

        vm.answer(vm.requests.items[1], accept = true)
        runCurrent()

        assertEquals(listOf("u1", "u3"), vm.requests.items.map { it.id })
        assertEquals(1, accepted)
    }

    @Test
    fun failedAcceptAndDeclinePutTheRequestBack() = runTest(dispatcher) {
        fake.on("acceptFollowRequest") { testErrorResponse<Unit>(500, "INTERNAL_ERROR", "boom") }
        fake.on("declineFollowRequest") { throw IOException("offline") }
        var accepted = 0
        val vm = requests { accepted++ }
        val messages = messagesOf(vm)

        for (accept in listOf(true, false)) {
            vm.answer(vm.requests.items[1], accept)
            runCurrent()
            assertEquals(listOf("u1", "u2", "u3"), vm.requests.items.map { it.id })
        }

        assertEquals(0, accepted)
        assertEquals(2, messages.filterIsInstance<PeopleMessage.Error>().size)
    }

    private fun group(vararg ids: String) =
        SuggestionGroupDto(title = ids.joinToString(), items = ids.map { SuggestionItemDto(testUser(it)) })

    private fun TestScope.onboarding(): OnboardingPeopleViewModel =
        OnboardingPeopleViewModel(repository).also { runCurrent() }

    @Test
    fun onboardingWithNobodyToSuggestFinishesAtOnce() = runTest(dispatcher) {
        fake.on("onboardingSuggestions") { OnboardingSuggestionsDto() }
        assertEquals(0, onboarding().finishedWith)
    }

    @Test
    fun onboardingWithFailedSuggestionsFinishesAtOnce() = runTest(dispatcher) {
        fake.on("onboardingSuggestions") { throw IOException("offline") }
        assertEquals(0, onboarding().finishedWith)
    }

    @Test
    fun onboardingFollowReportsHowManyAreFollowed() = runTest(dispatcher) {
        fake.on("onboardingSuggestions") { OnboardingSuggestionsDto(listOf(group("u1", "u2"))) }
        fake.on("followMany") { BulkFollowResponseDto(following = 2) }
        val vm = onboarding()
        assertNull(vm.finishedWith)

        vm.toggleAll()
        vm.follow()
        runCurrent()

        assertEquals(2, vm.finishedWith)
    }

    @Test
    fun onboardingFollowFailureStaysOnTheStep() = runTest(dispatcher) {
        fake.on("onboardingSuggestions") { OnboardingSuggestionsDto(listOf(group("u1"))) }
        fake.on("followMany") { throw IOException("offline") }
        val vm = onboarding()

        vm.toggle("u1")
        vm.follow()
        runCurrent()

        assertNull(vm.finishedWith)
        assertNotNull(vm.error)
        assertEquals(setOf("u1"), vm.selected)
    }

    @Test
    fun suggestedPeopleAppearInOneGroupOnly() {
        val groups = uniqueGroups(listOf(group("u1", "u2"), group("u2"), group("u1", "u3")))

        assertEquals(listOf(listOf("u1", "u2"), listOf("u3")), groups.map { group -> group.items.map { it.user.id } })
    }

    @Test
    fun pinnedPostsComeFirstWithoutRepeating() {
        val merged = mergePinned(listOf(testPost("b")), listOf(testPost("a"), testPost("b"), testPost("c")))

        assertEquals(listOf("b", "a", "c"), merged.map { it.id })
        assertEquals(listOf(true, false, false), merged.map { it.isPinned })
    }

    @Test
    fun captionLinksFindTagsAndPeopleButNotEmailAddresses() {
        val links = captionLinks("Hi @sreypich.k. #ភ្នំពេញ mail a@b.com #food!").map { it.value }

        assertEquals(listOf("@sreypich.k", "#ភ្នំពេញ", "#food"), links)
    }

    @Test
    fun largeCountsAreShortened() {
        val shown = listOf(-1L, 950L, 1_000L, 1_250L, 34_567L, 1_500_000L).map(::compactCount)

        assertEquals(listOf("0", "950", "1K", "1.2K", "34K", "1.5M"), shown)
    }
}
