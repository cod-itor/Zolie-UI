package com.zolie.app.feature.chat

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.core.designsystem.components.ZolieLoadingState
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.feature.notifications.OpenChat
import kotlinx.coroutines.launch

private sealed interface ChatEntry {
    val key: String

    data object Inbox : ChatEntry {
        override val key = "inbox"
    }

    data class Thread(val conversationId: String) : ChatEntry {
        override val key = "thread:$conversationId"
    }

    data class OpenWith(val userId: String) : ChatEntry {
        override val key = "open:$userId"
    }

    data object NewMessage : ChatEntry {
        override val key = "new"
    }

    data class GroupInfo(val conversationId: String) : ChatEntry {
        override val key = "group:$conversationId"
    }

    data class AddPeople(val conversationId: String) : ChatEntry {
        override val key = "add:$conversationId"
    }

    companion object {
        fun parse(key: String): ChatEntry? {
            val value = key.substringAfter(':', "")
            return when (key.substringBefore(':')) {
                "inbox" -> Inbox
                "new" -> NewMessage
                "thread" -> Thread(value)
                "open" -> OpenWith(value)
                "group" -> GroupInfo(value)
                "add" -> AddPeople(value)
                else -> null
            }
        }
    }
}

private val StackSaver = listSaver<List<ChatEntry>, String>(
    save = { stack -> stack.map { it.key } },
    restore = { keys -> keys.mapNotNull(ChatEntry::parse).ifEmpty { listOf(ChatEntry.Inbox) } }
)

fun chatRepository(container: AppContainer, contentResolver: android.content.ContentResolver): ChatRepository =
    ChatRepository(
        chatApi = container.chatApi,
        notesApi = container.notesApi,
        searchApi = container.searchApi,
        exploreApi = container.exploreApi,
        profilesApi = container.profilesApi,
        uploader = ChatImageUploader { uri ->
            when (val result = container.profileRepository.uploadProfileImage(contentResolver, Uri.parse(uri), ChatRepository.MEDIA_PURPOSE)) {
                is ApiResult.Success -> ApiResult.Success(result.data.id)
                is ApiResult.Failure -> result
            }
        },
        json = container.json,
        media = container.chatMedia
    )

@Composable
fun ChatScreen(
    container: AppContainer,
    me: MeDto?,
    onBack: () -> Unit,
    onOpenRoute: (ZolieRoute) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialConversationId: String? = null,
    initialUserId: String? = null,
    initialRequests: Boolean = false
) {
    ScopedViewModelOwner {
        ChatHostContent(container, me, onBack, onOpenRoute, onShowMessage, modifier, initialConversationId, initialUserId, initialRequests)
    }
}

