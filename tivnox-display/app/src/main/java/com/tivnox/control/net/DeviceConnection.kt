package com.tivnox.control.net

import com.tivnox.control.diag.DisplayLog
import com.tivnox.control.protocol.ApplyResult
import com.tivnox.control.protocol.Deadlines
import com.tivnox.control.protocol.DeviceState
import com.tivnox.control.security.TokenStore
import com.tivnox.control.session.SessionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Pairing poll and the device WebSocket. Backoff is 1s, doubling to 60s, plus jitter.
 * Cleartext is blocked by the network security config except the debug build, and then only on a private LAN host.
 */
class DeviceConnection(
    private val store: TokenStore,
    private val engine: SessionEngine,
    private val identity: DeviceIdentity,
    private val onUi: (code: String?, expiresAt: String?, state: DeviceState) -> Unit,
    private val onPermissionMissing: () -> Boolean,
    private val onLink: (online: Boolean) -> Unit = {},
    private val pendingLocalRelease: () -> Boolean = { false },
    private val consumeLocalRelease: () -> Boolean = { false },
    private val healthPayload: () -> String? = { null },
    private val baseUrl: String = "https://localhost",
    private val allowCleartextLan: Boolean = false,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(Dispatchers.IO)
    private var job: Job? = null
    private var socket: WebSocket? = null
    private var attempt = 0
    @Volatile var online: Boolean = false
        private set

    fun start() {
        if (!allowedUrl(baseUrl)) {
            DisplayLog.e("server url rejected")
            return
        }
        DisplayLog.i("connection start")
        job = scope.launch {
            val token = try {
                store.read()
            } catch (error: Exception) {
                DisplayLog.e("token read failed", error)
                null
            }
            if (token.isNullOrBlank()) {
                pair()
            } else {
                connect(token)
            }
        }
    }

    fun reportState() {
        val webSocket = socket ?: return
        if (!online) {
            return
        }
        val session = engine.deadlines?.sessionId?.let { "\"$it\"" } ?: "null"
        webSocket.send(frame("state", """{"state":"${engine.state.name}","session_id":$session,"ts":"${java.time.Instant.now()}"}"""))
    }

    fun reportEvent(name: String) {
        val webSocket = socket ?: return
        if (!online) {
            return
        }
        webSocket.send(frame("event", """{"name":"$name"}"""))
    }

    fun stop() {
        job?.cancel()
        socket?.close(1000, null)
        mark(false)
    }

    fun serverReachable(): Boolean {
        if (!allowedUrl(baseUrl)) {
            return false
        }
        return try {
            val request = Request.Builder().url("$baseUrl/actuator/health").get().build()
            http.newCall(request).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun pair() {
        try {
            pairOnce()
        } catch (error: Exception) {
            DisplayLog.e("pairing failed", error)
            delay(backoff())
            pair()
        }
    }

    private suspend fun pairOnce() {
        val installation = identity.installationId
        val body = """{"installation_id":"$installation","platform":"android","app_version":"1.1.0","capabilities":["overlay","mute","local_timer"]}"""
        val request = Request.Builder()
            .url("$baseUrl/api/v1/device/pairing/requests")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val created = http.newCall(request).execute()
        if (!created.isSuccessful) {
            DisplayLog.i("pairing request refused")
            delay(backoff())
            pair()
            return
        }
        val createdBody = created.body?.string() ?: return
        val payload = json.parseToJsonElement(createdBody).jsonObject
        val id = payload.getValue("pairing_request_id").jsonPrimitive.content
        val code = payload.getValue("code").jsonPrimitive.content
        val secret = payload.getValue("poll_secret").jsonPrimitive.content
        val expires = payload["expires_at"]?.jsonPrimitive?.content
        DisplayLog.i("pairing code ready")
        onUi(code, expires, DeviceState.LOCKED)
        while (true) {
            delay(3_000)
            val poll = Request.Builder()
                .url("$baseUrl/api/v1/device/pairing/requests/$id")
                .header("X-Poll-Secret", secret)
                .build()
            val response = http.newCall(poll).execute()
            if (!response.isSuccessful) {
                continue
            }
            val pollBody = response.body?.string() ?: continue
            val result = json.parseToJsonElement(pollBody).jsonObject
            val token = result["device_token"]?.jsonPrimitive?.content
            if (!token.isNullOrBlank()) {
                store.write(token)
                identity.paired(
                    result["device_id"]?.jsonPrimitive?.content.orEmpty(),
                    result["station_name"]?.jsonPrimitive?.content.orEmpty(),
                )
                engine.markNewlyPaired()
                DisplayLog.i("paired released")
                onUi(null, null, DeviceState.RELEASED)
                connect(token)
                return
            }
        }
    }

    private fun connect(token: String) {
        val ws = baseUrl.replaceFirst("https", "wss").replaceFirst("http", "ws") + "/ws/device"
        val request = Request.Builder()
            .url(ws)
            .header("Authorization", "Bearer $token")
            .build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                attempt = 0
                mark(true)
                val session = engine.deadlines?.sessionId?.let { "\"$it\"" } ?: "null"
                webSocket.send(frame("hello", """{"device_id":"${identity.deviceId}","app_version":"1.1.0","capabilities":["overlay","mute","local_timer"],"state":"${engine.state.name}","session":$session}"""))
                scope.launch {
                    while (socket == webSocket) {
                        delay(20_000)
                        webSocket.send(frame("heartbeat", "{}"))
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val envelope = json.parseToJsonElement(text).jsonObject
                val type = envelope.getValue("type").jsonPrimitive.content
                val id = envelope["id"]?.jsonPrimitive?.content ?: return
                val payload = envelope["payload"]?.jsonObject ?: return
                if (type == "hello_ack") {
                    payload["server_time"]?.jsonPrimitive?.content?.let { engine.anchor(java.time.Instant.parse(it)) }
                    val serverState = parseState(payload["state"]?.jsonPrimitive?.content)
                    engine.syncFromServer(serverState, deadlinesFrom(payload["session"]?.toString(), payload))
                    if (consumeLocalRelease()) {
                        webSocket.send(frame("event", """{"name":"local_release"}"""))
                    }
                    healthPayload()?.let { webSocket.send(frame("event", it)) }
                    onUi(null, null, engine.state)
                    return
                }
                if (type == "cmd") {
                    val cmd = payload["cmd"]?.jsonPrimitive?.content ?: return
                    val deadlines = deadlinesFrom(null, payload)
                    val serverState = parseState(payload["state"]?.jsonPrimitive?.content)
                    val result = engine.apply(id, cmd, deadlines, payload["reason"]?.jsonPrimitive?.content, serverState)
                    if (result == ApplyResult.APPLIED && onPermissionMissing() && cmd == "SESSION_START") {
                        webSocket.send(frame("event", """{"name":"permission_missing"}"""))
                    }
                    if (cmd == "UNPAIR" && result == ApplyResult.APPLIED) {
                        store.clear()
                        identity.clear()
                    }
                    webSocket.send(frame("ack", """{"ref":"$id","result":"$result"}"""))
                    webSocket.send(frame("state", """{"state":"${engine.state.name}","session_id":${engine.deadlines?.sessionId?.let { "\"$it\"" } ?: "null"},"ts":"${java.time.Instant.now()}"}"""))
                    onUi(null, null, engine.state)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                mark(false)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                mark(false)
                scope.launch {
                    delay(backoff())
                    connect(token)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                mark(false)
                if (response?.code == 401) {
                    store.clear()
                    scope.launch { pair() }
                    return
                }
                scope.launch {
                    delay(backoff())
                    connect(token)
                }
            }
        })
    }

    private fun deadlinesFrom(sessionJson: String?, payload: kotlinx.serialization.json.JsonObject): Deadlines? {
        val session = payload["session"]?.let { element ->
            if (element.toString() == "null") null else runCatching { element.jsonObject }.getOrNull()
        }
        val source = session ?: payload
        val sessionId = source["session_id"]?.jsonPrimitive?.content ?: source["id"]?.jsonPrimitive?.content ?: return null
        val paid = source["paid_end_at"]?.jsonPrimitive?.content ?: return null
        val lock = source["lock_at"]?.jsonPrimitive?.content ?: return null
        val start = source["start_at"]?.jsonPrimitive?.content ?: engine.deadlines?.startAt ?: paid
        return Deadlines(sessionId, start, paid, lock)
    }

    private fun parseState(raw: String?): DeviceState? {
        if (raw.isNullOrBlank()) {
            return null
        }
        return runCatching { DeviceState.valueOf(raw) }.getOrNull()
    }

    private fun mark(value: Boolean) {
        online = value
        onLink(value)
    }

    private fun allowedUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme == "https") {
            return true
        }
        if (uri.scheme != "http" || !allowCleartextLan) {
            return false
        }
        val host = uri.host ?: return false
        return host == "localhost" || host == "127.0.0.1" || host.startsWith("10.") || host.startsWith("192.168.")
            || host.startsWith("172.16.") || host.startsWith("172.17.") || host.startsWith("172.18.")
            || host.startsWith("172.19.") || host.startsWith("172.20.") || host.startsWith("172.21.")
            || host.startsWith("172.22.") || host.startsWith("172.23.") || host.startsWith("172.24.")
            || host.startsWith("172.25.") || host.startsWith("172.26.") || host.startsWith("172.27.")
            || host.startsWith("172.28.") || host.startsWith("172.29.") || host.startsWith("172.30.")
            || host.startsWith("172.31.")
    }

    private fun frame(type: String, payload: String): String {
        return """{"v":1,"type":"$type","id":"${UUID.randomUUID()}","ts":"${java.time.Instant.now()}","payload":$payload}"""
    }

    private fun backoff(): Long {
        attempt += 1
        val base = (1000L shl (attempt - 1).coerceAtMost(6)).coerceAtMost(60_000L)
        return base + Random.nextLong(0, 250)
    }
}
