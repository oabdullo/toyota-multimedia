package com.oabdullo.launcher.quickmenu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oabdullo.launcher.core.design.LocalSpacing
import com.oabdullo.launcher.core.design.ToyotaColors

/**
 * Quick Control Menu: a panel dropped from the upper right with Bluetooth,
 * brightness, light/dark mode, one-touch Roadside Assistance, ADAS toggles,
 * and a shortcut to customize the home widgets. Tapping outside closes it.
 */
@Composable
fun QuickControlMenu(
    onDismiss: () -> Unit,
    onCustomizeHome: () -> Unit,
) {
    val vm: QuickControlViewModel = hiltViewModel()
    val dark by vm.darkMode.collectAsStateWithLifecycle()
    val brightness by vm.brightness.collectAsStateWithLifecycle()
    val bluetoothOn by vm.bluetoothOn.collectAsStateWithLifecycle()
    val adas by vm.adas.collectAsStateWithLifecycle()
    var showRoadside by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refresh() }
    val s = LocalSpacing.current

    // Scrim: tap outside the panel to close.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = s.topBarHeight, end = s.lg)
                .width(520.dp)
                .clip(RoundedCornerShape(s.cardCorner))
                .background(ToyotaColors.Surface)
                // Swallow clicks inside the panel so they don't close it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(s.xl),
            verticalArrangement = Arrangement.spacedBy(s.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Quick controls",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ToyotaColors.OnSurface,
                    modifier = Modifier.weight(1f),
                )
                RoundIconButton(Icons.Filled.Close, "Close", onDismiss)
            }

            // Tiles row: Bluetooth, light/dark, roadside, customize.
            Row(horizontalArrangement = Arrangement.spacedBy(s.md)) {
                Tile(
                    icon = if (bluetoothOn) Icons.Filled.Bluetooth else Icons.Filled.BluetoothDisabled,
                    label = if (bluetoothOn) "Bluetooth on" else "Bluetooth off",
                    active = bluetoothOn,
                    onClick = vm::openBluetoothSettings,
                    modifier = Modifier.weight(1f),
                )
                Tile(
                    icon = if (dark) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                    label = if (dark) "Dark mode" else "Light mode",
                    active = true,
                    onClick = { vm.setDarkMode(!dark) },
                    modifier = Modifier.weight(1f),
                )
                Tile(
                    icon = Icons.Filled.SupportAgent,
                    label = "Roadside",
                    active = false,
                    onClick = { showRoadside = true },
                    modifier = Modifier.weight(1f),
                    accent = ToyotaColors.HvacAccentRed,
                )
                Tile(
                    icon = Icons.Filled.Dashboard,
                    label = "Edit home",
                    active = false,
                    onClick = onCustomizeHome,
                    modifier = Modifier.weight(1f),
                )
            }

            // Brightness
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.BrightnessLow, null, tint = ToyotaColors.OnSurfaceMuted)
                Slider(
                    value = brightness,
                    onValueChange = vm::setBrightness,
                    valueRange = 0.05f..1f,
                    modifier = Modifier.weight(1f).padding(horizontal = s.sm),
                )
                Icon(Icons.Filled.BrightnessHigh, null, tint = ToyotaColors.OnSurface)
            }

            // ADAS
            Text(
                "Driver assist",
                style = MaterialTheme.typography.titleMedium,
                color = ToyotaColors.OnSurfaceMuted,
            )
            AdasFeature.entries.forEach { feature ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        feature.label,
                        color = ToyotaColors.OnSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = adas[feature] == true,
                        onCheckedChange = { vm.setAdas(feature, it) },
                    )
                }
            }
        }

        if (showRoadside) {
            RoadsideDialog(onClose = { showRoadside = false })
        }
    }
}

@Composable
private fun Tile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = ToyotaColors.AppRailIconActiveBg,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(ToyotaColors.SurfaceVariant)
            .clickable { onClick() }
            .padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (active) accent else ToyotaColors.Surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (active) Color.White else accent)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = ToyotaColors.OnSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(ToyotaColors.SurfaceVariant)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = ToyotaColors.OnSurface)
    }
}

/** One-touch Roadside Assistance, mocked: this demo unit places no call. */
@Composable
private fun RoadsideDialog(onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(ToyotaColors.Surface)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier.size(72.dp).clip(CircleShape).background(ToyotaColors.HvacAccentRed),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.SupportAgent, null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
            Text(
                "Roadside Assistance",
                style = MaterialTheme.typography.headlineSmall,
                color = ToyotaColors.OnSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "In a production vehicle this connects you to a roadside agent with your location " +
                    "and vehicle details. This demo head unit does not place a call.",
                color = ToyotaColors.OnSurfaceMuted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(ToyotaColors.SurfaceVariant)
                    .clickable { onClose() }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Close", color = ToyotaColors.OnSurface, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
