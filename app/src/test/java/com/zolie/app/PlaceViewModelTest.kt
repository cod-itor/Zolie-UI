package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.api.PlacesApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PlaceDetailDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.places.PlaceViewModel
import com.zolie.app.feature.places.PlacesRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaceViewModelTest : MainDispatcherTest() {
    @Test
    fun aFailedSaveIsRolledBack() = test {
        val gate = CompletableDeferred<SaveResponseDto>()
        val api = object : PlacesApi by unimplemented() {
            override suspend fun getPlace(id: String) = PlaceDetailDto(id, saveCount = 2)
            override suspend fun listPosts(id: String, cursor: String?, limit: Int?) = CursorPageDto<PostDto>()
            override suspend fun savePlace(id: String) = gate.await()
        }
        val json = NetworkClient.createJson()
        val vm = PlaceViewModel("p", PlacesRepository(api, json), FeedRepository(unimplemented<FeedApi>(), json), sync)
        runCurrent()

        vm.toggleSave()
        runCurrent()
        assertTrue(vm.state.dataOrNull()!!.savedByMe)
        assertEquals(3L, vm.state.dataOrNull()!!.saveCount)

        gate.completeExceptionally(IOException("offline"))
        runCurrent()

        assertFalse(vm.state.dataOrNull()!!.savedByMe)
        assertEquals(2L, vm.state.dataOrNull()!!.saveCount)
    }
}
