package com.oabdullo.companion

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oabdullo.launcher.core.map.LatLon
import com.oabdullo.launcher.core.map.MapCamera
import com.oabdullo.launcher.core.map.MapStyle
import com.oabdullo.launcher.core.map.TileLoader
import com.oabdullo.launcher.core.map.TileMap
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ------------------------------------------------------------------ Vehicle

@Composable
fun VehicleTab(vm: CompanionViewModel, snapshot: VehicleSnapshot) {
    val v = snapshot.vehicle
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = TabPadding,
    ) {
        Image(
            painterResource(R.drawable.vehicle_render),
            contentDescription = "Your vehicle",
            modifier = Modifier.fillMaxWidth().height(160.dp),
        )
        if (v == null) {
            Text("Waiting for vehicle data…", color = Brand.Muted)
            return@Column
        }
        SectionCard("Battery") {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${v.batteryPercent.roundToInt()}%", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Brand.OnCard)
                Spacer(Modifier.width(12.dp))
                Text("${v.rangeMiles} mi range", color = Brand.Muted, modifier = Modifier.padding(bottom = 8.dp))
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (v.batteryPercent / 100).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (v.batteryPercent < 20) Brand.Warn else Brand.Ok,
                trackColor = Brand.CardHigh,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StatTile(
                "Status",
                if (v.driving) "Driving" else "Parked",
                if (v.driving) "${v.speedMph} mph · ${v.gear}" else "Gear ${v.gear}",
                Modifier.weight(1f),
            )
            StatTile("Weather", "${v.weatherTempF}°", "${v.weatherCondition} · ${v.weatherLocation}", Modifier.weight(1f))
        }
        v.nav?.let { trip -> TripCard(vm, v, trip) }
        SectionCard("Demo controls") {
            Text(
                "Drives the simulated car along its current trip. Send a destination from Navigate first.",
                color = Brand.Muted,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryAction("Drive", Modifier.weight(1f), enabled = v.nav != null && !v.driving) { vm.simDrive() }
                SecondaryAction("Pause", Modifier.weight(1f), enabled = v.driving) { vm.simStop() }
            }
        }
    }
}

@Composable
private fun StatTile(title: String, value: String, detail: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brand.Card)
            .padding(16.dp),
    ) {
        Text(title, color = Brand.Muted, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Text(value, color = Brand.OnCard, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = Brand.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TripCard(vm: CompanionViewModel, v: Vehicle, trip: Trip) {
    val tiles = rememberTiles(vm)
    SectionCard(if (trip.arrived) "Arrived" else "Current trip") {
        Text(trip.name, color = Brand.OnCard, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (trip.address.isNotBlank()) Text(trip.address, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
        if (!trip.arrived) {
            Spacer(Modifier.height(6.dp))
            Text("${formatMiles(trip.remainingM)} · ${formatMinutes(trip.etaS)}", color = Brand.OnCard)
            Text("Next: ${trip.nextInstruction} in ${formatMiles(trip.nextDistanceM)}", color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
        TripMap(tiles, v, trip, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)))
        Spacer(Modifier.height(12.dp))
        SecondaryAction("Clear trip", Modifier.fillMaxWidth()) { vm.clearTrip() }
    }
}

@Composable
private fun rememberTiles(vm: CompanionViewModel): TileLoader {
    val url by vm.backendUrl.collectAsStateWithLifecycle()
    return remember(url) { TileLoader(url) }
}

@Composable
private fun TripMap(tiles: TileLoader, v: Vehicle, trip: Trip?, modifier: Modifier) {
    val here = LatLon(v.lat, v.lon)
    val route = remember(trip?.geometry) { trip?.geometry?.map { LatLon(it.first, it.second) }.orEmpty() }
    TileMap(
        loader = tiles,
        camera = if (route.isEmpty()) MapCamera.Center(here, 14) else MapCamera.Fit(route + here, maxZoom = 16),
        style = MapStyle.LIGHT,
        route = route,
        progressIndex = trip?.progressIndex ?: 0,
        car = here,
        carHeading = v.heading,
        destination = trip?.let { LatLon(it.lat, it.lon) },
        modifier = modifier,
    )
}

// ------------------------------------------------------------------ Remote

@Composable
fun RemoteTab(vm: CompanionViewModel, snapshot: VehicleSnapshot) {
    val commands by vm.commands.collectAsStateWithLifecycle()
    var tempF by rememberSaveable { mutableIntStateOf(72) }
    var limit by rememberSaveable { mutableIntStateOf(80) }
    val online = snapshot.backendOnline
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = TabPadding,
    ) {
        SectionCard("Climate") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Cabin temperature", color = Brand.Muted, modifier = Modifier.weight(1f))
                StepButton(Icons.Filled.Remove) { tempF = (tempF - 1).coerceAtLeast(61) }
                Text("$tempF°F", color = Brand.OnCard, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp))
                StepButton(Icons.Filled.Add) { tempF = (tempF + 1).coerceAtMost(82) }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryAction("Start", Modifier.weight(1f), enabled = online) { vm.startClimate(tempF) }
                SecondaryAction("Stop", Modifier.weight(1f), enabled = online) { vm.stopClimate() }
            }
        }
        SectionCard("Charging") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryAction("Start charging", Modifier.weight(1f), enabled = online) { vm.startCharging() }
                SecondaryAction("Stop", Modifier.weight(1f), enabled = online) { vm.stopCharging() }
            }
            Spacer(Modifier.height(16.dp))
            Text("Charge limit", color = Brand.Muted)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Brand.CardHigh).padding(4.dp),
                ) {
                    // The car accepts limits in 20% steps.
                    listOf(40, 60, 80, 100).forEach { pct ->
                        val sel = pct == limit
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (sel) Brand.Red else Color.Transparent)
                                .clickable { limit = pct }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("$pct%", color = Color.White, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal) }
                    }
                }
                Spacer(Modifier.width(12.dp))
                TextButton(onClick = { vm.setChargeLimit(limit) }, enabled = online) { Text("Set") }
            }
        }
        SectionCard("Activity") {
            if (commands.isEmpty()) {
                Text("No remote commands yet.", color = Brand.Muted)
            }
            commands.take(8).forEach { c -> CommandRow(c) }
        }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Brand.CardHigh, contentColor = Color.White),
    ) { Icon(icon, null) }
}

