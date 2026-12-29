package com.oabdullo.launcher.feature.ev

import com.oabdullo.launcher.core.car.CarPropertyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VHAL property IDs for the EV domain (values from VehiclePropertyIds /
 * EvChargeState in AOSP 14; declared here so the module does not depend on
 * which constants the SDK's android.car stub happens to expose).
 */
internal object EvProps {
    const val EV_BATTERY_LEVEL = 0x11600309                    // float, Wh
    const val INFO_EV_BATTERY_CAPACITY = 0x11600106            // float, Wh
    const val RANGE_REMAINING = 0x11600308                     // float, meters
    const val EV_CHARGE_PORT_OPEN = 0x1120030a                 // bool, writable
    const val EV_CHARGE_PORT_CONNECTED = 0x1120030b            // bool
    const val EV_BATTERY_INSTANTANEOUS_CHARGE_RATE = 0x1160030c // float, mW
    const val EV_CHARGE_PERCENT_LIMIT = 0x11600f40             // float, %, writable
    const val EV_CHARGE_STATE = 0x11400f41                     // int, EvChargeState
    const val EV_CHARGE_SWITCH = 0x11200f42                    // bool, writable
    const val EV_CHARGE_TIME_REMAINING = 0x11400f43            // int, seconds
}

/** EvChargeState values. */
enum class ChargeState(val label: String) {
    UNKNOWN("Unknown"),
    CHARGING("Charging"),
    FULLY_CHARGED("Fully charged"),
    NOT_CHARGING("Not charging"),
    ERROR("Charging error");

    companion object {
        fun from(v: Int) = entries.getOrElse(v) { UNKNOWN }
    }
}

data class EvState(
    val available: Boolean = false,
    val batteryWh: Float = 0f,
    val capacityWh: Float = 0f,
    val rangeMeters: Float = 0f,
    val chargeLimitPercent: Float = 100f,
    val chargingEnabled: Boolean = false,
    val chargeState: ChargeState = ChargeState.UNKNOWN,
    val timeRemainingSec: Int = 0,
    val chargeRateMw: Float = 0f,
    val portOpen: Boolean = false,
    val portConnected: Boolean = false,
) {
    val stateOfChargePercent: Int
        get() = if (capacityWh > 0f) ((batteryWh / capacityWh) * 100f).toInt().coerceIn(0, 100) else 0
    val rangeMiles: Int get() = (rangeMeters / METERS_PER_MILE).toInt()
    val chargeRateKw: Float get() = chargeRateMw / 1_000_000f

    private companion object { const val METERS_PER_MILE = 1609.344f }
}

/**
 * EV adapter on top of [CarPropertyRepository]: combines the battery, range,
 * charging and charge-port properties into one [EvState] and exposes the
 * writable controls (charge limit, charging on/off, charge port).
 */
@Singleton
class EvRepository @Inject constructor(
    private val carProps: CarPropertyRepository,
) {
    fun observe(): Flow<EvState> {
        val level = carProps.sharedPropertyFlow<Float>(EvProps.EV_BATTERY_LEVEL).onStart { emit(-1f) }
        val capacity = carProps.sharedPropertyFlow<Float>(EvProps.INFO_EV_BATTERY_CAPACITY).onStart { emit(0f) }
        val range = carProps.sharedPropertyFlow<Float>(EvProps.RANGE_REMAINING).onStart { emit(0f) }
        val limit = carProps.sharedPropertyFlow<Float>(EvProps.EV_CHARGE_PERCENT_LIMIT).onStart { emit(100f) }
        val switch = carProps.sharedPropertyFlow<Boolean>(EvProps.EV_CHARGE_SWITCH).onStart { emit(false) }
        val state = carProps.sharedPropertyFlow<Int>(EvProps.EV_CHARGE_STATE).onStart { emit(0) }
        val remaining = carProps.sharedPropertyFlow<Int>(EvProps.EV_CHARGE_TIME_REMAINING).onStart { emit(0) }
        val rate = carProps.sharedPropertyFlow<Float>(EvProps.EV_BATTERY_INSTANTANEOUS_CHARGE_RATE).onStart { emit(0f) }
        val portOpen = carProps.sharedPropertyFlow<Boolean>(EvProps.EV_CHARGE_PORT_OPEN).onStart { emit(false) }
        val portConnected = carProps.sharedPropertyFlow<Boolean>(EvProps.EV_CHARGE_PORT_CONNECTED).onStart { emit(false) }

        val battery = combine(level, capacity, range, rate) { l, c, r, cr -> arrayOf<Any>(l, c, r, cr) }
        val charging = combine(limit, switch, state, remaining) { li, sw, st, rem -> arrayOf<Any>(li, sw, st, rem) }
        val port = combine(portOpen, portConnected) { o, c -> o to c }
        return combine(battery, charging, port) { b, ch, p ->
            val levelWh = b[0] as Float
            EvState(
                available = levelWh >= 0f,
                batteryWh = levelWh.coerceAtLeast(0f),
                capacityWh = b[1] as Float,
                rangeMeters = b[2] as Float,
                chargeRateMw = b[3] as Float,
                chargeLimitPercent = ch[0] as Float,
                chargingEnabled = ch[1] as Boolean,
                chargeState = ChargeState.from(ch[2] as Int),
                timeRemainingSec = ch[3] as Int,
                portOpen = p.first,
                portConnected = p.second,
            )
        }
    }

    fun setChargeLimit(percent: Float) =
        carProps.write(EvProps.EV_CHARGE_PERCENT_LIMIT, 0, percent)

    fun setCharging(enabled: Boolean) =
        carProps.write(EvProps.EV_CHARGE_SWITCH, 0, enabled)

    fun setPortOpen(open: Boolean) =
        carProps.write(EvProps.EV_CHARGE_PORT_OPEN, 0, open)
}
