package com.oabdullo.launcher.feature.hvac

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * HVAC strip state + actions.
 *
 * Every tap updates the UI immediately (an optimistic overlay on top of the
 * VHAL state) and writes to the VHAL on a background dispatcher, so the strip
 * reacts instantly even though CarPropertyManager calls are binder IPC. The
 * overlay is dropped shortly after the last tap, once the VHAL has echoed the
 * new values back, so the VHAL stays the source of truth.
 */
@HiltViewModel
class HvacViewModel @Inject constructor(
    private val repo: HvacRepository,
) : ViewModel() {

    private val vhal: StateFlow<HvacState> = repo.observe()
        .stateIn(viewModelScope, SharingStarted.Eagerly, HvacState())

    private val optimistic = MutableStateFlow<HvacState?>(null)
    private var clearOptimistic: Job? = null

    val state: StateFlow<HvacState> = combine(vhal, optimistic) { v, o -> o ?: v }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HvacState())

    private val current: HvacState get() = optimistic.value ?: vhal.value

    fun driverTempUp() = stepTemp(driver = true, +1)
    fun driverTempDown() = stepTemp(driver = true, -1)
    fun passengerTempUp() = stepTemp(driver = false, +1)
    fun passengerTempDown() = stepTemp(driver = false, -1)

    fun fanUp() = setFan(current.fanSpeed + 1)
    fun fanDown() = setFan(current.fanSpeed - 1)

    fun toggleAuto() = current.let { s -> apply(s.copy(autoOn = !s.autoOn)) { repo.setAuto(!s.autoOn) } }
    fun toggleAc() = current.let { s -> apply(s.copy(acOn = !s.acOn)) { repo.setAc(!s.acOn) } }
    fun toggleSync() = current.let { s -> apply(s.copy(syncOn = !s.syncOn)) { repo.setSync(!s.syncOn) } }
    fun toggleFrontDefrost() = current.let { s -> apply(s.copy(defrosterFront = !s.defrosterFront)) { repo.setFrontDefrost(!s.defrosterFront) } }
    fun toggleRearDefrost() = current.let { s -> apply(s.copy(defrosterRear = !s.defrosterRear)) { repo.setRearDefrost(!s.defrosterRear) } }

    /** Seat heat cycles off -> 1 -> ... -> max -> off. */
    fun cycleDriverSeatHeat() = current.let { s ->
        val next = nextSeatLevel(s.driverSeatHeatLevel, s.seatLevelMax)
        apply(s.copy(driverSeatHeatLevel = next)) { repo.setDriverSeat(next) }
    }

    fun cyclePassengerSeatHeat() = current.let { s ->
        val next = nextSeatLevel(s.passengerSeatHeatLevel, s.seatLevelMax)
        apply(s.copy(passengerSeatHeatLevel = next)) { repo.setPassengerSeat(next) }
    }

    private fun setFan(level: Int) {
        val s = current
        val next = level.coerceIn(s.fanSpeedMin, s.fanSpeedMax)
        if (next == s.fanSpeed) return
        apply(s.copy(fanSpeed = next)) { repo.setFan(next) }
    }

    /**
     * One step = 1 degree in the display unit. In Fahrenheit we target the
     * next whole °F and convert, so every tap visibly changes the number
     * (a fixed 0.5 °C step is 0.9 °F and sometimes rounds to the same °F).
     */
    private fun stepTemp(driver: Boolean, direction: Int) {
        val s = current
        val now = if (driver) s.driverTempC else s.passengerTempC
        val next = if (s.displayUnitFahrenheit) {
            val f = (now * 9f / 5f + 32f).roundToInt() + direction
            (f - 32f) * 5f / 9f
        } else {
            now + direction * HvacRepository.TEMP_STEP_C
        }.coerceIn(s.minTempC, s.maxTempC)
        // With SYNC on, the driver's setting is applied to the passenger too.
        val both = driver && s.syncOn
        val updated = when {
            both -> s.copy(driverTempC = next, passengerTempC = next)
            driver -> s.copy(driverTempC = next)
            else -> s.copy(passengerTempC = next)
        }
        apply(updated) {
            if (driver) repo.setDriverTemp(next) else repo.setPassengerTemp(next)
            if (both) repo.setPassengerTemp(next)
        }
    }

    private fun nextSeatLevel(level: Int, max: Int) = if (level >= max || level < 0) 0 else level + 1

    private fun apply(updated: HvacState, write: () -> Unit) {
        optimistic.value = updated
        viewModelScope.launch(Dispatchers.Default) { write() }
        clearOptimistic?.cancel()
        clearOptimistic = viewModelScope.launch {
            delay(OPTIMISTIC_HOLD_MS)
            optimistic.value = null
        }
    }

    private companion object {
        /** Long enough for the VHAL to echo the change back. */
        const val OPTIMISTIC_HOLD_MS = 1_500L
    }
}
