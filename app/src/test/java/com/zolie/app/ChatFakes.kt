package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.ChatApi
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.NotesApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.SearchApi
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.ConversationTypeValues
import com.zolie.app.core.network.dto.CountDto
import com.zolie.app.core.network.dto.CreateGroupRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.EditMessageRequestDto
import com.zolie.app.core.network.dto.ForwardMessageRequestDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageReactionRequestDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.NoteDto
import com.zolie.app.core.network.dto.NoteRequestDto
import com.zolie.app.core.network.dto.OpenConversationRequestDto
import com.zolie.app.core.network.dto.ReadReceiptDto
import com.zolie.app.core.network.dto.ReadRequestDto
import com.zolie.app.core.network.dto.SendMessageRequestDto
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.network.dto.SuggestionsDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.chat.ChatImageUploader
import com.zolie.app.feature.chat.ChatMediaServices
import com.zolie.app.feature.chat.ChatMessage
import com.zolie.app.feature.chat.ChatOutbox
import com.zolie.app.feature.chat.RecordedVoice
import com.zolie.app.feature.chat.VoiceEngine
import com.zolie.app.feature.chat.VoiceNoteStore
import com.zolie.app.feature.chat.VoiceOutput
import com.zolie.app.feature.chat.ChatRealtime
import com.zolie.app.feature.chat.ChatRepository
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableSharedFlow
import retrofit2.Response

@Suppress("UNCHECKED_CAST")
internal inline fun <reified T : Any> unsupportedApi(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        throw UnsupportedOperationException(method.name)
    } as T

internal class FakeChatApi : ChatApi by unsupportedApi() {
    val listFolders = mutableListOf<String?>()
    val listQueries = mutableListOf<String?>()
    val sentBodies = mutableListOf<SendMessageRequestDto>()
    val readBodies = mutableListOf<ReadRequestDto>()
    val reactCalls = mutableListOf<Pair<String, String>>()
    val removeReactionCalls = mutableListOf<String>()
    val editCalls = mutableListOf<Pair<String, String>>()
    val deleteCalls = mutableListOf<Pair<String, String?>>()
    val forwardCalls = mutableListOf<Pair<String, List<String>>>()
    val pinCalls = mutableListOf<String>()
    val acceptCalls = mutableListOf<String>()
    val openedWith = mutableListOf<String>()
    val createdGroups = mutableListOf<CreateGroupRequestDto>()
    val fetchedConversations = mutableListOf<String>()

    var listConversationsHandler: suspend (String?, String?, String?) -> CursorPageDto<ConversationDto> = { _, _, _ -> CursorPageDto() }
    var getConversationHandler: suspend (String) -> ConversationDto = { conversation(it) }
    var listMessagesHandler: suspend (String, String?) -> CursorPageDto<MessageDto> = { _, _ -> CursorPageDto() }
    var sendHandler: suspend (String, SendMessageRequestDto) -> MessageDto = { conversationId, body ->
        chatMessage("srv-${body.clientMessageId}", conversationId = conversationId, senderId = "me", text = body.text, clientMessageId = body.clientMessageId)
    }
    var markReadHandler: suspend (String, ReadRequestDto) -> ReadReceiptDto = { id, _ -> ReadReceiptDto(id, "me") }
    var reactHandler: suspend (String, MessageReactionRequestDto) -> MessageDto = { id, _ -> chatMessage(id) }
    var removeReactionHandler: suspend (String) -> MessageDto = { chatMessage(it) }
    var editHandler: suspend (String, EditMessageRequestDto) -> MessageDto = { id, body -> chatMessage(id, text = body.text) }
    var deleteMessageHandler: suspend (String, String?) -> Response<Unit> = { _, _ -> Response.success(Unit) }
    var forwardHandler: suspend (String, ForwardMessageRequestDto) -> List<MessageDto> = { _, _ -> emptyList() }
    var pinHandler: suspend (String, Boolean) -> Response<Unit> = { _, _ -> Response.success(Unit) }
    var deleteConversationHandler: suspend (String) -> Response<Unit> = { Response.success(Unit) }
    var acceptHandler: suspend (String) -> Response<Unit> = { Response.success(Unit) }
    var searchMessagesHandler: suspend (String) -> CursorPageDto<MessageDto> = { CursorPageDto() }
    var unreadHandler: suspend () -> CountDto = { CountDto(0) }
    var openHandler: suspend (String) -> ConversationDto = { conversation("opened-$it") }
    var createGroupHandler: suspend (CreateGroupRequestDto) -> ConversationDto = { conversation("group-1", type = ConversationTypeValues.GROUP) }

    override suspend fun listConversations(folder: String?, query: String?, cursor: String?, limit: Int?): CursorPageDto<ConversationDto> {
        listFolders += folder
        listQueries += query
        return listConversationsHandler(folder, query, cursor)
    }

    override suspend fun getConversation(conversationId: String): ConversationDto {
        fetchedConversations += conversationId
        return getConversationHandler(conversationId)
    }

