package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.feature.stories.CreateStoryViewModel
import com.zolie.app.feature.stories.StickerDraft
import com.zolie.app.feature.stories.StoriesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateStoryViewModelTest : MainDispatcherTest() {
    private fun viewModel() = CreateStoryViewModel(
        StoriesRepository(unimplemented<StoriesApi>(), NetworkClient.createJson()),
        FakeUploader(),
        sync
    )

    @Test
    fun aStoryHoldsOneStickerOfEachKindAndThreeAtMost() {
        val vm = viewModel()
        vm.saveSticker(StickerDraft(StickerTypeValues.QUESTION, prompt = "first"))
        vm.saveSticker(StickerDraft(StickerTypeValues.QUESTION, prompt = "second"))
        vm.saveSticker(StickerDraft(StickerTypeValues.POLL))
        vm.saveSticker(StickerDraft(StickerTypeValues.LINK))
        vm.saveSticker(StickerDraft(StickerTypeValues.QUIZ))

        assertEquals(
            listOf(StickerTypeValues.QUESTION, StickerTypeValues.POLL, StickerTypeValues.LINK),
            vm.stickers.map { it.type }
        )
        assertEquals("second", vm.stickers.first().prompt)
    }

    @Test
    fun anUnfinishedStickerBlocksSharing() {
        val vm = viewModel()
        vm.changeText("hello")
        assertTrue(vm.canShare)

        vm.saveSticker(StickerDraft(StickerTypeValues.QUESTION))
        assertFalse(vm.canShare)

        vm.removeSticker(StickerTypeValues.QUESTION)
        assertTrue(vm.canShare)
    }
}
