package com.oabdullo.companion

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Backend reachability plus the latest vehicle snapshot (kept while briefly offline). */
data class VehicleSnapshot(val vehicle: Vehicle?, val backendOnline: Boolean)

/**
 * State for the companion app. Guest mode skips the Toyota account sign-in
 * and talks straight to the dev backend whose URL is kept in preferences.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class CompanionViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("companion", Context.MODE_PRIVATE)

    private val _guest = MutableStateFlow(prefs.getBoolean(KEY_GUEST, false))
    val guest: StateFlow<Boolean> = _guest.asStateFlow()

    private val _backendUrl = MutableStateFlow(prefs.getString(KEY_URL, null) ?: BuildConfig.BACKEND_URL)
    val backendUrl: StateFlow<String> = _backendUrl.asStateFlow()

    private val api: StateFlow<CompanionApi> = _backendUrl.map { CompanionApi(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CompanionApi(_backendUrl.value))

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** One-off messages for a snackbar ("Sent to car", errors). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val vehicle: StateFlow<VehicleSnapshot> = combine(_guest, api) { g, a -> g to a }
        .flatMapLatest { (g, a) -> if (g) pollVehicle(a) else flowOf(VehicleSnapshot(null, false)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleSnapshot(null, true))

    val commands: StateFlow<List<Command>> = combine(_guest, api) { g, a -> g to a }
        .flatMapLatest { (g, a) -> if (g) poll(1_500) { a.commands() } else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery = MutableStateFlow("")
    val searchResults: StateFlow<List<Place>> = combine(searchQuery.debounce(350), api) { q, a -> q to a }
        .mapLatest { (q, a) -> searchWithRetry(a, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun continueAsGuest(url: String) {
        setBackendUrl(url)
        _guest.value = true
        prefs.edit().putBoolean(KEY_GUEST, true).apply()
    }

    fun exitGuest() {
        _guest.value = false
        prefs.edit().putBoolean(KEY_GUEST, false).apply()
    }

    fun setBackendUrl(url: String) {
        val clean = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }
        _backendUrl.value = clean
        prefs.edit().putString(KEY_URL, clean).apply()
    }

    // ---- Remote Connect
    fun startClimate(tempF: Int) = send("Climate start sent", "precondition_on", JSONObject().put("temp_f", tempF))
    fun stopClimate() = send("Climate stop sent", "precondition_off")
    fun startCharging() = send("Start charging sent", "charge_start")
    fun stopCharging() = send("Stop charging sent", "charge_stop")
    fun setChargeLimit(percent: Int) = send("Charge limit sent", "set_charge_limit", JSONObject().put("percent", percent))

    // ---- Drive Connect
    fun sendToCar(place: Place) = action("Sent ${place.name} to your car") { it.sendDestination(place) }
    fun clearTrip() = action("Trip cleared") { it.clearTrip() }

    // ---- Demo scenario (simulated car)
    fun simDrive() = action("Simulated drive started") { it.simDrive() }
    fun simStop() = action("Simulated drive paused") { it.simStop() }

    private fun send(done: String, type: String, params: JSONObject = JSONObject()) =
        action(done) { it.sendCommand(type, params) }

    private fun action(done: String, block: suspend (CompanionApi) -> Unit) {
        viewModelScope.launch {
            try {
                block(api.value)
                _messages.emit(done)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit("Couldn't reach the car service: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    /** Retry a failed search a few times (e.g. network not up yet when the app starts). */
    private suspend fun searchWithRetry(a: CompanionApi, q: String): List<Place> {
        repeat(4) { attempt ->
            runCatching { return a.places(q) }
            delay(1_000L * (attempt + 1))
        }
        return emptyList()
    }

    private fun pollVehicle(a: CompanionApi): Flow<VehicleSnapshot> = flow {
        var last: Vehicle? = null
        while (true) {
            val v = runCatching { a.vehicle() }.getOrNull()
            if (v != null) last = v
            emit(VehicleSnapshot(last, backendOnline = v != null))
            delay(1_000)
        }
    }

    private fun <T> poll(periodMs: Long, fetch: suspend () -> T): Flow<T> = flow {
        while (true) {
            runCatching { fetch() }.getOrNull()?.let { emit(it) }
            delay(periodMs)
        }
    }

    private companion object {
        const val KEY_GUEST = "guest"
        const val KEY_URL = "backend_url"
    }
}
