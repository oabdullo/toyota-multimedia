package com.oabdullo.launcher.feature.apprail

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the left rail: launches the primary slots, and provides the "All apps"
 * grid (every launchable activity on the head unit, e.g. Spotify after it is
 * sideloaded).
 *
 * The grid uses [LauncherApps] - the same API AOSP launchers use - rather than
 * a raw PackageManager query: it returns one entry per launchable activity for
 * the current user and has a callback for installs/removals/updates, so the
 * grid refreshes without a reboot.
 */
@HiltViewModel
class AppRailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val user: UserHandle = Process.myUserHandle()

    private val _apps = MutableStateFlow<List<LauncherApp>>(emptyList())
    /** All launchable apps except this launcher, sorted by label. */
    val apps: StateFlow<List<LauncherApp>> = _apps.asStateFlow()

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refreshApps()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refreshApps()
    }

    init {
        launcherApps.registerCallback(packageCallback, Handler(Looper.getMainLooper()))
        refreshApps()
    }

    override fun onCleared() {
        launcherApps.unregisterCallback(packageCallback)
    }

    /**
     * Walk the slot's intent chain and start the first one that resolves
     * to an installed Activity. We start from Application context so
     * FLAG_ACTIVITY_NEW_TASK is required - we add it uniformly here so the
     * slot definitions don't have to remember.
     */
    fun launch(slot: RailSlot) {
        if (slot.intents.isEmpty()) return // home / apps are handled by the UI
        if (slot.id == RailSlots.Nav.id && launchRealMapsApp()) return
        val pm = context.packageManager
        for (raw in slot.intents) {
            val intent = Intent(raw).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(pm) == null) continue
            try {
                context.startActivity(intent)
                return
            } catch (t: Throwable) {
                Log.w(TAG, "launch(${slot.id}) failed for $intent", t)
            }
        }
        Log.w(TAG, "launch(${slot.id}) - no intent in chain resolved")
    }

    /**
     * Nav: open a real maps app (Organic Maps, Google Maps, Waze, ...) on its
     * normal start screen. Stock AAOS ships com.android.car.mapsplaceholder,
     * which claims CATEGORY_APP_MAPS but is only a stub, so we look for apps
     * that handle geo: URIs instead and skip the placeholder. Returns false
     * if there is none, so the slot's intent chain runs as the fallback.
     */
    private fun launchRealMapsApp(): Boolean {
        val pm = context.packageManager
        val geo = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0"))
        val pkg = pm.queryIntentActivities(geo, PackageManager.ResolveInfoFlags.of(0L))
            .map { it.activityInfo.packageName }
            .firstOrNull { it != MAPS_PLACEHOLDER && it != context.packageName }
            ?: return false
        val launch = pm.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (t: Throwable) {
            Log.w(TAG, "launchRealMapsApp($pkg) failed", t)
            false
        }
    }

    /** Start the exact activity tapped in the All apps grid. */
    fun launchApp(app: LauncherApp) {
        try {
            launcherApps.startMainActivity(app.component, user, null, null)
        } catch (t: Throwable) {
            Log.w(TAG, "launchApp(${app.component}) failed", t)
        }
    }

    private fun refreshApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val iconPx = (ICON_DP * context.resources.displayMetrics.density).toInt()
            _apps.value = launcherApps.getActivityList(null, user)
                .filter { it.componentName.packageName != context.packageName } // exclude ourselves
                .mapNotNull { info ->
                    runCatching {
                        LauncherApp(
                            label = info.label.toString(),
                            component = info.componentName,
                            icon = info.getBadgedIcon(0).toBitmap(iconPx, iconPx).asImageBitmap(),
                        )
                    }.onFailure { Log.w(TAG, "skipping ${info.componentName}", it) }.getOrNull()
                }
                .sortedBy { it.label.lowercase() }
        }
    }

    data class LauncherApp(
        val label: String,
        val component: ComponentName,
        val icon: ImageBitmap,
    )

    private companion object {
        const val TAG = "AppRailViewModel"
        const val ICON_DP = 64
        const val MAPS_PLACEHOLDER = "com.android.car.mapsplaceholder"
    }
}
