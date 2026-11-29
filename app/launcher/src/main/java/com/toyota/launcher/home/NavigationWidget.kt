package com.toyota.launcher.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ForkLeft
import androidx.compose.material.icons.filled.ForkRight
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.RampLeft
import androidx.compose.material.icons.filled.RampRight
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.toyota.launcher.core.connect.CloudNavigation
import com.toyota.launcher.core.connect.ConnectedServicesClient
import com.toyota.launcher.core.connect.NavStep
import com.toyota.launcher.core.design.BigCard
import com.toyota.launcher.core.design.ToyotaColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.max

@HiltViewModel
class NavigationViewModel @Inject constructor(
    connected: ConnectedServicesClient,
) : ViewModel() {
    /** The active route from the cloud (Drive Connect), or null. */
    val navigation: StateFlow<CloudNavigation?> = connected.vehicle
        .map { it?.navigation }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * Navigation widget. With an active route from the connected-services
 * backend (a destination sent from the phone/dashboard, or a simulated
 * drive) it shows turn-by-turn guidance: the next maneuver and its
 * distance, the route drawn with the car's position, and distance / ETA.
 * Without one it is a shortcut to the installed maps app. Tapping opens the
 * maps app (at the destination when there is a route).
 */
@Composable
fun NavigationWidget(modifier: Modifier = Modifier) {
    val vm: NavigationViewModel = hiltViewModel()
    val nav by vm.navigation.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mapsApp = remember { findMapsApp(context) }
    BigCard(
        backgroundColor = ToyotaColors.NavBg,
        modifier = modifier.clickable { openMaps(context, mapsApp?.first, nav) },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Navigation, null, tint = ToyotaColors.NavOnBg, modifier = Modifier.size(22.dp))
                Text(
                    "Navigation",
                    color = ToyotaColors.NavOnBg,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            val route = nav
            if (route == null) {
                IdleContent(mapsApp?.second)
            } else {
                RouteContent(route)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.IdleContent(mapsLabel: String?) {
    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Map, null, tint = ToyotaColors.NavOnBg.copy(alpha = 0.85f), modifier = Modifier.size(120.dp))
    }
    Text("Where to?", color = ToyotaColors.NavOnBg, style = MaterialTheme.typography.headlineSmall)
    Text(
        mapsLabel?.let { "Open $it" } ?: "No maps app installed",
        color = ToyotaColors.NavOnBg.copy(alpha = 0.8f),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.RouteContent(nav: CloudNavigation) {
    Spacer(Modifier.height(12.dp))
    // Next maneuver
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            maneuverIcon(if (nav.arrived) NavStep("", "arrive", "", "", 0) else nav.next),
            null,
            tint = ToyotaColors.NavOnBg,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (!nav.arrived) {
                Text(
                    formatDistance(nav.next.distanceToM),
                    color = ToyotaColors.NavOnBg,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                if (nav.arrived) "Arrived at ${nav.destinationName}" else nav.next.instruction,
                color = ToyotaColors.NavOnBg,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    nav.then?.takeIf { !nav.arrived }?.let { then ->
        Row(modifier = Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Then", color = ToyotaColors.NavOnBg.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
            Icon(maneuverIcon(then), null, tint = ToyotaColors.NavOnBg.copy(alpha = 0.8f), modifier = Modifier.padding(horizontal = 6.dp).size(18.dp))
            Text(
                then.instruction,
                color = ToyotaColors.NavOnBg.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    // Route sketch
    RouteSketch(nav, Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp))
    // Summary
    Text(nav.destinationName, color = ToyotaColors.NavOnBg, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (nav.arrived) "Arrived" else "${formatDistance(nav.remainingM)} · ${formatEta(nav.etaS)}",
            color = ToyotaColors.NavOnBg.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (nav.source == "straight-line") {
            Text("(offline route)", color = ToyotaColors.NavOnBg.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The route polyline (travelled part dimmed), the car and the destination. */
@Composable
private fun RouteSketch(nav: CloudNavigation, modifier: Modifier) {
    val accent = Color(0xFF7FB2FF)
    Canvas(modifier = modifier) {
        val pts = nav.geometry
        if (pts.size < 2) return@Canvas
        val midLat = pts.map { it.first }.average()
        val k = cos(Math.toRadians(midLat))
        // Equirectangular projection, x = lon * cos(lat), y = lat.
        val xs = pts.map { it.second * k }
        val ys = pts.map { it.first }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val span = max(maxX - minX, maxY - minY).coerceAtLeast(1e-6)
        val pad = 14.dp.toPx()
        val scale = (minOf(size.width, size.height) - 2 * pad) / span
        val offX = (size.width - (maxX - minX) * scale) / 2
        val offY = (size.height - (maxY - minY) * scale) / 2
        fun p(i: Int) = Offset(
            (offX + (xs[i] - minX) * scale).toFloat(),
            (offY + (maxY - ys[i]) * scale).toFloat(),
        )
        val split = nav.progressIndex.coerceIn(0, pts.lastIndex)
        fun path(from: Int, to: Int) = Path().apply {
            moveTo(p(from).x, p(from).y)
            for (i in from + 1..to) lineTo(p(i).x, p(i).y)
        }
        val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (split > 0) drawPath(path(0, split), Color.White.copy(alpha = 0.3f), style = stroke)
        drawPath(path(split, pts.lastIndex), accent, style = stroke)
        drawCircle(Color(0xFFE0533D), radius = 7.dp.toPx(), center = p(pts.lastIndex))
        drawCircle(Color.White, radius = 9.dp.toPx(), center = p(split))
        drawCircle(Color(0xFF1F5BFF), radius = 6.dp.toPx(), center = p(split))
    }
}

private fun maneuverIcon(step: NavStep): ImageVector = when {
    step.maneuver == "arrive" -> Icons.Filled.Flag
    step.maneuver == "depart" -> Icons.Filled.Navigation
    step.maneuver in setOf("roundabout", "rotary", "roundabout turn") -> Icons.Filled.RoundaboutRight
    step.maneuver == "merge" -> Icons.Filled.Merge
    step.maneuver in setOf("on ramp", "off ramp") ->
        if (step.modifier.contains("left")) Icons.Filled.RampLeft else Icons.Filled.RampRight
    step.maneuver == "fork" -> if (step.modifier.contains("left")) Icons.Filled.ForkLeft else Icons.Filled.ForkRight
    else -> when (step.modifier) {
        "left" -> Icons.Filled.TurnLeft
        "right" -> Icons.Filled.TurnRight
        "slight left" -> Icons.Filled.TurnSlightLeft
        "slight right" -> Icons.Filled.TurnSlightRight
        "sharp left" -> Icons.Filled.TurnSharpLeft
        "sharp right" -> Icons.Filled.TurnSharpRight
        "uturn" -> Icons.Filled.UTurnLeft
        else -> Icons.Filled.Straight
    }
}

/** US units: feet under 0.1 mi, else miles. */
private fun formatDistance(meters: Int): String {
    val miles = meters / 1609.344
    return if (miles < 0.1) "${(meters * 3.28084 / 50).toInt() * 50 + 50} ft" else "%.1f mi".format(miles)
}

private fun formatEta(seconds: Int): String {
    val min = (seconds + 59) / 60
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}

private const val MAPS_PLACEHOLDER = "com.android.car.mapsplaceholder"

/** First real app handling geo: URIs (skipping AAOS's maps placeholder stub): package to label. */
private fun findMapsApp(context: Context): Pair<String, String>? {
    val pm = context.packageManager
    val info = pm.queryIntentActivities(
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")),
        PackageManager.ResolveInfoFlags.of(0L),
    ).firstOrNull { it.activityInfo.packageName != MAPS_PLACEHOLDER } ?: return null
    return info.activityInfo.packageName to info.loadLabel(pm).toString()
}

/** Open the maps app, at the route's destination if there is one. */
private fun openMaps(context: Context, pkg: String?, nav: CloudNavigation?) {
    pkg ?: return
    val intent = if (nav != null) {
        val label = Uri.encode(nav.destinationName)
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:${nav.destinationLat},${nav.destinationLon}?q=${nav.destinationLat},${nav.destinationLon}($label)"))
            .setPackage(pkg)
    } else {
        context.packageManager.getLaunchIntentForPackage(pkg)
    } ?: return
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (t: Throwable) {
        Log.w("NavigationWidget", "openMaps($pkg) failed", t)
    }
}