@Composable
private fun ChatHostContent(
    container: AppContainer,
    me: MeDto?,
    onBack: () -> Unit,
    onOpenRoute: (ZolieRoute) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier,
    initialConversationId: String?,
    initialUserId: String?,
    initialRequests: Boolean
) {
    val context = LocalContext.current
    val myId = me?.id
    val repository = remember(container) { chatRepository(container, context.applicationContext.contentResolver) }
    val realtime = remember(container) { RealtimeChatBridge(container.realtime) }
    val inbox: InboxViewModel = viewModel { InboxViewModel(repository, realtime, myId) }
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(initialRequests) { if (initialRequests) inbox.selectFolder(InboxFolder.REQUESTS) }

    var stack by rememberSaveable(stateSaver = StackSaver) {
        mutableStateOf(
            buildList {
                add(ChatEntry.Inbox)
                when {
                    initialConversationId != null -> add(ChatEntry.Thread(initialConversationId))
                    initialUserId != null -> add(ChatEntry.OpenWith(initialUserId))
                }
            }
        )
    }
    val top = stack.last()

    fun push(entry: ChatEntry) {
        stack = stack + entry
    }

    fun pop() {
        if (stack.size > 1) stack = stack.dropLast(1) else onBack()
    }

    fun replaceTop(entry: ChatEntry) {
        stack = stack.dropLast(1) + entry
    }

    fun openThread(conversationId: String) {
        val base = stack.filterNot { it is ChatEntry.NewMessage || it is ChatEntry.OpenWith || (it is ChatEntry.Thread && it.conversationId == conversationId) }
        stack = base + ChatEntry.Thread(conversationId)
    }

    fun routeOut(route: ZolieRoute) {
        when (route) {
            is ZolieRoute.Conversation -> openThread(route.conversationId)
            is ZolieRoute.DirectMessage -> push(ChatEntry.OpenWith(route.userId))
            ZolieRoute.Inbox -> stack = listOf(ChatEntry.Inbox)
            else -> onOpenRoute(route)
        }
    }

    var lastThread by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(top) {
        val open = (top as? ChatEntry.Thread)?.conversationId
        inbox.openConversationId = open
        // Clear the chat being opened and the one just left. A chat opened from a banner can be cleared before
        // the list has loaded, and the list then arrives from the server still marked unread.
        ChatRules.rowsToClear(previous = lastThread, current = open).forEach(inbox::markOpened)
        lastThread = open
    }

    DisposableEffect(top) {
        val open = (top as? ChatEntry.Thread)?.conversationId
        OpenChat.conversationId = open
        // A chat opened from a banner may already have taken over.
        onDispose { if (OpenChat.conversationId == open) OpenChat.conversationId = null }
    }

    BackHandler { pop() }

    AnimatedContent(
        targetState = top,
        contentKey = { it.key },
        transitionSpec = {
            val forward = stack.size >= 2 && targetState == stack.last() && initialState != targetState && stack.contains(initialState)
            if (forward) {
                (slideInHorizontally(tween(ZolieMotion.PUSH_MS)) { it / 3 } + fadeIn(tween(ZolieMotion.PUSH_MS))) togetherWith
                    fadeOut(tween(ZolieMotion.FAST_MS))
            } else {
                fadeIn(tween(ZolieMotion.STANDARD_MS)) togetherWith
                    (slideOutHorizontally(tween(ZolieMotion.PUSH_MS)) { it / 3 } + fadeOut(tween(ZolieMotion.PUSH_MS)))
            }
        },
        modifier = modifier
            .fillMaxSize()
            .background(ZolieTheme.colors.surfaceBackground),
        label = "chatStack"
    ) { entry ->
        when (entry) {
            ChatEntry.Inbox -> InboxScreen(
                viewModel = inbox,
                me = me,
                onBack = onBack,
                onOpenConversation = ::openThread,
                onNewMessage = { push(ChatEntry.NewMessage) },
                onMessageUser = { push(ChatEntry.OpenWith(it)) },
                onShowMessage = onShowMessage
            )
            is ChatEntry.Thread -> ScopedViewModelOwner {
                val vm: ChatThreadViewModel = viewModel { ChatThreadViewModel(entry.conversationId, repository, realtime, myId) }
                ChatThreadScreen(
                    viewModel = vm,
                    onBack = ::pop,
                    onOpenGroupInfo = { push(ChatEntry.GroupInfo(entry.conversationId)) },
                    onOpenRoute = ::routeOut,
                    onShowMessage = onShowMessage
                )
            }
            is ChatEntry.OpenWith -> {
                Box(Modifier.fillMaxSize()) { ZolieLoadingState() }
                LaunchedEffect(entry.userId) {
                    when (val result = repository.openWith(entry.userId)) {
                        is ApiResult.Success -> replaceTop(ChatEntry.Thread(result.data.id))
                        is ApiResult.Failure -> {
                            onShowMessage(result.error.resolveMessage(context))
                            pop()
                        }
                    }
                }
            }
            ChatEntry.NewMessage -> ScopedViewModelOwner {
                val vm: PeoplePickerViewModel = viewModel { PeoplePickerViewModel(repository, myId) }
                PeoplePickerScreen(
                    viewModel = vm,
                    addMode = false,
                    onBack = ::pop,
                    onOpenConversation = ::openThread,
                    onAddPeople = {},
                    onShowMessage = onShowMessage
                )
            }
            is ChatEntry.GroupInfo -> ScopedViewModelOwner {
                val vm: GroupInfoViewModel = viewModel { GroupInfoViewModel(entry.conversationId, repository, realtime, myId) }
                GroupInfoScreen(
                    viewModel = vm,
                    myId = myId,
                    onBack = ::pop,
                    onLeft = {
                        inbox.refresh()
                        stack = listOf(ChatEntry.Inbox)
                    },
                    onAddPeople = { push(ChatEntry.AddPeople(entry.conversationId)) },
                    onMessageUser = { push(ChatEntry.OpenWith(it)) },
                    onOpenRoute = ::routeOut,
                    onShowMessage = onShowMessage
                )
            }
            is ChatEntry.AddPeople -> ScopedViewModelOwner {
                val vm: PeoplePickerViewModel = viewModel { PeoplePickerViewModel(repository, myId) }
                PeoplePickerScreen(
                    viewModel = vm,
                    addMode = true,
                    adding = adding,
                    onBack = ::pop,
                    onOpenConversation = ::openThread,
                    onAddPeople = { ids ->
                        if (!adding) {
                            adding = true
                            scope.launch {
                                when (val result = repository.addMembers(entry.conversationId, ids)) {
                                    is ApiResult.Success -> pop()
                                    is ApiResult.Failure -> onShowMessage(result.error.resolveMessage(context))
                                }
                                adding = false
                            }
                        }
                    },
                    onShowMessage = onShowMessage
                )
            }
        }
    }
}