    override suspend fun openConversation(body: OpenConversationRequestDto): ConversationDto {
        openedWith += body.userId
        return openHandler(body.userId)
    }

    override suspend fun createGroup(body: CreateGroupRequestDto): ConversationDto {
        createdGroups += body
        return createGroupHandler(body)
    }

    override suspend fun deleteConversation(conversationId: String): Response<Unit> = deleteConversationHandler(conversationId)

    override suspend fun acceptMessageRequest(conversationId: String): Response<Unit> {
        acceptCalls += conversationId
        return acceptHandler(conversationId)
    }

    override suspend fun pinConversation(conversationId: String): Response<Unit> {
        pinCalls += "pin $conversationId"
        return pinHandler(conversationId, true)
    }

    override suspend fun unpinConversation(conversationId: String): Response<Unit> {
        pinCalls += "unpin $conversationId"
        return pinHandler(conversationId, false)
    }

    override suspend fun unreadConversationCount(): CountDto = unreadHandler()

    override suspend fun listMessages(conversationId: String, cursor: String?, limit: Int?): CursorPageDto<MessageDto> =
        listMessagesHandler(conversationId, cursor)

    override suspend fun sendMessage(conversationId: String, body: SendMessageRequestDto): MessageDto {
        sentBodies += body
        return sendHandler(conversationId, body)
    }

    override suspend fun markRead(conversationId: String, body: ReadRequestDto): ReadReceiptDto {
        readBodies += body
        return markReadHandler(conversationId, body)
    }

    override suspend fun react(messageId: String, body: MessageReactionRequestDto): MessageDto {
        reactCalls += messageId to body.reaction
        return reactHandler(messageId, body)
    }

    override suspend fun removeReaction(messageId: String): MessageDto {
        removeReactionCalls += messageId
        return removeReactionHandler(messageId)
    }

    override suspend fun editMessage(messageId: String, body: EditMessageRequestDto): MessageDto {
        editCalls += messageId to body.text
        return editHandler(messageId, body)
    }

    override suspend fun deleteMessage(messageId: String, scope: String?): Response<Unit> {
        deleteCalls += messageId to scope
        return deleteMessageHandler(messageId, scope)
    }

    override suspend fun forwardMessage(messageId: String, body: ForwardMessageRequestDto): List<MessageDto> {
        forwardCalls += messageId to body.conversationIds
        return forwardHandler(messageId, body)
    }

    override suspend fun searchMessages(query: String, cursor: String?, limit: Int?): CursorPageDto<MessageDto> = searchMessagesHandler(query)
}

internal class FakeChatNotesApi : NotesApi {
    var notes: List<NoteDto> = emptyList()
    val setCalls = mutableListOf<String>()
    var setHandler: suspend (String) -> NoteDto = { text ->
        NoteDto(user = chatUser("me"), text = text, isMine = true, createdAt = "2026-12-24T10:00:00Z", expiresAt = "2026-12-25T10:00:00Z")
    }

    override suspend fun listNotes(): List<NoteDto> = notes

    override suspend fun setNote(body: NoteRequestDto): NoteDto {
        setCalls += body.text
        return setHandler(body.text)
    }

    override suspend fun removeNote(): Response<Unit> = Response.success(Unit)
}

internal class FakeChatSearchApi : SearchApi by unsupportedApi() {
    var users: List<UserSummaryDto> = emptyList()

    override suspend fun searchUsersPage(query: String, type: String, cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> =
        CursorPageDto(users)
}

internal class FakeChatExploreApi : ExploreApi by unsupportedApi() {
    var suggested: List<UserSummaryDto> = emptyList()

    override suspend fun suggestedUsers(limit: Int?): SuggestionsDto = SuggestionsDto(suggested.map { SuggestionItemDto(it) })
}

internal class FakeChatProfilesApi : ProfilesApi by unsupportedApi() {
    var following: List<UserSummaryDto> = emptyList()

    override suspend fun listFollowing(userId: String, cursor: String?, limit: Int?): CursorPageDto<UserSummaryDto> = CursorPageDto(following)
}

internal class FakeChatRealtime : ChatRealtime {
    private val shared = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 32)
    override val events get() = shared

    val typingCalls = mutableListOf<Pair<String, Boolean>>()
    val readCalls = mutableListOf<Pair<String, String?>>()
    val deliveredCalls = mutableListOf<Pair<String, String?>>()
    var typingResult = true
    var readResult = true
    var deliveredResult = true

    fun emit(event: RealtimeEvent) {
        check(shared.tryEmit(event))
    }

    override fun sendTyping(conversationId: String, typing: Boolean): Boolean {
        typingCalls += conversationId to typing
        return typingResult
    }

    override fun markRead(conversationId: String, lastMessageId: String?): Boolean {
        readCalls += conversationId to lastMessageId
        return readResult
    }

