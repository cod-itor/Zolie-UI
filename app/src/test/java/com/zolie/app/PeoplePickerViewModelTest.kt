package com.zolie.app

import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.chat.PeoplePickerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

@OptIn(ExperimentalCoroutinesApi::class)
class PeoplePickerViewModelTest {
    private val env = ChatTestEnv()

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        env.profiles.following = listOf(chatUser("me"), chatUser("u1"), chatUser("u2"))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel() = PeoplePickerViewModel(env.repository, "me").also { runCurrent() }

    @Test
    fun suggestionsExcludeMe() = runTest {
        val vm = viewModel()
        val content = vm.suggestions as UiState.Content
        assertEquals(listOf("u1", "u2"), content.data.map { it.id })
    }

    @Test
    fun oneSelectedOpensDirectConversation() = runTest {
        val vm = viewModel()
        vm.toggle(chatUser("u1"))
        var opened: String? = null
        vm.start { opened = it }
        runCurrent()
        assertEquals(listOf("u1"), env.chat.openedWith)
        assertEquals("opened-u1", opened)
        assertTrue(env.chat.createdGroups.isEmpty())
    }

    @Test
    fun multipleWithoutNameFlagsMissingNameAndMakesNoCall() = runTest {
        val vm = viewModel()
        vm.toggle(chatUser("u1"))
        vm.toggle(chatUser("u2"))
        var opened: String? = null
        vm.start { opened = it }
        runCurrent()
        assertTrue(vm.nameMissing)
        assertTrue(env.chat.createdGroups.isEmpty())
        assertTrue(env.chat.openedWith.isEmpty())
        assertEquals(null, opened)
    }

    @Test
    fun multipleWithNameCreatesGroup() = runTest {
        val vm = viewModel()
        vm.toggle(chatUser("u1"))
        vm.toggle(chatUser("u2"))
        vm.onGroupNameChange("  Friends ")
        assertFalse(vm.nameMissing)
        var opened: String? = null
        vm.start { opened = it }
        runCurrent()
        val body = env.chat.createdGroups.single()
        assertEquals("Friends", body.title)
        assertEquals(listOf("u1", "u2"), body.memberIds)
        assertEquals("group-1", opened)
    }
}
