package com.oabdullo.launcher.feature.hvac

/**
 * Snapshot of the HVAC strip from the user's POV. All temps in Celsius
 * because that's what HVAC_TEMPERATURE_SET stores; the view layer
 * formats to F using HVAC_TEMPERATURE_DISPLAY_UNITS. Ranges come from the
 * VHAL's CarPropertyConfig.
 */
data class HvacState(
    val driverTempC: Float = 20f,
    val passengerTempC: Float = 20f,
    val minTempC: Float = 16f,
    val maxTempC: Float = 28f,
    /** Negative = seat cooling, positive = seat heating, 0 = off. */
    val driverSeatHeatLevel: Int = 0,
    val passengerSeatHeatLevel: Int = 0,
    val seatLevelMin: Int = -2,
    val seatLevelMax: Int = 2,
    val fanSpeed: Int = 0,
    val fanSpeedMin: Int = 1,
    val fanSpeedMax: Int = 7,
    val autoOn: Boolean = false,
    val acOn: Boolean = false,
    val defrosterFront: Boolean = false,
    val defrosterRear: Boolean = false,
    val syncOn: Boolean = false,
    val displayUnitFahrenheit: Boolean = true,
)
