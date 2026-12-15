package com.tivnox.control.net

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
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Pairing poll and the device WebSocket. Backoff is 1s, doubling to 60s, plus jitter.
 * Cleartext is blocked by the network security config, so the base URL must be https.
 */
class DeviceConnection(
    private val store: TokenStore,
    private val engine: SessionEngine,
    private val identity: DeviceIdentity,
    private val onUi: (code: String?, expiresAt: String?, state: DeviceState) -> Unit,
    private val onPermissionMissing: () -> Boolean,
    private val baseUrl: String = "https://localhost",
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(Dispatchers.IO)
    private var job: Job? = null
    private var socket: WebSocket? = null
    private var attempt = 0

    fun start() {
        job = scope.launch {
            val token = store.read()
            if (token.isNullOrBlank()) {
                pair()
            } else {
                connect(token)
            }
        }
    }

    fun stop() {
        job?.cancel()
        socket?.close(1000, null)
    }

    private suspend fun pair() {
        val installation = identity.installationId
        val body = """{"installation_id":"$installation","platform":"android","app_version":"0.1.0","capabilities":["overlay","mute","local_timer"]}"""
        val request = Request.Builder()
            .url("$baseUrl/api/v1/device/pairing/requests")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val created = http.newCall(request).execute()
        if (!created.isSuccessful) {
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
                onUi(null, null, DeviceState.LOCKED)
                connect(token)
                return
            }
        }
    }

    private fun connect(token: String) {
        val request = Request.Builder()
            .url(baseUrl.replaceFirst("https", "wss").replaceFirst("http", "ws") + "/ws/device")
            .header("Authorization", "Bearer $token")
            .build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                attempt = 0
                val session = engine.deadlines?.sessionId?.let { "\"$it\"" } ?: "null"
                webSocket.send(frame("hello", """{"device_id":"${identity.deviceId}","app_version":"0.1.0","capabilities":["overlay","mute","local_timer"],"state":"${engine.state.name}","session":$session}"""))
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
                    engine.tick()
                    onUi(null, null, engine.state)
                    return
                }
                if (type == "cmd") {
                    val cmd = payload["cmd"]?.jsonPrimitive?.content ?: return
                    val deadlines = if (payload["start_at"] == null && cmd != "SESSION_EXTEND") {
                        null
                    } else if (payload["paid_end_at"] != null && payload["lock_at"] != null && payload["session_id"] != null) {
                        Deadlines(
                            payload.getValue("session_id").jsonPrimitive.content,
                            payload["start_at"]?.jsonPrimitive?.content ?: engine.deadlines?.startAt ?: payload.getValue("paid_end_at").jsonPrimitive.content,
                            payload.getValue("paid_end_at").jsonPrimitive.content,
                            payload.getValue("lock_at").jsonPrimitive.content,
                        )
                    } else {
                        null
                    }
                    val result = engine.apply(id, cmd, deadlines, payload["reason"]?.jsonPrimitive?.content)
                    if (result == ApplyResult.APPLIED && onPermissionMissing() && cmd == "SESSION_START") {
                        webSocket.send(frame("event", """{"name":"permission_missing"}"""))
                    }
                    if (cmd == "UNPAIR" && result == ApplyResult.APPLIED) {
                        store.clear()
                        identity.clear()
                    }
                    webSocket.send(frame("ack", """{"ref":"$id","result":"$result"}"""))
                    onUi(null, null, engine.state)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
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

    private fun frame(type: String, payload: String): String {
        return """{"v":1,"type":"$type","id":"${UUID.randomUUID()}","ts":"${java.time.Instant.now()}","payload":$payload}"""
    }

    private fun backoff(): Long {
        attempt += 1
        val base = (1000L shl (attempt - 1).coerceAtMost(6)).coerceAtMost(60_000L)
        return base + Random.nextLong(0, 250)
    }
}
