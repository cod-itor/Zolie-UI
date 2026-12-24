package com.zolie.app.core.realtime

data class StompFrame(
    val command: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String = ""
) {
    fun header(name: String): String? = headers[name]

    companion object {
        const val CONNECT = "CONNECT"
        const val CONNECTED = "CONNECTED"
        const val SUBSCRIBE = "SUBSCRIBE"
        const val UNSUBSCRIBE = "UNSUBSCRIBE"
        const val SEND = "SEND"
        const val MESSAGE = "MESSAGE"
        const val ERROR = "ERROR"
        const val RECEIPT = "RECEIPT"
        const val DISCONNECT = "DISCONNECT"
    }
}

object StompCodec {
    private const val NULL = '\u0000'
    const val HEARTBEAT = "\n"

    fun encode(frame: StompFrame): String = buildString {
        append(frame.command).append('\n')
        frame.headers.forEach { (name, value) ->
            append(escape(name, frame.command)).append(':').append(escape(value, frame.command)).append('\n')
        }
        append('\n')
        append(frame.body)
        append(NULL)
    }

    fun decode(raw: String): List<StompFrame> {
        val frames = mutableListOf<StompFrame>()
        raw.split(NULL).forEach { chunk ->
            val trimmed = chunk.trimStart('\r', '\n')
            if (trimmed.isEmpty()) return@forEach
            decodeOne(trimmed)?.let(frames::add)
        }
        return frames
    }

    private fun decodeOne(chunk: String): StompFrame? {
        val normalized = chunk.replace("\r\n", "\n")
        val headerEnd = normalized.indexOf("\n\n")
        val head = if (headerEnd >= 0) normalized.substring(0, headerEnd) else normalized
        val body = if (headerEnd >= 0) normalized.substring(headerEnd + 2) else ""
        val lines = head.split('\n')
        val command = lines.firstOrNull()?.trim().orEmpty()
        if (command.isEmpty()) return null
        val headers = linkedMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = unescape(line.substring(0, colon), command)
                if (name !in headers) headers[name] = unescape(line.substring(colon + 1), command)
            }
        }
        return StompFrame(command, headers, body)
    }

    private fun escape(value: String, command: String): String =
        if (command == StompFrame.CONNECT) value
        else value.replace("\\", "\\\\").replace("\n", "\\n").replace(":", "\\c").replace("\r", "\\r")

    private fun unescape(value: String, command: String): String {
        if (command == StompFrame.CONNECTED) return value
        val out = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '\\' && index + 1 < value.length) {
                when (value[index + 1]) {
                    'n' -> out.append('\n')
                    'c' -> out.append(':')
                    'r' -> out.append('\r')
                    '\\' -> out.append('\\')
                    else -> out.append(value[index + 1])
                }
                index += 2
            } else {
                out.append(char)
                index++
            }
        }
        return out.toString()
    }
}
