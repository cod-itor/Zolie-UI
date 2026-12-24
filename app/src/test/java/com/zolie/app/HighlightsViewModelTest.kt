package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.network.dto.HighlightDto
import com.zolie.app.core.network.dto.HighlightRequestDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.stories.HighlightsViewModel
import com.zolie.app.feature.stories.StoriesRepository
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private class HighlightsListApi : StoriesApi by unimplemented() {
    var list: List<HighlightDto> = emptyList()
    var listFails = false
    var failWrites = false
    var listCalls = 0
    val added = mutableListOf<Pair<String, String>>()
    val updates = mutableListOf<Pair<String, HighlightRequestDto>>()
    val deleted = mutableListOf<String>()

    override suspend fun listUserHighlights(id: String): List<HighlightDto> {
        listCalls++
        if (listFails) throw IOException("offline")
        return list
    }

    override suspend fun createHighlight(body: HighlightRequestDto): HighlightDto {
        if (failWrites) throw IOException("offline")
        return HighlightDto(id = "new", title = body.title)
    }

    override suspend fun updateHighlight(id: String, body: HighlightRequestDto): HighlightDto {
        if (failWrites) throw IOException("offline")
        updates += id to body
        return HighlightDto(id = id, title = body.title ?: "kept", storyCount = 9)
    }

    override suspend fun deleteHighlight(id: String): Response<Unit> {
        if (failWrites) throw IOException("offline")
        deleted += id
        return Response.success(Unit)
    }

    override suspend fun addHighlightStory(id: String, storyId: String): Response<Unit> {
        if (failWrites) throw IOException("offline")
        added += id to storyId
        return Response.success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HighlightsViewModelTest : MainDispatcherTest() {
    private val api = HighlightsListApi()

    private fun kotlinx.coroutines.test.TestScope.vm(): HighlightsViewModel =
        HighlightsViewModel("u1", StoriesRepository(api, NetworkClient.createJson()), isMe = true).also { runCurrent() }

    private fun HighlightsViewModel.items() = (highlights as UiState.Content<List<HighlightDto>>).data

    private fun hl(id: String, title: String = "T$id") = HighlightDto(id = id, title = title)

    @Test
    fun loadShowsEmptyWhenThereAreNoHighlights() = test {
        assertTrue(vm().highlights is UiState.Empty)
    }

    @Test
    fun loadShowsContent() = test {
        api.list = listOf(hl("a"), hl("b"))
        assertEquals(listOf("a", "b"), vm().items().map { it.id })
    }

    @Test
    fun loadFailureShowsError() = test {
        api.listFails = true
        assertTrue(vm().highlights is UiState.Error)
    }

    @Test
    fun createPrependsTheNewHighlightAndCallsBack() = test {
        api.list = listOf(hl("a"))
        val vm = vm()
        var done = false

        vm.create("Trip", listOf("s1")) { done = true }
        runCurrent()

        assertEquals(listOf("new", "a"), vm.items().map { it.id })
        assertTrue(done)
    }

    @Test
    fun createFromEmptyShowsContent() = test {
        val vm = vm()
        vm.create("Trip", listOf("s1")) {}
        runCurrent()
        assertEquals(listOf("new"), vm.items().map { it.id })
    }

    @Test
    fun renameReplacesOnlyThatHighlight() = test {
        api.list = listOf(hl("a"), hl("b"))
        val vm = vm()

        vm.rename("b", "  Renamed ") {}
        runCurrent()

        assertEquals(listOf("T" + "a", "Renamed"), vm.items().map { it.title })
        assertEquals(listOf("b" to HighlightRequestDto(title = "Renamed")), api.updates)
    }

    @Test
    fun deleteRemovesAndBecomesEmptyWithTheLastOne() = test {
        api.list = listOf(hl("a"), hl("b"))
        val vm = vm()

        vm.delete("a")
        runCurrent()
        assertEquals(listOf("b"), vm.items().map { it.id })

        vm.delete("b")
        runCurrent()
        assertTrue(vm.highlights is UiState.Empty)
        assertEquals(listOf("a", "b"), api.deleted)
    }

    @Test
    fun addStoriesAddsEachIdThenReloads() = test {
        api.list = listOf(hl("a"))
        val vm = vm()
        val before = api.listCalls
        var done = false

        vm.addStories("a", listOf("s1", "s2")) { done = true }
        runCurrent()

        assertEquals(listOf("a" to "s1", "a" to "s2"), api.added)
        assertEquals(before + 1, api.listCalls)
        assertTrue(done)
    }

    @Test
    fun setCoverReplacesTheItemWithTheServerResult() = test {
        api.list = listOf(hl("a"), hl("b"))
        val vm = vm()

        vm.setCover("a", "s1") {}
        runCurrent()

        assertEquals(9, vm.items().first { it.id == "a" }.storyCount)
        assertEquals(0, vm.items().first { it.id == "b" }.storyCount)
        assertEquals(listOf("a" to HighlightRequestDto(coverStoryId = "s1")), api.updates)
    }

    @Test
    fun failedWritesSetNoticeAndKeepTheList() = test {
        api.list = listOf(hl("a"))
        val vm = vm()
        api.failWrites = true
        var done = false

        vm.create("Trip", emptyList()) { done = true }
        runCurrent()

        assertNotNull(vm.notice)
        assertEquals(listOf("a"), vm.items().map { it.id })
        assertTrue(!done)

        vm.consumeNotice()
        assertNull(vm.notice)

        vm.delete("a")
        runCurrent()
        assertNotNull(vm.notice)
        assertEquals(listOf("a"), vm.items().map { it.id })
    }

    @Test
    fun failedAddStoriesDoesNotReload() = test {
        api.list = listOf(hl("a"))
        val vm = vm()
        val before = api.listCalls
        api.failWrites = true

        vm.addStories("a", listOf("s1")) {}
        runCurrent()

        assertNotNull(vm.notice)
        assertEquals(before, api.listCalls)
    }
}
