package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.people.PeopleMessage
import com.zolie.app.feature.people.PeopleViewModel
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope

val testJson = NetworkClient.createJson()

/** Fakes the suspend methods of any Retrofit interface: method name -> answer, with every call recorded. */
class FakeApi {
    class Call(val name: String, val args: List<Any?>)

    val calls = mutableListOf<Call>()
    private val answers = mutableMapOf<String, suspend (List<Any?>) -> Any?>()

    fun on(name: String, answer: suspend (args: List<Any?>) -> Any?) {
        answers[name] = answer
    }

    fun callsTo(name: String): List<Call> = calls.filter { it.name == name }

    inline fun <reified T : Any> api(): T = proxy(T::class.java)

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> proxy(type: Class<T>): T = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { self, method, raw ->
        when (method.name) {
            "hashCode" -> System.identityHashCode(self)
            "equals" -> self === raw?.get(0)
            "toString" -> "Fake ${type.simpleName}"
            else -> {
                val continuation = raw.last() as Continuation<Any?>
                val args = raw.dropLast(1)
                calls += Call(method.name, args)
                val answer = answers[method.name] ?: throw AssertionError("No answer for ${method.name}")
                val block: suspend () -> Any? = { answer(args) }
                try {
                    block.startCoroutineUninterceptedOrReturn(continuation)
                } catch (e: Throwable) {
                    // Thrown directly, a checked exception would be wrapped by the proxy.
                    continuation.intercepted().resumeWithException(e)
                    COROUTINE_SUSPENDED
                }
            }
        }
    } as T
}

/** Collects the snackbar messages of a ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.messagesOf(viewModel: PeopleViewModel): List<PeopleMessage> {
    val messages = mutableListOf<PeopleMessage>()
    backgroundScope.launch { viewModel.messages.collect { messages += it } }
    return messages
}

fun <T> testPage(vararg items: T, next: String? = null) = CursorPageDto(items = items.toList(), nextCursor = next)

fun testUser(id: String, name: String = "User $id", followStatus: String? = null) =
    UserSummaryDto(id = id, username = id, displayName = name, followStatus = followStatus)

fun testReel(id: String, likeCount: Int = 0, status: String? = "ready", videoUrl: String? = "https://video/$id") =
    ReelDto(id = id, author = testUser("author"), likeCount = likeCount, status = status, videoUrl = videoUrl)

fun testPost(id: String) =
    PostDto(id = id, type = "text", visibility = "public", author = testUser("author"), createdAt = "2026-12-01T00:00:00Z")
