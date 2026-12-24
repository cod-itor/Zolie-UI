package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.DatingProfileDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.MediaItemDto
import com.zolie.app.core.network.dto.PromptAnswerDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.sneh.SnehEditStep
import com.zolie.app.feature.sneh.SnehLocationIssue
import com.zolie.app.feature.sneh.SnehLocationResult
import com.zolie.app.feature.sneh.SnehLocationSource
import com.zolie.app.feature.sneh.SnehLocationViewModel
import com.zolie.app.feature.sneh.SnehNotice
import com.zolie.app.feature.sneh.SnehPhotoStatus
import com.zolie.app.feature.sneh.SnehProfileViewModel
import com.zolie.app.feature.sneh.SnehStatus
import com.zolie.app.feature.sneh.distanceBandKm
import com.zolie.app.feature.sneh.toPreviewCard
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SnehProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val api = FakeDatingApi()
    private val uploader = FakeSnehPhotoUploader()
    private val notices = mutableListOf<SnehNotice>()
    private val saved = mutableListOf<SnehEditStep>()
    private var changes = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.entered(): SnehProfileViewModel {
        val interests = FakeSnehInterestsApi((1..40).map { InterestDto(it, "Interest $it", "ចំណាប់ $it") })
        val vm = SnehProfileViewModel(snehRepository(api, interests), uploader) { changes++ }
        backgroundScope.launch { vm.notices.collect { notices += it } }
        backgroundScope.launch { vm.saved.collect { saved += it } }
        vm.enter()
        runCurrent()
        return vm
    }

    private fun TestScope.opened(step: SnehEditStep, isSetup: Boolean = false): SnehProfileViewModel {
        val vm = entered()
        vm.open(step, isSetup)
        runCurrent()
        return vm
    }

    private fun photo(id: String) = MediaItemDto(id = id, kind = "image", url = "https://cdn.test/$id.jpg")

    private val noticeIds get() = notices.filterIsInstance<SnehNotice.Text>().map { it.resId }

    @Test
    fun missingProfileOpensAnEmptyEditorButOtherErrorsAreShown() = runTest(dispatcher) {
        api.profileHandler = { throw testHttpError(404, "NOT_FOUND", "No profile") }
        val vm = entered()
        assertTrue(vm.snapshot is UiState.Content)
        assertNull(vm.profile)
        api.profileHandler = { offline() }
        vm.load()
        runCurrent()
        assertTrue((vm.snapshot as UiState.Error).isOffline)
    }

    @Test
    fun aboutNeedsAGenderAndSendsCleanValues() = runTest(dispatcher) {
        api.profileHandler = { throw testHttpError(404, "NOT_FOUND", "No profile") }
        val vm = opened(SnehEditStep.ABOUT, isSetup = true)
        assertFalse(vm.canSaveAbout)
        vm.save(SnehEditStep.ABOUT)
        runCurrent()
        assertTrue(api.savedProfiles.isEmpty())
        vm.updateAbout { it.copy(gender = "man", bio = "  Hi  ", city = "   ") }
        vm.toggleInterest(7)
        vm.save(SnehEditStep.ABOUT)
        runCurrent()
        val request = api.savedProfiles.single()
        assertEquals("man", request.gender)
        assertEquals("Hi", request.bio)
        assertNull(request.city)
        assertEquals(listOf(7), request.interestIds)
        assertEquals(listOf(SnehEditStep.ABOUT), saved)
        assertEquals(1, changes)
        assertEquals("man", vm.profile?.gender)
    }

    @Test
    fun failedSaveKeepsWhatWasTyped() = runTest(dispatcher) {
        api.saveProfileHandler = { offline() }
        val vm = opened(SnehEditStep.ABOUT)
        vm.updateAbout { it.copy(bio = "New bio") }
        vm.save(SnehEditStep.ABOUT)
        assertTrue(vm.isSaving)
        runCurrent()
        assertFalse(vm.isSaving)
        assertEquals("New bio", vm.about.bio)
        assertTrue(saved.isEmpty())
        assertEquals(0, changes)
        assertTrue((notices.single() as SnehNotice.Failure).error is AppError.Network)
    }

    @Test
    fun interestsStopAtTheLimit() = runTest(dispatcher) {
        val vm = opened(SnehEditStep.ABOUT)
        (1..31).forEach(vm::toggleInterest)
        runCurrent()
        assertEquals((1..30).toList(), vm.about.interestIds)
        assertEquals(listOf(R.string.sneh_notice_interest_limit), noticeIds)
        vm.toggleInterest(1)
        assertFalse(1 in vm.about.interestIds)
    }

    @Test
    fun reopeningTheSameStepKeepsEditsUntilItIsLeft() = runTest(dispatcher) {
        val vm = opened(SnehEditStep.ABOUT)
        vm.updateAbout { it.copy(bio = "Draft") }
        vm.open(SnehEditStep.ABOUT, isSetup = false)
        assertEquals("Draft", vm.about.bio)
        vm.leaveStep()
        vm.open(SnehEditStep.ABOUT, isSetup = false)
        assertEquals("", vm.about.bio)
    }

    @Test
    fun aSaveThatFinishesAfterLeavingDoesNotNavigate() = runTest(dispatcher) {
        val pending = CompletableDeferred<DatingProfileDto>()
        api.saveProfileHandler = { pending.await() }
        val vm = opened(SnehEditStep.ABOUT)
        vm.save(SnehEditStep.ABOUT)
        runCurrent()
        vm.leaveStep()
        pending.complete(snehProfile(gender = "other"))
        runCurrent()
        assertTrue(saved.isEmpty())
        assertEquals(1, changes)
        assertEquals("other", vm.profile?.gender)
    }

    @Test
    fun photosUploadReorderAndSaveInOrder() = runTest(dispatcher) {
        api.profileHandler = { snehProfile().copy(photos = listOf(photo("p1"), photo("p2"))) }
        val vm = opened(SnehEditStep.PHOTOS)
        vm.addPhotos(listOf("one"))
        assertFalse(vm.canSavePhotos)
        runCurrent()
        assertTrue(vm.canSavePhotos)
        vm.movePhoto(vm.photos.last().key, 0)
        vm.removePhoto("p2")
        vm.save(SnehEditStep.PHOTOS)
        runCurrent()
        assertEquals(listOf(listOf("media-one", "p1")), api.savedPhotos)
        assertEquals(listOf(SnehEditStep.PHOTOS), saved)
    }

    @Test
    fun failedPhotoBlocksSavingUntilRetriedOrRemoved() = runTest(dispatcher) {
        uploader.handler = { ApiResult.Failure(AppError.Network(IOException("offline"))) }
        val vm = opened(SnehEditStep.PHOTOS)
        vm.addPhotos(listOf("one", "two"))
        runCurrent()
        assertEquals(listOf(SnehPhotoStatus.FAILED, SnehPhotoStatus.FAILED), vm.photos.map { it.status })
        assertEquals(2, notices.size)
        vm.save(SnehEditStep.PHOTOS)
        runCurrent()
        assertTrue(api.savedPhotos.isEmpty())
        uploader.handler = { uploadedMedia("ok-$it") }
        vm.retryPhoto(vm.photos[0].key)
        vm.removePhoto(vm.photos[1].key)
        runCurrent()
        assertEquals(listOf("ok-one"), vm.photos.map { it.mediaId })
        assertTrue(vm.canSavePhotos)
    }

    @Test
    fun photosStopAtSix() = runTest(dispatcher) {
        api.profileHandler = { snehProfile().copy(photos = (1..4).map { photo("p$it") }) }
        val vm = opened(SnehEditStep.PHOTOS)
        vm.addPhotos(listOf("a", "b", "c"))
        runCurrent()
        assertEquals(6, vm.photos.size)
        assertEquals(listOf("a", "b"), uploader.uploaded)
        assertEquals(listOf(R.string.sneh_notice_photo_limit), noticeIds)
    }

    @Test
    fun promptsNeedAnswersAndStopAtThree() = runTest(dispatcher) {
        api.profileHandler = {
            snehProfile().copy(promptAnswers = listOf(PromptAnswerDto("a1", 1, "Prompt 1", "សំណួរ 1", "Old")))
        }
        val vm = opened(SnehEditStep.PROMPTS)
        vm.addPrompt(1)
        vm.addPrompt(2)
        vm.addPrompt(3)
        vm.addPrompt(4)
        assertEquals(listOf(1, 2, 3), vm.promptDrafts.map { it.promptId })
        assertFalse(vm.canSavePrompts)
        vm.updatePrompt(2, " " + "x".repeat(400))
        assertEquals(300, vm.promptDrafts[1].answer.length)
        vm.updatePrompt(2, "  Two ")
        vm.removePrompt(3)
        vm.save(SnehEditStep.PROMPTS)
        runCurrent()
        assertEquals(listOf(1 to "Old", 2 to "Two"), api.savedAnswers.single().answers.map { it.promptId to it.answer })
    }

    @Test
    fun setupMakesPeopleChooseWhoTheyWantToMeet() = runTest(dispatcher) {
        val vm = opened(SnehEditStep.PREFERENCES, isSetup = true)
        assertEquals(emptyList<String>(), vm.preferences.dataOrNull()?.genders)
        assertFalse(vm.canSavePreferences)
        vm.updatePreferences { it.copy(genders = listOf("man"), minAge = 22, maxAge = 30, maxDistanceKm = 40) }
        vm.save(SnehEditStep.PREFERENCES)
        runCurrent()
        val request = api.savedPreferences.single()
        assertEquals(listOf("man"), request.genders)
        assertEquals(listOf(22, 30, 40), listOf(request.minAge, request.maxAge, request.maxDistanceKm))
        assertEquals(listOf(SnehEditStep.PREFERENCES), saved)
    }

    @Test
    fun editingPreferencesKeepsTheSavedGenders() = runTest(dispatcher) {
        val vm = opened(SnehEditStep.PREFERENCES)
        assertEquals(listOf("woman", "man", "nonbinary"), vm.preferences.dataOrNull()?.genders)
        assertTrue(vm.canSavePreferences)
    }

    @Test
    fun statusChangesAtOnceAndRollsBackOnFailure() = runTest(dispatcher) {
        val vm = entered()
        vm.setStatus(SnehStatus.ON)
        runCurrent()
        assertTrue(api.calls.none { it.startsWith("status") })
        vm.setStatus(SnehStatus.PAUSED)
        assertEquals("paused", vm.profile?.status)
        runCurrent()
        assertEquals(1, api.count("status:paused"))
        assertEquals(1, changes)
        api.statusHandler = { offline() }
        vm.setStatus(SnehStatus.OFF)
        assertEquals("off", vm.profile?.status)
        runCurrent()
        assertEquals("paused", vm.profile?.status)
        assertEquals(1, notices.size)
    }

    @Test
    fun savingALocationUpdatesTheProfile() = runTest(dispatcher) {
        api.profileHandler = { snehProfile(hasLocation = false) }
        val vm = opened(SnehEditStep.LOCATION)
        vm.onLocationSaved()
        runCurrent()
        assertEquals(true, vm.profile?.hasLocation)
        assertEquals(listOf(SnehEditStep.LOCATION), saved)
        assertEquals(1, changes)
    }

    @Test
    fun locationIsRoundedBeforeItIsSent() = runTest(dispatcher) {
        val vm = locationViewModel { SnehLocationResult.Found(11.556374, 104.928207) }
        var done = 0
        backgroundScope.launch { vm.saved.collect { done++ } }
        vm.share()
        assertTrue(vm.isBusy)
        runCurrent()
        val sent = api.savedLocations.single()
        assertEquals(11.56, sent.lat, 0.0)
        assertEquals(104.93, sent.lng, 0.0)
        assertEquals(1, done)
        assertFalse(vm.isBusy)
    }

    @Test
    fun locationProblemsAreExplained() = runTest(dispatcher) {
        var result: SnehLocationResult = SnehLocationResult.TurnedOff
        val vm = locationViewModel { result }
        vm.onPermissionDenied()
        assertEquals(SnehLocationIssue.PERMISSION_DENIED, vm.issue)
        vm.share()
        runCurrent()
        assertEquals(SnehLocationIssue.TURNED_OFF, vm.issue)
        result = SnehLocationResult.NotFound
        vm.share()
        runCurrent()
        assertEquals(SnehLocationIssue.NOT_FOUND, vm.issue)
        result = SnehLocationResult.Found(11.0, 104.0)
        api.locationHandler = { testErrorResponse(429, "RATE_LIMITED", "Slow down") }
        vm.share()
        runCurrent()
        assertNull(vm.issue)
        assertEquals(429, (vm.error as AppError.Api).status)
        assertFalse(vm.isBusy)
    }

    @Test
    fun previewHidesWhatTheCardHides() {
        val hidden = snehProfile().copy(city = "Phnom Penh", occupation = "Baker").toPreviewCard()
        assertNull(hidden.age)
        assertNull(hidden.city)
        assertNull(hidden.occupation)
        val shown = snehProfile().copy(city = "Phnom Penh", showAge = true, showCity = true).toPreviewCard()
        assertEquals(25, shown.age)
        assertEquals("Phnom Penh", shown.city)
    }

    @Test
    fun distanceBandsAndStatusesAreRead() {
        assertEquals(5, distanceBandKm("within 5 km"))
        assertNull(distanceBandKm("nearby"))
        assertNull(distanceBandKm(null))
        assertEquals(SnehStatus.ON, SnehStatus.fromProfile("active"))
        assertEquals(SnehStatus.PAUSED, SnehStatus.fromProfile("paused"))
        assertNull(SnehStatus.fromProfile("unknown"))
    }

    private fun locationViewModel(locate: () -> SnehLocationResult) =
        SnehLocationViewModel(snehRepository(api), SnehLocationSource { locate() })
}
