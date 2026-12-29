package com.oabdullo.launcher.feature.hvac

import android.car.VehiclePropertyIds
import com.oabdullo.launcher.core.car.CarPropertyRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

/**
 * HVAC adapter on top of [CarPropertyRepository]. Owns the mapping from raw
 * VHAL properties + zones to a single [HvacState] the UI can render.
 *
 * Areas are resolved from each property's CarPropertyConfig at runtime
 * (by seat / window bit) rather than hard-coded: on the default VHAL,
 * HVAC_FAN_SPEED, HVAC_AUTO_ON and HVAC_AC_ON are per-seat, HVAC_DUAL_ON is
 * one combined seat area, and the rear windshield is VehicleAreaWindow 0x2.
 * Value limits (fan 1..7, seat -2..2, temp 16..28 C) also come from the
 * config so writes are never rejected for being out of range.
 *
 * Property reference (selected):
 *   HVAC_TEMPERATURE_SET           - per-seat float, Celsius
 *   HVAC_TEMPERATURE_DISPLAY_UNITS - global int, 0x30=Celsius 0x31=Fahrenheit
 *   HVAC_FAN_SPEED                 - per-seat int
 *   HVAC_AUTO_ON / HVAC_AC_ON      - per-seat bool
 *   HVAC_DEFROSTER                 - per-window bool
 *   HVAC_SEAT_TEMPERATURE          - per-seat int (negative = cool, positive = heat)
 *   HVAC_DUAL_ON                   - bool on the combined seat area (driver/passenger sync)
 */
