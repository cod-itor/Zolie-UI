package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.HelpApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HelpArticleDto
import com.zolie.app.core.network.dto.HelpTopicValues
import com.zolie.app.core.network.dto.ReportDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.help.HelpRules
import com.zolie.app.feature.help.HelpViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun article(
    id: Int,
    titleEn: String = "Title $id",
    titleKm: String = "",
    bodyEn: String = "Body $id",
    bodyKm: String = "",
    popular: Boolean = false
) = HelpArticleDto(id = id, titleEn = titleEn, titleKm = titleKm, bodyEn = bodyEn, bodyKm = bodyKm, popular = popular)

private class FakeHelpApi : HelpApi {
    val topics = mutableListOf<String?>()
    var handler: suspend (String?) -> List<HelpArticleDto> = { emptyList() }

    override suspend fun articles(topic: String?): List<HelpArticleDto> {
        topics += topic
        return handler(topic)
    }
}

private class FakeReportsApi : ReportsApi by unimplemented() {
    var calls = 0
    var limit: Int? = null

    override suspend fun listMine(cursor: String?, limit: Int?): CursorPageDto<ReportDto> {
        calls++
        this.limit = limit
        return CursorPageDto(listOf(ReportDto("r1", "post", "p1", "spam", status = "open", createdAt = "2026-12-24T00:00:00Z")))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HelpViewModelTest : MainDispatcherTest() {
    private val help = FakeHelpApi()
    private val reports = FakeReportsApi()

    private fun viewModel(signedIn: Boolean = false) =
        HelpViewModel(help, reports, NetworkClient.createJson(), signedIn)

    @Test
    fun loadsAllTopicsFirstWithPopularArticlesOnTop() = test {
        help.handler = { listOf(article(1), article(2, popular = true), article(3), article(4, popular = true)) }
        val vm = viewModel()
        runCurrent()

        assertEquals(listOf<String?>(null), help.topics)
        assertEquals(listOf(2, 4, 1, 3), (vm.articles as UiState.Content).data.map { it.id })
    }

    @Test
    fun selectingATopicPassesItToTheApiAndKeepsServerOrder() = test {
        help.handler = { topic -> if (topic == null) emptyList() else listOf(article(1), article(2, popular = true)) }
        val vm = viewModel()
        runCurrent()

        vm.selectTopic(HelpTopicValues.PRIVACY)
        runCurrent()

        assertEquals(listOf<String?>(null, "privacy"), help.topics)
        assertEquals(HelpTopicValues.PRIVACY, vm.topic)
        assertEquals(listOf(1, 2), (vm.articles as UiState.Content).data.map { it.id })
    }

    @Test
    fun selectingTheSameTopicDoesNotReload() = test {
        val vm = viewModel()
        runCurrent()

        vm.selectTopic(null)
        runCurrent()

        assertEquals(1, help.topics.size)
    }

    @Test
    fun noArticlesShowEmpty() = test {
        val vm = viewModel()
        runCurrent()
        assertTrue(vm.articles is UiState.Empty)
    }

    @Test
    fun failureShowsErrorAndRetryRecovers() = test {
        help.handler = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()
        assertTrue(vm.articles is UiState.Error)

        help.handler = { listOf(article(1)) }
        vm.load()
        runCurrent()

        assertTrue(vm.articles is UiState.Content)
    }

    @Test
    fun aLateResponseForAnOlderTopicIsIgnored() = test {
        val slow = CompletableDeferred<Unit>()
        help.handler = { topic ->
            if (topic == HelpTopicValues.ACCOUNT) slow.await()
            listOf(article(if (topic == HelpTopicValues.ACCOUNT) 100 else 200))
        }
        val vm = viewModel()
        runCurrent()

        vm.selectTopic(HelpTopicValues.ACCOUNT)
        runCurrent()
        vm.selectTopic(HelpTopicValues.PRIVACY)
        runCurrent()
        slow.complete(Unit)
        runCurrent()

        assertEquals(listOf(200), (vm.articles as UiState.Content).data.map { it.id })
    }

    @Test
    fun reportsAreLoadedOnlyWhenSignedIn() = test {
        viewModel(signedIn = false).also { runCurrent() }
        assertEquals(0, reports.calls)

        val vm = viewModel(signedIn = true)
        runCurrent()

        assertEquals(1, reports.calls)
        assertEquals(listOf("r1"), vm.reports.map { it.id })
    }
}

class HelpRulesTest {
    @Test
    fun titleAndBodyPickKhmerWhenKhmerIsOn() {
        val a = article(1, titleEn = "Hello", titleKm = "សួស្តី", bodyEn = "Body", bodyKm = "ខ្លឹមសារ")
        assertEquals("សួស្តី", HelpRules.title(a, khmer = true))
        assertEquals("ខ្លឹមសារ", HelpRules.body(a, khmer = true))
        assertEquals("Hello", HelpRules.title(a, khmer = false))
        assertEquals("Body", HelpRules.body(a, khmer = false))
    }

    @Test
    fun blankKhmerFallsBackToEnglish() {
        val a = article(1, titleEn = "Hello", titleKm = " ", bodyEn = "Body", bodyKm = "")
        assertEquals("Hello", HelpRules.title(a, khmer = true))
        assertEquals("Body", HelpRules.body(a, khmer = true))
    }

    @Test
    fun blankEnglishFallsBackToKhmer() {
        val a = article(1, titleEn = "", titleKm = "សួស្តី", bodyEn = "", bodyKm = "ខ្លឹមសារ")
        assertEquals("សួស្តី", HelpRules.title(a, khmer = false))
        assertEquals("ខ្លឹមសារ", HelpRules.body(a, khmer = false))
    }

    @Test
    fun searchMatchesTitleAndBodyInBothLanguagesIgnoringCase() {
        val list = listOf(
            article(1, titleEn = "Reset Password"),
            article(2, bodyEn = "Contact SUPPORT any time"),
            article(3, titleKm = "ពាក្យសម្ងាត់"),
            article(4, bodyKm = "ជំនួយ"),
            article(5, titleEn = "Other", bodyEn = "Nothing")
        )
        assertEquals(listOf(1), HelpRules.search(list, "reset PASSWORD").map { it.id })
        assertEquals(listOf(2), HelpRules.search(list, "support").map { it.id })
        assertEquals(listOf(3), HelpRules.search(list, "សម្ងាត់").map { it.id })
        assertEquals(listOf(4), HelpRules.search(list, "ជំនួយ").map { it.id })
        assertEquals(emptyList<Int>(), HelpRules.search(list, "zzz").map { it.id })
    }

    @Test
    fun blankQueryReturnsEverythingAndQueryIsTrimmed() {
        val list = listOf(article(1, titleEn = "Alpha"), article(2, titleEn = "Beta"))
        assertEquals(list, HelpRules.search(list, ""))
        assertEquals(list, HelpRules.search(list, "   "))
        assertEquals(listOf(2), HelpRules.search(list, "  beta ").map { it.id })
    }
}
