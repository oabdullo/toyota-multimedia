package com.oabdullo.launcher.quickmenu

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oabdullo.launcher.core.car.CarPropertyRepository
import com.oabdullo.launcher.settings.LauncherSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** ADAS feature toggles exposed by the AAOS 14 VHAL (VehiclePropertyIds values). */
enum class AdasFeature(val label: String, val propId: Int) {
    LANE_KEEP_ASSIST("Lane Keep Assist", 0x11201008),
    LANE_DEPARTURE_WARNING("Lane Departure Warning", 0x11201006),
    BLIND_SPOT_WARNING("Blind Spot Warning", 0x11201004),
    FORWARD_COLLISION_WARNING("Forward Collision Warning", 0x11201002),
    AUTOMATIC_EMERGENCY_BRAKING("Automatic Emergency Braking", 0x11201000),
}

/**
 * Backs the Quick Control Menu: screen brightness (Settings.System, granted
 * to the preinstalled launcher via WRITE_SETTINGS), Bluetooth status, light /
 * dark mode, and ADAS on/off switches written to the VHAL
 * (READ/CONTROL_ADAS_SETTINGS, privileged).
 */
@HiltViewModel
class QuickControlViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val carProps: CarPropertyRepository,
    private val settings: LauncherSettings,
) : ViewModel() {

    val darkMode: StateFlow<Boolean> = settings.darkMode

    val adas: StateFlow<Map<AdasFeature, Boolean>> = combine(
        AdasFeature.entries.map { f ->
            carProps.sharedPropertyFlow<Boolean>(f.propId).onStart { emit(false) }
        },
    ) { values -> AdasFeature.entries.zip(values.toList()).toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _brightness = MutableStateFlow(readBrightness())
    /** 0f..1f */
    val brightness: StateFlow<Float> = _brightness.asStateFlow()

    private val _bluetoothOn = MutableStateFlow(readBluetooth())
    val bluetoothOn: StateFlow<Boolean> = _bluetoothOn.asStateFlow()

    /** Refresh values that can change outside the launcher while the menu was closed. */
    fun refresh() {
        _brightness.value = readBrightness()
        _bluetoothOn.value = readBluetooth()
    }

    fun setDarkMode(dark: Boolean) = settings.setDarkMode(dark)

    fun setAdas(feature: AdasFeature, enabled: Boolean) {
        carProps.write(feature.propId, 0, enabled)
    }

    fun setBrightness(fraction: Float) {
        _brightness.value = fraction
        if (!Settings.System.canWrite(context)) {
            Log.i(TAG, "WRITE_SETTINGS not granted; brightness unchanged")
            return
        }
        val cr = context.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (fraction * 255).toInt().coerceIn(1, 255))
    }

    fun openBluetoothSettings() = launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    private fun launch(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (t: Throwable) {
            Log.w(TAG, "launch($intent) failed", t)
        }
    }

    private fun readBrightness(): Float =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 200) / 255f

    private fun readBluetooth(): Boolean = runCatching {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    }.getOrDefault(false)

    private companion object { const val TAG = "QuickControlViewModel" }
}
