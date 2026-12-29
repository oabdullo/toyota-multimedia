package com.oabdullo.launcher.core.connect

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Head unit's link to the (mock) Toyota connected-services backend.
 *
 * Keeps one WebSocket to `<backend>/ws/head-unit` open, reconnecting with
 * backoff, and exposes:
 *  - [vehicle]: the cloud's view of the car (position, navigation, weather),
 *    or null while offline or stale, so every consumer falls back to its
 *    built-in behaviour when the backend is unreachable;
 *  - [commands]: Remote Connect commands to execute, acknowledged with [ack].
 *
 * Backend URL: BuildConfig.BACKEND_URL (Gradle property `toyota.backendUrl`).
 */
@Singleton
class ConnectedServicesClient @Inject constructor() {

    val baseUrl: String = BuildConfig.BACKEND_URL.trimEnd('/')

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val _vehicle = MutableStateFlow<CloudVehicleState?>(null)
    val vehicle: StateFlow<CloudVehicleState?> = _vehicle.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _commands = MutableSharedFlow<RemoteCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<RemoteCommand> = _commands.asSharedFlow()

    @Volatile private var socket: WebSocket? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch { connectLoop() }
        scope.launch { staleWatchdog() }
    }

    /** Report a command's outcome back to the cloud (shown in the dashboard/app). */
    fun ack(command: RemoteCommand, success: Boolean, message: String) {
        val msg = JSONObject()
            .put("type", "ack")
            .put("id", command.id)
            .put("status", if (success) "done" else "failed")
            .put("message", message)
        socket?.send(msg.toString())
    }

    private suspend fun connectLoop() {
        var backoffMs = 1_000L
        while (scope.isActive) {
            val closed = kotlinx.coroutines.CompletableDeferred<Unit>()
            val request = Request.Builder().url("${wsUrl()}/ws/head-unit").build()
            socket = http.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    Log.i(TAG, "Connected to $baseUrl")
                    _connected.value = true
                    backoffMs = 1_000L
                }

                override fun onMessage(webSocket: WebSocket, text: String) = handle(text)

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    closed.complete(Unit)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (_connected.value) Log.i(TAG, "Backend connection lost: ${t.message}")
                    closed.complete(Unit)
                }
            })
            closed.await()
            _connected.value = false
            _vehicle.value = null
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
        }
    }

    private fun handle(text: String) {
        try {
            val msg = JSONObject(text)
            val data = msg.optJSONObject("data") ?: return
            when (msg.optString("type")) {
                "vehicle" -> _vehicle.value = ConnectedJson.vehicle(data, System.currentTimeMillis())
                "remote_command" -> _commands.tryEmit(ConnectedJson.command(data))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Bad message from backend", t)
        }
    }

    /** Drop the cloud state if updates stop (backend hung, Wi-Fi gone) without a socket error. */
    private suspend fun staleWatchdog() {
        while (scope.isActive) {
            delay(2_000)
            val v = _vehicle.value ?: continue
            if (System.currentTimeMillis() - v.receivedAtMs > STALE_MS) _vehicle.value = null
        }
    }

    private fun wsUrl() = baseUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")

    private companion object {
        const val TAG = "ConnectedServices"
        const val STALE_MS = 10_000L
    }
}
