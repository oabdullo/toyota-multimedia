package com.oabdullo.launcher.feature.ev

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ElectricCar
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oabdullo.launcher.core.design.BigCard
import com.oabdullo.launcher.core.design.LocalSpacing
import com.oabdullo.launcher.core.design.ToyotaColors
import kotlin.math.roundToInt

/** Charge-limit steps accepted by the VHAL (EV_CHARGE_PERCENT_LIMIT configArray). */
private const val LIMIT_MIN = 20f
private const val LIMIT_MAX = 100f
private const val LIMIT_STEPS = 3 // 20, 40, 60, 80, 100

/**
 * Home-screen "State of Charge" widget: battery %, range, charge status and a
 * bar showing the charge limit. Tapping it opens EV Charge Management.
 */
@Composable
fun EvBatteryWidget(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: EvViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    BigCard(
        backgroundColor = ToyotaColors.EvBg,
        modifier = modifier.clickable { onOpen() },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ElectricCar, null, tint = ToyotaColors.EvOnBg, modifier = Modifier.size(22.dp))
                Text(
                    "Battery",
                    color = ToyotaColors.EvOnBg,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!state.available) {
                Text(
                    "EV data unavailable",
                    color = ToyotaColors.EvOnBg,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Needs the CAR_ENERGY permission",
                    color = ToyotaColors.EvOnBg.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${state.stateOfChargePercent}",
                        color = ToyotaColors.EvOnBg,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Light,
                    )
                    Text(
                        "%",
                        color = ToyotaColors.EvOnBg,
                        fontSize = 28.sp,
                        modifier = Modifier.padding(bottom = 14.dp, start = 4.dp),
                    )
                }
                Text(
                    "${state.rangeMiles} mi range",
                    color = ToyotaColors.EvOnBg,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(16.dp))
                BatteryBar(state, height = 14.dp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.chargeState == ChargeState.CHARGING) {
                        Icon(Icons.Filled.Bolt, null, tint = ToyotaColors.EvAccent, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        "${state.chargeState.label} · limit ${state.chargeLimitPercent.roundToInt()}%",
                        color = ToyotaColors.EvOnBg.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Charge Management ›",
                color = ToyotaColors.EvOnBg,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Battery fill with a tick at the charge limit. */
@Composable
private fun BatteryBar(state: EvState, height: Dp) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(Color.White.copy(alpha = 0.22f)),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .width(maxWidth * (state.stateOfChargePercent / 100f))
                .background(ToyotaColors.EvAccent),
        )
        val limitX = maxWidth * (state.chargeLimitPercent / 100f).coerceIn(0f, 1f)
        Box(
            Modifier
                .offset(x = (limitX - 2.dp).coerceAtLeast(0.dp))
                .width(3.dp)
                .fillMaxHeight()
                .background(Color.White),
        )
    }
}

/**
 * Full EV Charge Management screen: charge status and stats on the left,
 * controls on the right (charge limit, charging on/off, charge port), all
 * backed by VHAL properties.
 */
@Composable
fun EvChargeScreen(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: EvViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val s = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ToyotaColors.Background)
            .padding(horizontal = s.xl, vertical = s.lg),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EvStation, null, tint = ToyotaColors.EvBg, modifier = Modifier.size(28.dp))
            Text(
                "EV Charge Management",
                style = MaterialTheme.typography.headlineSmall,
                color = ToyotaColors.OnSurface,
                modifier = Modifier.padding(start = s.sm).weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ToyotaColors.SurfaceVariant)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, "Close", tint = ToyotaColors.OnSurface)
            }
        }
        Spacer(Modifier.height(s.lg))
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(s.cardGap)) {
            // Status
            BigCard(backgroundColor = ToyotaColors.EvBg, modifier = Modifier.weight(1f).fillMaxHeight()) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("State of charge", color = ToyotaColors.EvOnBg.copy(alpha = 0.8f))
                        Text(
                            "${state.stateOfChargePercent}%",
                            color = ToyotaColors.EvOnBg,
                            fontSize = 88.sp,
                            fontWeight = FontWeight.Light,
                        )
                        BatteryBar(state, height = 22.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(s.xl)) {
                        Stat("Range", "${state.rangeMiles} mi")
                        Stat("Status", state.chargeState.label)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(s.xl)) {
                        Stat("Charge rate", "%.1f kW".format(state.chargeRateKw))
                        Stat(
                            "Time to limit",
                            if (state.chargeState == ChargeState.CHARGING && state.timeRemainingSec > 0) {
                                formatDuration(state.timeRemainingSec)
                            } else {
                                "—"
                            },
                        )
                        Stat("Plug", if (state.portConnected) "Connected" else "Unplugged")
                    }
                }
            }
            // Controls
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(s.cardCorner))
                    .background(ToyotaColors.Surface)
                    .padding(s.xl),
                verticalArrangement = Arrangement.spacedBy(s.xl),
            ) {
                ChargeLimitControl(state.chargeLimitPercent, onLimitChosen = vm::setChargeLimit)
                ToggleRow(
                    title = "Charging",
                    subtitle = if (state.chargingEnabled) "Charging enabled" else "Charging paused",
                    checked = state.chargingEnabled,
                    onChange = vm::setCharging,
                )
                ToggleRow(
                    title = "Charge port",
                    subtitle = if (state.portOpen) "Port door open" else "Port door closed",
                    checked = state.portOpen,
                    onChange = vm::setPortOpen,
                )
            }
        }
    }
}

@Composable
private fun ChargeLimitControl(current: Float, onLimitChosen: (Float) -> Unit) {
    // Local slider value while dragging; follows the VHAL value otherwise.
    var value by remember { mutableFloatStateOf(current) }
    LaunchedEffect(current) { value = current }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Charge limit",
                color = ToyotaColors.OnSurface,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${value.roundToInt()}%",
                color = ToyotaColors.OnSurface,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Slider(
            value = value.coerceIn(LIMIT_MIN, LIMIT_MAX),
            onValueChange = { value = it },
            onValueChangeFinished = { onLimitChosen(value.roundToInt().toFloat()) },
            valueRange = LIMIT_MIN..LIMIT_MAX,
            steps = LIMIT_STEPS,
            colors = SliderDefaults.colors(
                thumbColor = ToyotaColors.EvBg,
                activeTrackColor = ToyotaColors.EvBg,
            ),
        )
        Text(
            "Daily driving: 80% · Road trip: 100%",
            color = ToyotaColors.OnSurfaceMuted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = ToyotaColors.OnSurface, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = ToyotaColors.OnSurfaceMuted, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = ToyotaColors.EvBg),
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, color = ToyotaColors.EvOnBg.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
        Text(value, color = ToyotaColors.EvOnBg, style = MaterialTheme.typography.titleMedium)
    }
}

private fun formatDuration(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
