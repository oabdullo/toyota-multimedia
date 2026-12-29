package com.oabdullo.launcher.remote

import android.util.Log
import com.oabdullo.launcher.core.connect.ConnectedServicesClient
import com.oabdullo.launcher.core.connect.RemoteCommand
import com.oabdullo.launcher.feature.ev.EvRepository
import com.oabdullo.launcher.feature.hvac.HvacRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** A short message shown on the head unit when a remote command arrives. */
data class RemoteBanner(val title: String, val detail: String, val success: Boolean)

/**
 * Executes Remote Connect commands pushed from the cloud on the vehicle, then
 * acknowledges them so the phone app / dashboard shows the outcome.
 *
 * Climate and EV commands are applied through the same VHAL repositories the
 * HVAC strip and EV screen use (CONTROL_CAR_CLIMATE / CONTROL_CAR_ENERGY).
 * "Send destination" needs no vehicle action: the route arrives with the next
 * vehicle update and the Navigation widget shows it.
 */
@Singleton
class RemoteCommandHandler @Inject constructor(
    private val connected: ConnectedServicesClient,
    private val hvac: HvacRepository,
    private val ev: EvRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _banner = MutableStateFlow<RemoteBanner?>(null)
    /** Latest command banner for the UI; cleared after a few seconds. */
    val banner: StateFlow<RemoteBanner?> = _banner.asStateFlow()
    private var clearBanner: Job? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            connected.commands.collect { cmd ->
                val (ok, message) = runCatching { execute(cmd) }
                    .getOrElse { false to "Error: ${it.message}" }
                Log.i(TAG, "Remote command ${cmd.id} ${cmd.type}: ${if (ok) "done" else "failed"} ($message)")
                connected.ack(cmd, ok, message)
                show(RemoteBanner(if (ok) cmd.label else "${cmd.label} failed", message, ok))
            }
        }
    }

    private fun execute(cmd: RemoteCommand): Pair<Boolean, String> = when (cmd.type) {
        "precondition_on" -> {
            val tempF = cmd.params.optDouble("temp_f", 72.0)
            val tempC = ((tempF - 32) * 5 / 9).toFloat()
            val ok = listOf(
                hvac.setPower(true),
                hvac.setAuto(true),
                hvac.setAc(true),
                hvac.setDriverTemp(tempC),
                hvac.setPassengerTemp(tempC),
            ).all { it }
            ok to if (ok) "Cabin climate on, ${tempF.roundToInt()}°F" else "Climate control unavailable"
        }
        "precondition_off" -> {
            val ok = hvac.setPower(false)
            ok to if (ok) "Cabin climate off" else "Climate control unavailable"
        }
        "charge_start" -> {
            val ok = ev.setCharging(true)
            ok to if (ok) "Charging started" else "Charging control unavailable"
        }
        "charge_stop" -> {
            val ok = ev.setCharging(false)
            ok to if (ok) "Charging stopped" else "Charging control unavailable"
        }
        "set_charge_limit" -> {
            // VHAL accepts 20/40/60/80/100 (EV_CHARGE_PERCENT_LIMIT configArray).
            val pct = ((cmd.params.optDouble("percent", 80.0) / 20).roundToInt() * 20).coerceIn(20, 100)
            val ok = ev.setChargeLimit(pct.toFloat())
            ok to if (ok) "Charge limit set to $pct%" else "Charging control unavailable"
        }
        "send_destination" -> true to "New destination: ${cmd.params.optString("name", "destination")}"
        else -> false to "Unsupported command"
    }

    private fun show(banner: RemoteBanner) {
        _banner.value = banner
        clearBanner?.cancel()
        clearBanner = scope.launch {
            delay(BANNER_MS)
            _banner.value = null
        }
    }

    private companion object {
        const val TAG = "RemoteCommands"
        const val BANNER_MS = 6_000L
    }
}
