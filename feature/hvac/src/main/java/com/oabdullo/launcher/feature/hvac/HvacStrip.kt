package com.oabdullo.launcher.feature.hvac

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oabdullo.launcher.core.design.LocalSpacing
import com.oabdullo.launcher.core.design.ToyotaColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Bottom HVAC strip:
 *
 *   [- 72° +] [seat] [FRONT]      [AUTO] [A/C] [- fan ||||||| +]      [SYNC] [REAR] [seat] [- 72° +]
 *
 * Every control is a press-animated button with a clear active state. The
 * ViewModel updates the UI immediately on tap and writes to the VHAL in the
 * background.
 */
@Composable
fun HvacStrip(modifier: Modifier = Modifier) {
    val vm: HvacViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    HvacStripContent(
        state = state,
        actions = HvacActions(
            driverDown = vm::driverTempDown,
            driverUp = vm::driverTempUp,
            passengerDown = vm::passengerTempDown,
            passengerUp = vm::passengerTempUp,
            fanDown = vm::fanDown,
            fanUp = vm::fanUp,
            auto = vm::toggleAuto,
            ac = vm::toggleAc,
            sync = vm::toggleSync,
            frontDefrost = vm::toggleFrontDefrost,
            rearDefrost = vm::toggleRearDefrost,
            driverSeat = vm::cycleDriverSeatHeat,
            passengerSeat = vm::cyclePassengerSeatHeat,
        ),
        modifier = modifier,
    )
}

internal data class HvacActions(
    val driverDown: () -> Unit = {},
    val driverUp: () -> Unit = {},
    val passengerDown: () -> Unit = {},
    val passengerUp: () -> Unit = {},
    val fanDown: () -> Unit = {},
    val fanUp: () -> Unit = {},
    val auto: () -> Unit = {},
    val ac: () -> Unit = {},
    val sync: () -> Unit = {},
    val frontDefrost: () -> Unit = {},
    val rearDefrost: () -> Unit = {},
    val driverSeat: () -> Unit = {},
    val passengerSeat: () -> Unit = {},
)

@Composable
internal fun HvacStripContent(
    state: HvacState,
    actions: HvacActions,
    modifier: Modifier = Modifier,
) {
    val s = LocalSpacing.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ToyotaColors.HvacBg)
            .padding(horizontal = s.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // LEFT: driver temp, driver seat, front defrost
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            TempControl(state.driverTempC, state.displayUnitFahrenheit, actions.driverDown, actions.driverUp)
            SeatButton(state.driverSeatHeatLevel, state.seatLevelMax, actions.driverSeat)
            LabeledToggle(Icons.Filled.Window, "FRONT", state.defrosterFront, ToyotaColors.HvacAccentRed, actions.frontDefrost)
        }
        // CENTER: AUTO, A/C, fan
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            TextToggle("AUTO", state.autoOn, actions.auto)
            LabeledToggle(Icons.Filled.AcUnit, "A/C", state.acOn, ToyotaColors.HvacAccentBlue, actions.ac)
            FanControl(state.fanSpeed, state.fanSpeedMin, state.fanSpeedMax, actions.fanDown, actions.fanUp)
        }
        // RIGHT: sync, rear defrost, passenger seat, passenger temp
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            LabeledToggle(Icons.Filled.DirectionsCar, "SYNC", state.syncOn, ToyotaColors.HvacSyncOn, actions.sync)
            LabeledToggle(Icons.Filled.Window, "REAR", state.defrosterRear, ToyotaColors.HvacAccentRed, actions.rearDefrost)
            SeatButton(state.passengerSeatHeatLevel, state.seatLevelMax, actions.passengerSeat)
            TempControl(state.passengerTempC, state.displayUnitFahrenheit, actions.passengerDown, actions.passengerUp)
        }
    }
}

// ---------------------------------------------------------------- controls