@Singleton
class HvacRepository @Inject constructor(
    private val carProps: CarPropertyRepository,
) {
    fun observe(): Flow<HvacState> {
        val tempDriver = carProps.sharedAreaPropertyFlow<Float>(VehiclePropertyIds.HVAC_TEMPERATURE_SET, DRIVER).onStart { emit(20f) }
        val tempPassenger = carProps.sharedAreaPropertyFlow<Float>(VehiclePropertyIds.HVAC_TEMPERATURE_SET, PASSENGER).onStart { emit(20f) }
        val seatDriver = carProps.sharedAreaPropertyFlow<Int>(VehiclePropertyIds.HVAC_SEAT_TEMPERATURE, DRIVER).onStart { emit(0) }
        val seatPassenger = carProps.sharedAreaPropertyFlow<Int>(VehiclePropertyIds.HVAC_SEAT_TEMPERATURE, PASSENGER).onStart { emit(0) }
        val fan = carProps.sharedAreaPropertyFlow<Int>(VehiclePropertyIds.HVAC_FAN_SPEED, DRIVER).onStart { emit(0) }
        val auto = carProps.sharedAreaPropertyFlow<Boolean>(VehiclePropertyIds.HVAC_AUTO_ON, DRIVER).onStart { emit(false) }
        val ac = carProps.sharedAreaPropertyFlow<Boolean>(VehiclePropertyIds.HVAC_AC_ON, DRIVER).onStart { emit(false) }
        val defrostFront = carProps.sharedAreaPropertyFlow<Boolean>(VehiclePropertyIds.HVAC_DEFROSTER, WINDOW_FRONT).onStart { emit(false) }
        val defrostRear = carProps.sharedAreaPropertyFlow<Boolean>(VehiclePropertyIds.HVAC_DEFROSTER, WINDOW_REAR).onStart { emit(false) }
        val sync = carProps.sharedAreaPropertyFlow<Boolean>(VehiclePropertyIds.HVAC_DUAL_ON, DRIVER).onStart { emit(false) }
        val units = carProps.sharedPropertyFlow<Int>(VehiclePropertyIds.HVAC_TEMPERATURE_DISPLAY_UNITS).onStart { emit(UNIT_FAHRENHEIT) }

        val temps = combine(tempDriver, tempPassenger, seatDriver, seatPassenger) { td, tp, sd, sp -> arrayOf<Any>(td, tp, sd, sp) }
        val air = combine(fan, auto, ac, sync) { f, a, c, s -> arrayOf<Any>(f, a, c, s) }
        val other = combine(defrostFront, defrostRear, units) { df, dr, u -> arrayOf<Any>(df, dr, u) }
        return combine(temps, air, other) { t, a, o ->
            val fanRange = fanRange()
            val seatRange = seatRange()
            HvacState(
                driverTempC = t[0] as Float,
                passengerTempC = t[1] as Float,
                driverSeatHeatLevel = t[2] as Int,
                passengerSeatHeatLevel = t[3] as Int,
                seatLevelMin = seatRange.first,
                seatLevelMax = seatRange.last,
                fanSpeed = a[0] as Int,
                fanSpeedMin = fanRange.first,
                fanSpeedMax = fanRange.last,
                autoOn = a[1] as Boolean,
                acOn = a[2] as Boolean,
                syncOn = a[3] as Boolean,
                defrosterFront = o[0] as Boolean,
                defrosterRear = o[1] as Boolean,
                displayUnitFahrenheit = o[2] as Int == UNIT_FAHRENHEIT,
                minTempC = tempRange().start,
                maxTempC = tempRange().endInclusive,
            )
        }
    }

    // ---- Writes take explicit target values (computed by the ViewModel from
    // ---- the state on screen), so rapid taps never read stale VHAL values.

    fun setDriverTemp(c: Float) = carProps.writeArea(VehiclePropertyIds.HVAC_TEMPERATURE_SET, DRIVER, clampTemp(c))

    fun setPassengerTemp(c: Float) = carProps.writeArea(VehiclePropertyIds.HVAC_TEMPERATURE_SET, PASSENGER, clampTemp(c))

    /** Fan speed for the front row (driver + passenger zones). */
    fun setFan(level: Int): Boolean {
        val v = level.coerceIn(fanRange().first, fanRange().last)
        val a = carProps.writeArea(VehiclePropertyIds.HVAC_FAN_SPEED, DRIVER, v)
        val b = carProps.writeArea(VehiclePropertyIds.HVAC_FAN_SPEED, PASSENGER, v)
        return a || b
    }

    /** Climate system on/off for the front row (HVAC_POWER_ON). */
    fun setPower(on: Boolean) = writeFrontRow(VehiclePropertyIds.HVAC_POWER_ON, on)

    fun setAuto(on: Boolean) = writeFrontRow(VehiclePropertyIds.HVAC_AUTO_ON, on)

    fun setAc(on: Boolean) = writeFrontRow(VehiclePropertyIds.HVAC_AC_ON, on)

    fun setSync(on: Boolean) = carProps.writeArea(VehiclePropertyIds.HVAC_DUAL_ON, DRIVER, on)

    fun setFrontDefrost(on: Boolean) = carProps.writeArea(VehiclePropertyIds.HVAC_DEFROSTER, WINDOW_FRONT, on)

    fun setRearDefrost(on: Boolean) = carProps.writeArea(VehiclePropertyIds.HVAC_DEFROSTER, WINDOW_REAR, on)

    fun setDriverSeat(level: Int) = carProps.writeArea(VehiclePropertyIds.HVAC_SEAT_TEMPERATURE, DRIVER, clampSeat(level))

    fun setPassengerSeat(level: Int) = carProps.writeArea(VehiclePropertyIds.HVAC_SEAT_TEMPERATURE, PASSENGER, clampSeat(level))

    private fun writeFrontRow(propId: Int, on: Boolean): Boolean {
        val a = carProps.writeArea(propId, DRIVER, on)
        val b = carProps.writeArea(propId, PASSENGER, on)
        return a || b
    }

    private fun fanRange(): IntRange =
        carProps.valueRange<Int>(VehiclePropertyIds.HVAC_FAN_SPEED, DRIVER)?.let { it.start..it.endInclusive } ?: 1..7

    private fun seatRange(): IntRange =
        carProps.valueRange<Int>(VehiclePropertyIds.HVAC_SEAT_TEMPERATURE, DRIVER)?.let { it.start..it.endInclusive } ?: -2..2

    private fun tempRange(): ClosedFloatingPointRange<Float> =
        carProps.valueRange<Float>(VehiclePropertyIds.HVAC_TEMPERATURE_SET, DRIVER)
            ?.let { it.start..it.endInclusive } ?: 16f..28f

    private fun clampTemp(c: Float) = c.coerceIn(tempRange())

    private fun clampSeat(level: Int) = level.coerceIn(seatRange().first, seatRange().last)

    companion object {
        /** VehicleAreaSeat.SEAT_ROW_1_LEFT / RIGHT (driver / front passenger, LHD). */
        const val DRIVER = 0x1
        const val PASSENGER = 0x4
        /** VehicleAreaWindow.FRONT_WINDSHIELD / REAR_WINDSHIELD. */
        const val WINDOW_FRONT = 0x1
        const val WINDOW_REAR = 0x2
        const val UNIT_FAHRENHEIT = 0x31
        /** HVAC_TEMPERATURE_SET increment (0.5 C, from the property's configArray). */
        const val TEMP_STEP_C = 0.5f
    }
}
