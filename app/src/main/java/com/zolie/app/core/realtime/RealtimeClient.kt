package com.zolie.app.core.realtime

import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.network.TokenProvider
import com.zolie.app.core.network.dto.SendMessageRequestDto
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

enum class RealtimeConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

class RealtimeClient(
    private val socketUrl: String,
    private val baseClient: OkHttpClient,
    private val tokenProvider: TokenProvider,
    private val json: Json,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val mapper = RealtimeEventMapper(json)
    private val client = baseClient.newBuilder()
        .pingInterval(PING_INTERVAL_S, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    private val _events = MutableSharedFlow<RealtimeEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow()

    private val _state = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    val state: StateFlow<RealtimeConnectionState> = _state.asStateFlow()

    private val signedIn = MutableStateFlow(false)
    private val foreground = MutableStateFlow(false)
    private var socket: WebSocket? = null
    private var connectionJob: Job? = null
    private var heartbeatJob: Job? = null
    private var attempt = 0
    private var forceTokenRefresh = false

    fun bind(sessionState: StateFlow<SessionState>) {
        scope.launch {
            sessionState.map { it is SessionState.Authenticated || it is SessionState.NeedsInterests }
                .distinctUntilChanged()
                .collect { signedIn.value = it }
        }
        scope.launch {
            combine(signedIn, foreground) { isSignedIn, isForeground -> isSignedIn && isForeground }
                .distinctUntilChanged()
                .collect { shouldConnect -> if (shouldConnect) start() else stop() }
        }
    }

    fun setForeground(isForeground: Boolean) {
        foreground.value = isForeground
    }

    fun send(destination: String, body: String): Boolean {
        val current = socket ?: return false
        if (_state.value != RealtimeConnectionState.CONNECTED) return false
        val frame = StompFrame(
            command = StompFrame.SEND,
            headers = mapOf("destination" to destination, "content-type" to "application/json"),
            body = body
        )
        return current.send(StompCodec.encode(frame))
    }

    fun sendMessage(conversationId: String, request: SendMessageRequestDto): Boolean =
        send(RealtimeDestinations.sendMessage(conversationId), json.encodeToString(SendMessageRequestDto.serializer(), request))

    fun sendTyping(conversationId: String, typing: Boolean): Boolean =
        send(RealtimeDestinations.typing(conversationId), json.encodeToString(TypingRequest.serializer(), TypingRequest(typing)))

    fun markRead(conversationId: String, lastReadMessageId: String?): Boolean =
        send(RealtimeDestinations.read(conversationId), json.encodeToString(ReadRequest.serializer(), ReadRequest(lastReadMessageId)))

    fun markDelivered(conversationId: String, lastMessageId: String?): Boolean =
        send(RealtimeDestinations.delivered(conversationId), json.encodeToString(DeliveredRequest.serializer(), DeliveredRequest(lastMessageId)))

    val watches = RealtimeWatchRegistry { posts, reels -> watch(posts, reels) }

    fun watch(posts: List<String>, reels: List<String>): Boolean =
        send(RealtimeDestinations.WATCH, json.encodeToString(WatchRequest.serializer(), WatchRequest(posts, reels)))

    /** Drops the current socket and connects again at once, after a network switch. */
    fun reconnectNow() {
        scope.launch {
            if (connectionJob?.isActive != true) return@launch
            stop()
            start()
        }
    }

    private fun start() {
        if (connectionJob?.isActive == true) return
        connectionJob = scope.launch { connectLoop() }
    }

    private fun stop() {
        connectionJob?.cancel()
        connectionJob = null
        closeSocket()
        attempt = 0
    }

    private suspend fun connectLoop() {
        while (true) {
            val closed = CompletableDeferred<Unit>()
            val opened = openSocket(closed)
            if (opened) {
                closed.await()
            }
            closeSocket()
            attempt++
            delay(backoffMs(attempt))
        }
    }

    private suspend fun openSocket(closed: CompletableDeferred<Unit>): Boolean {
        val token = try {
            withTimeoutOrNull(TOKEN_TIMEOUT_MS) { tokenProvider.getIdToken(forceRefresh = forceTokenRefresh) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return false
        forceTokenRefresh = false
        _state.value = RealtimeConnectionState.CONNECTING
        val request = Request.Builder().url(socketUrl).build()
        socket = client.newWebSocket(request, Listener(token, closed))
        return true
    }

    private fun closeSocket() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        socket?.let { current ->
            runCatching { current.send(StompCodec.encode(StompFrame(StompFrame.DISCONNECT))) }
            current.close(NORMAL_CLOSURE, null)
        }
        socket = null
        _state.value = RealtimeConnectionState.DISCONNECTED
    }

    private fun startHeartbeat(webSocket: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        if (intervalMs <= 0) return
        heartbeatJob = scope.launch {
            while (true) {
                delay(intervalMs)
                webSocket.send(StompCodec.HEARTBEAT)
            }
        }
    }

    private inner class Listener(
        private val token: String,
        private val closed: CompletableDeferred<Unit>
    ) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            val connect = StompFrame(
                command = StompFrame.CONNECT,
                headers = mapOf(
                    "accept-version" to "1.2",
                    "host" to (socketUrl.toHttpUrlOrNull()?.host ?: "zolie"),
                    "heart-beat" to "$HEARTBEAT_MS,$HEARTBEAT_MS",
                    "Authorization" to "Bearer $token"
                )
            )
            webSocket.send(StompCodec.encode(connect))
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            StompCodec.decode(text).forEach { frame -> handleFrame(webSocket, frame) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
            closed.complete(Unit)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            closed.complete(Unit)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            closed.complete(Unit)
        }

        private fun handleFrame(webSocket: WebSocket, frame: StompFrame) {
            when (frame.command) {
                StompFrame.CONNECTED -> {
                    attempt = 0
                    _state.value = RealtimeConnectionState.CONNECTED
                    RealtimeQueues.ALL.forEach { destination ->
                        val subscribe = StompFrame(
                            command = StompFrame.SUBSCRIBE,
                            headers = mapOf("id" to "sub-${UUID.randomUUID()}", "destination" to destination)
                        )
                        webSocket.send(StompCodec.encode(subscribe))
                    }
                    watches.resend()
                    startHeartbeat(webSocket, negotiatedHeartbeat(frame.header("heart-beat")))
                }
                StompFrame.MESSAGE -> {
                    val destination = frame.header("destination") ?: return
                    _events.tryEmit(mapper.map(destination, frame.body))
                }
                StompFrame.ERROR -> {
                    val message = frame.header("message").orEmpty() + " " + frame.body
                    if (AUTH_ERRORS.any { message.contains(it) }) forceTokenRefresh = true
                    webSocket.close(NORMAL_CLOSURE, null)
                    closed.complete(Unit)
                }
            }
        }
    }

    companion object {
        private const val PING_INTERVAL_S = 25L
        private const val NORMAL_CLOSURE = 1000
        private const val HEARTBEAT_MS = 20_000L
        private const val TOKEN_TIMEOUT_MS = 10_000L
        private const val MAX_BACKOFF_MS = 30_000L
        private val AUTH_ERRORS = listOf("AUTH_REQUIRED", "INVALID_TOKEN")

        fun backoffMs(attempt: Int): Long {
            val base = min(MAX_BACKOFF_MS, 1_000L shl min(attempt, 5))
            return base / 2 + Random.nextLong(base / 2 + 1)
        }

        fun negotiatedHeartbeat(serverHeader: String?): Long {
            val serverWants = serverHeader?.split(',')?.getOrNull(1)?.trim()?.toLongOrNull() ?: return 0L
            if (serverWants == 0L) return 0L
            return maxOf(HEARTBEAT_MS, serverWants)
        }

        fun socketUrlFor(apiBaseUrl: String): String {
            val url = apiBaseUrl.toHttpUrlOrNull() ?: return apiBaseUrl
            val scheme = if (url.isHttps) "wss" else "ws"
            val port = if (url.port == okhttp3.HttpUrl.defaultPort(url.scheme)) "" else ":${url.port}"
            return "$scheme://${url.host}$port/ws"
        }
    }
}
