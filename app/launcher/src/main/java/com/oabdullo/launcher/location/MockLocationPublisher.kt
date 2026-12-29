package com.oabdullo.launcher.location

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.SystemClock
import android.util.Log
import com.oabdullo.launcher.core.connect.ConnectedServicesClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mock vehicle position for the demo head unit (the Raspberry Pi has no GNSS).
 *
 * Registers test providers for gps / network / fused and publishes the car's
 * position once a second, so every app (Organic Maps, weather, the launcher)
 * sees it - the same role a GNSS HAL plays in a real vehicle. The position
 * comes from the connected-services backend's drive simulation when it is
 * reachable, else a fixed fix at Toyota Motor North America HQ,
 * 6565 Headquarters Drive, Plano, TX.
 *
 * Android only accepts test locations from the app selected as the mock
 * location app. Grant it once per user over adb:
 *
 *   adb shell appops set --user 10 com.oabdullo.launcher android:mock_location allow
 *
 * Without that grant this logs a hint and does nothing.
 */
@Singleton
class MockLocationPublisher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connected: ConnectedServicesClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false

    fun start() {
        if (started || !ENABLED) return
        val lm = context.getSystemService(LocationManager::class.java) ?: return
        val providers = PROVIDERS.filter { addProvider(lm, it) }
        if (providers.isEmpty()) return
        started = true
        Log.i(TAG, "Publishing mock location ${LAT},${LON} on $providers")
        scope.launch {
            while (isActive) {
                providers.forEach { publish(lm, it) }
                delay(PUBLISH_INTERVAL_MS)
            }
        }
    }

    private fun addProvider(lm: LocationManager, provider: String): Boolean = try {
        runCatching { lm.removeTestProvider(provider) } // clean up a previous run
        lm.addTestProvider(
            provider,
            ProviderProperties.Builder()
                .setHasNetworkRequirement(false)
                .setHasSatelliteRequirement(false)
                .setHasCellRequirement(false)
                .setHasMonetaryCost(false)
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build(),
        )
        lm.setTestProviderEnabled(provider, true)
        true
    } catch (sec: SecurityException) {
        Log.i(
            TAG,
            "Mock location not allowed for $provider (${sec.message}). Run: adb shell appops set " +
                "--user <user> ${context.packageName} android:mock_location allow",
        )
        false
    } catch (t: Throwable) {
        Log.w(TAG, "addTestProvider($provider) failed", t)
        false
    }

    private fun publish(lm: LocationManager, provider: String) {
        val cloud = connected.vehicle.value
        val fix = Location(provider).apply {
            latitude = cloud?.lat ?: LAT
            longitude = cloud?.lon ?: LON
            altitude = ALTITUDE_M
            accuracy = ACCURACY_M
            speed = cloud?.speedMps ?: 0f
            bearing = cloud?.headingDeg ?: 0f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        runCatching { lm.setTestProviderLocation(provider, fix) }
            .onFailure { Log.w(TAG, "setTestProviderLocation($provider) failed", it) }
    }

    companion object {
        /** Set false to use a real GNSS HAL instead of the mock position. */
        const val ENABLED = true

        /** Toyota/Lexus lobby, 6565 Headquarters Dr, Plano, TX 75024 (OpenStreetMap). */
        const val LAT = 33.0828732
        const val LON = -96.8403536
        const val ALTITUDE_M = 207.0
        const val ACCURACY_M = 5f
        const val ADDRESS = "6565 Headquarters Dr, Plano, TX"

        private val PROVIDERS = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.FUSED_PROVIDER,
        )
        private const val PUBLISH_INTERVAL_MS = 1_000L
        private const val TAG = "MockLocation"
    }
}