@Composable
private fun TempControl(tempC: Float, fahrenheit: Boolean, onDown: () -> Unit, onUp: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HvacButton(onClick = onDown, width = 44.dp) {
            Icon(Icons.Filled.Remove, "Lower temperature", tint = ToyotaColors.HvacAccentBlue, modifier = Modifier.size(24.dp))
        }
        Text(
            text = formatTemp(tempC, fahrenheit),
            color = ToyotaColors.HvacOn,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.widthIn(min = 52.dp).padding(horizontal = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        HvacButton(onClick = onUp, width = 44.dp) {
            Icon(Icons.Filled.Add, "Raise temperature", tint = ToyotaColors.HvacAccentRed, modifier = Modifier.size(24.dp))
        }
    }
}

/** Seat heater: seat icon plus one bar per level; red when heating, blue when cooling. */
@Composable
private fun SeatButton(level: Int, max: Int, onClick: () -> Unit) {
    val color = when {
        level > 0 -> ToyotaColors.HvacAccentRed
        level < 0 -> ToyotaColors.HvacAccentBlue
        else -> ToyotaColors.HvacOn
    }
    HvacButton(onClick = onClick, active = level != 0, activeColor = color.copy(alpha = 0.18f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AirlineSeatReclineNormal, "Seat heat", tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(max.coerceAtLeast(1)) { i ->
                    val lit = abs(level) >= max - i
                    Box(
                        Modifier
                            .width(10.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (lit) color else ToyotaColors.OutlineSubtle),
                    )
                }
            }
        }
    }
}

/** Icon + small caption toggle (defrost, A/C, sync). */
@Composable
private fun LabeledToggle(icon: ImageVector, label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    val content = if (active) Color.White else ToyotaColors.HvacOn
    HvacButton(onClick = onClick, active = active, activeColor = activeColor, width = 64.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, label, tint = content, modifier = Modifier.size(20.dp))
            Text(label, color = content, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun TextToggle(text: String, active: Boolean, onClick: () -> Unit) {
    HvacButton(onClick = onClick, active = active, activeColor = ToyotaColors.HvacSyncOn, width = 72.dp) {
        Text(
            text = text,
            color = if (active) Color.White else ToyotaColors.HvacOn,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
    }
}

/** Fan speed: [-] fan icon + level bars [+]. */
@Composable
private fun FanControl(level: Int, min: Int, max: Int, onDown: () -> Unit, onUp: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ToyotaColors.SurfaceVariant),
    ) {
        HvacButton(onClick = onDown, enabled = level > min, width = 44.dp, background = Color.Transparent) {
            Icon(Icons.Filled.Remove, "Fan down", tint = ToyotaColors.HvacOn, modifier = Modifier.size(22.dp))
        }
        Icon(Icons.Filled.Air, null, tint = ToyotaColors.HvacOn, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 1..max) {
                val barColor by animateColorAsState(
                    if (i <= level) ToyotaColors.HvacSyncOn else ToyotaColors.OutlineSubtle,
                    label = "fanBar",
                )
                Box(
                    Modifier
                        .width(5.dp)
                        .height((8 + i * 3).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barColor),
                )
            }
        }
        HvacButton(onClick = onUp, enabled = level < max, width = 44.dp, background = Color.Transparent) {
            Icon(Icons.Filled.Add, "Fan up", tint = ToyotaColors.HvacOn, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Shared button: 48dp touch height, ripple, a quick scale-down while
 * pressed, animated active color, dimmed when disabled.
 */
@Composable
private fun HvacButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    activeColor: Color = ToyotaColors.HvacSyncOn,
    enabled: Boolean = true,
    width: Dp? = null,
    background: Color = ToyotaColors.SurfaceVariant,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "pressScale")
    val bg by animateColorAsState(if (active) activeColor else background, label = "activeBg")
    Box(
        modifier = modifier
            .scale(scale)
            .heightIn(min = 48.dp)
            .let { if (width != null) it.widthIn(min = width) else it }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Dim disabled controls (e.g. fan "-" at the minimum speed).
        Box(modifier = Modifier.alpha(if (enabled) 1f else 0.35f)) { content() }
    }
}

private fun formatTemp(celsius: Float, fahrenheit: Boolean): String {
    val v = if (fahrenheit) celsius * 9f / 5f + 32f else celsius
    return "${v.roundToInt()}°"
}