@Composable
private fun CommandRow(c: Command) {
    val (color, label) = when (c.status) {
        "done" -> Brand.Ok to "Done"
        "failed" -> Brand.Red to "Failed"
        "delivered" -> Brand.Warn to "Sent to car"
        else -> Brand.Muted to "Waiting for car"
    }
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.label, color = Brand.OnCard)
            val detail = c.message.ifBlank { c.params.optString("name").ifBlank { "" } }
            if (detail.isNotBlank()) Text(detail, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Text(label, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

// ------------------------------------------------------------------ Navigate

@Composable
fun NavigateTab(vm: CompanionViewModel, snapshot: VehicleSnapshot) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val tiles = rememberTiles(vm)
    val v = snapshot.vehicle
    var confirm by remember { mutableStateOf<Place?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            if (v != null) {
                TripMap(tiles, v, v.nav, Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(20.dp)))
                v.nav?.takeIf { !it.arrived }?.let {
                    Text(
                        "Heading to ${it.name} · ${formatMiles(it.remainingM)} · ${formatMinutes(it.etaS)}",
                        color = Brand.OnCard,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.searchQuery.value = it },
                placeholder = { Text("Search places or addresses") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        if (query.isBlank()) {
            item { Text("Suggested", color = Brand.Muted, style = MaterialTheme.typography.labelLarge) }
        }
        items(results, key = { it.id }) { p -> PlaceRow(p, v) { confirm = p } }
    }
    confirm?.let { p ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Send to car?") },
            text = { Text("${p.name}\n${p.address}".trim()) },
            confirmButton = { TextButton(onClick = { vm.sendToCar(p); confirm = null }) { Text("Send to car") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PlaceRow(p: Place, v: Vehicle?, onSend: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brand.Card)
            .clickable(onClick = onSend)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Place, null, tint = Brand.Red)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, color = Brand.OnCard, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dist = v?.let { "%.1f mi".format(milesBetween(it.lat, it.lon, p.lat, p.lon)) }
            Text(
                listOfNotNull(dist, p.address.ifBlank { null }).joinToString(" · "),
                color = Brand.Muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onSend) { Icon(Icons.Filled.Send, "Send to car", tint = Color.White) }
    }
}

private fun milesBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 3958.8
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(a))
}
