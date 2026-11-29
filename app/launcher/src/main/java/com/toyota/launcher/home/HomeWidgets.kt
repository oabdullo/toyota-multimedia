package com.toyota.launcher.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.toyota.launcher.core.design.BigCard
import com.toyota.launcher.core.design.LocalSpacing
import com.toyota.launcher.core.design.ToyotaColors
import com.toyota.launcher.feature.drivemode.DriveModeCard
import com.toyota.launcher.feature.ev.EvBatteryWidget
import com.toyota.launcher.feature.media.NowPlayingCard
import com.toyota.launcher.feature.weather.WeatherCard
import kotlinx.coroutines.withTimeoutOrNull

/** Widgets the user can place on the home screen (2 or 3 at a time). */
enum class HomeWidget(val label: String) {
    NAVIGATION("Navigation"),
    DRIVE_MODE("Drive Mode"),
    WEATHER("Weather"),
    MEDIA("Audio"),
    EV_BATTERY("EV Battery"),
}

/** Renders one widget. */
@Composable
fun HomeWidgetContent(
    widget: HomeWidget,
    onOpenEv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (widget) {
        HomeWidget.NAVIGATION -> NavigationWidget(modifier)
        HomeWidget.DRIVE_MODE -> DriveModeCard(modifier)
        HomeWidget.WEATHER -> WeatherCard(modifier)
        HomeWidget.MEDIA -> NowPlayingCard(modifier)
        HomeWidget.EV_BATTERY -> EvBatteryWidget(onOpen = onOpenEv, modifier = modifier)
    }
}

/** The normal home row: the user's widgets side by side. Long-press to customize. */
@Composable
fun HomeWidgetRow(
    widgets: List<HomeWidget>,
    onOpenEv: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalSpacing.current
    Row(
        modifier = modifier
            .padding(horizontal = s.lg, vertical = s.md)
            .detectLongPressWithoutConsuming(onLongPress),
        horizontalArrangement = Arrangement.spacedBy(s.cardGap),
    ) {
        widgets.forEach { widget ->
            HomeWidgetContent(widget, onOpenEv, Modifier.weight(1f).fillMaxSize())
        }
    }
}

/**
 * Edit mode: pick 2 or 3 widgets and choose which widget goes in each slot
 * (‹ › arrows cycle through the widgets not used elsewhere). The slots show
 * live previews of the real widgets with touches blocked.
 */
@Composable
fun HomeWidgetEditor(
    widgets: List<HomeWidget>,
    onChange: (List<HomeWidget>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalSpacing.current
    Column(modifier = modifier.padding(horizontal = s.lg, vertical = s.md)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Customize home",
                style = MaterialTheme.typography.headlineSmall,
                color = ToyotaColors.OnSurface,
                modifier = Modifier.weight(1f),
            )
            SegmentedChoice(
                options = listOf(2, 3),
                selected = widgets.size,
                label = { "$it widgets" },
                onSelect = { count ->
                    onChange(
                        if (count < widgets.size) {
                            widgets.take(count)
                        } else {
                            widgets + HomeWidget.entries.first { it !in widgets }
                        },
                    )
                },
            )
            Spacer(Modifier.size(s.lg))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(ToyotaColors.AppRailIconActiveBg)
                    .clickable { onDone() }
                    .padding(horizontal = 28.dp, vertical = 10.dp),
            ) {
                Text("Done", color = ToyotaColors.AppRailIconActive, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(s.md))
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(s.cardGap)) {
            widgets.forEachIndexed { index, widget ->
                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        HomeWidgetContent(widget, onOpenEv = {}, modifier = Modifier.fillMaxSize())
                        // Block touches on the preview.
                        Box(
                            Modifier
                                .matchParentSizeCompat()
                                .clip(RoundedCornerShape(s.cardCorner))
                                .background(ToyotaColors.Background.copy(alpha = 0.35f))
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(pass = PointerEventPass.Initial).consume()
                                    }
                                },
                        )
                    }
                    Spacer(Modifier.height(s.sm))
                    SlotPicker(
                        widget = widget,
                        onCycle = { delta ->
                            val choices = HomeWidget.entries.filter { it == widget || it !in widgets }
                            val next = choices[(choices.indexOf(widget) + delta).mod(choices.size)]
                            onChange(widgets.toMutableList().also { it[index] = next })
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SlotPicker(widget: HomeWidget, onCycle: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(ToyotaColors.SurfaceVariant),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArrowButton(Icons.Filled.ChevronLeft) { onCycle(-1) }
        Text(
            widget.label,
            color = ToyotaColors.OnSurface,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        ArrowButton(Icons.Filled.ChevronRight) { onCycle(1) }
    }
}

@Composable
private fun ArrowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(56.dp).clip(CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = ToyotaColors.OnSurface, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(ToyotaColors.SurfaceVariant)
            .padding(4.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) ToyotaColors.AppRailIconActiveBg else ToyotaColors.SurfaceVariant)
                    .clickable { onSelect(option) }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text(
                    label(option),
                    color = if (isSelected) ToyotaColors.AppRailIconActive else ToyotaColors.OnSurface,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/** Navigation widget: opens the installed maps app (e.g. Organic Maps). */
@Composable
fun NavigationWidget(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mapsApp = remember { findMapsApp(context) }
    BigCard(
        backgroundColor = ToyotaColors.NavBg,
        modifier = modifier.clickable { openMaps(context, mapsApp?.first) },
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
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Map, null,
                    tint = ToyotaColors.NavOnBg.copy(alpha = 0.85f),
                    modifier = Modifier.size(120.dp),
                )
            }
            Text(
                "Where to?",
                color = ToyotaColors.NavOnBg,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                mapsApp?.second?.let { "Open $it" } ?: "No maps app installed",
                color = ToyotaColors.NavOnBg.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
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

private fun openMaps(context: Context, pkg: String?) {
    val intent = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) } ?: return
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (t: Throwable) {
        Log.w("NavigationWidget", "openMaps($pkg) failed", t)
    }
}

/**
 * Long-press detector that observes the Initial pass without consuming, so
 * the widgets' own taps keep working while a long-press anywhere on the row
 * enters edit mode.
 */
private fun Modifier.detectLongPressWithoutConsuming(onLongPress: () -> Unit): Modifier =
    pointerInput(onLongPress) {
        val timeout = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = withTimeoutOrNull(timeout) {
                waitForUpOrCancellation(pass = PointerEventPass.Initial)
            }
            if (up == null) onLongPress()
        }
    }

/** fillMaxSize() for an overlay inside a Box whose size is set by its other child. */
private fun Modifier.matchParentSizeCompat(): Modifier = fillMaxSize()