    override fun markDelivered(conversationId: String, lastMessageId: String?): Boolean {
        deliveredCalls += conversationId to lastMessageId
        return deliveredResult
    }
}

internal class ChatTestEnv {
    val chat = FakeChatApi()
    val notes = FakeChatNotesApi()
    val search = FakeChatSearchApi()
    val explore = FakeChatExploreApi()
    val profiles = FakeChatProfilesApi()
    val realtime = FakeChatRealtime()
    var uploadHandler: suspend (ChatMessage, (Float) -> Unit) -> ApiResult<String> = { _, _ -> ApiResult.Success("media-1") }
    val uploads = mutableListOf<ChatMessage>()
    val voiceEngine = FakeVoiceEngine()
    val voiceOutput = FakeVoiceOutput()
    val voiceNotes = FakeVoiceNoteStore()
    val forgotten = mutableListOf<String>()
    // Lazy: the outbox takes the main dispatcher when it is made, and tests set that in @Before.
    val media by lazy { ChatMediaServices(
        uploader = { message, onProgress ->
            uploads += message
            uploadHandler(message, onProgress)
        },
        outbox = ChatOutbox(),
        voiceNotes = voiceNotes,
        newVoiceEngine = { voiceEngine },
        newVoiceOutput = { voiceOutput },
        readVideo = { null },
        videoFrame = { null },
        forget = { forgotten += it }
    ) }
    val repository by lazy { ChatRepository(
        chat,
        notes,
        search,
        explore,
        profiles,
        ChatImageUploader { ApiResult.Success("media-1") },
        NetworkClient.createJson(),
        media
    ) }
}

internal class FakeVoiceEngine : VoiceEngine {
    val calls = mutableListOf<String>()
    var result: RecordedVoice? = RecordedVoice("file:///voice.m4a", 2_000)
    var level = 0.5f
    var onFailed: () -> Unit = {}

    override fun start(onFailed: () -> Unit) {
        calls += "start"
        this.onFailed = onFailed
    }

    override suspend fun stop(): RecordedVoice? {
        calls += "stop"
        return result
    }

    override fun cancel() {
        calls += "cancel"
    }

    override fun level(): Float = level

    override fun close() {
        calls += "close"
    }
}

internal class FakeVoiceOutput : VoiceOutput {
    override var listener: VoiceOutput.Listener? = null
    override var positionMs = 0L
    override var durationMs = 0L
    val calls = mutableListOf<String>()

    override fun load(url: String, positionMs: Long, speed: Float) {
        calls += "load $url $positionMs $speed"
        this.positionMs = positionMs
    }

    override fun play() {
        calls += "play"
    }

    override fun pause() {
        calls += "pause"
    }

    override fun seekTo(positionMs: Long) {
        calls += "seek $positionMs"
        this.positionMs = positionMs
    }

    override fun setSpeed(speed: Float) {
        calls += "speed $speed"
    }

    override fun release() {
        calls += "release"
    }
}

internal class FakeVoiceNoteStore : VoiceNoteStore {
    val playedIds = mutableSetOf<String>()
    val waveforms = mutableMapOf<String, List<Float>>()

    override fun played(): Set<String> = playedIds.toSet()

    override fun markPlayed(messageId: String) {
        playedIds += messageId
    }

    override fun waveform(messageId: String): List<Float> = waveforms[messageId].orEmpty()

    override fun saveWaveform(messageId: String, waveform: List<Float>) {
        if (waveform.isNotEmpty()) waveforms[messageId] = waveform
    }
}

internal fun chatUser(id: String, name: String = "User $id") = UserSummaryDto(id = id, username = "$id.name", displayName = name)

internal fun conversation(
    id: String,
    type: String = ConversationTypeValues.REGULAR,
    unread: Long = 0,
    pinned: Boolean = false,
    isRequest: Boolean = false,
    lastMessageAt: String? = "2026-12-24T10:00:00Z",
    lastMessage: MessageDto? = null,
    readStates: List<com.zolie.app.core.network.dto.ReadStateDto> = emptyList()
) = ConversationDto(
    id = id,
    type = type,
    otherUser = chatUser("u-$id"),
    title = if (type == ConversationTypeValues.GROUP) "Group $id" else null,
    unreadCount = unread,
    pinned = pinned,
    isRequest = isRequest,
    lastMessage = lastMessage,
    lastMessageAt = lastMessageAt,
    createdAt = "2026-12-01T00:00:00Z",
    readStates = readStates
)

internal fun chatMessage(
    id: String,
    conversationId: String = "c1",
    senderId: String? = "u2",
    createdAt: String = "2026-12-24T10:00:00Z",
    text: String? = "hi",
    type: String = MessageTypeValues.TEXT,
    clientMessageId: String? = null,
    removed: Boolean = false
) = MessageDto(
    id = id,
    conversationId = conversationId,
    senderId = senderId,
    clientMessageId = clientMessageId,
    type = type,
    text = text,
    createdAt = createdAt,
    removed = removed
)
