package com.oabdullo.launcher.settings

import android.content.Context
import com.oabdullo.launcher.home.HomeWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Launcher preferences that survive reboots: light/dark mode and the home
 * screen's widget layout (2 or 3 widgets, in order). Backed by
 * SharedPreferences, exposed as StateFlows for Compose.
 */
@Singleton
class LauncherSettings @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("launcher_settings", Context.MODE_PRIVATE)

    private val _darkMode = MutableStateFlow(prefs.getBoolean(KEY_DARK, true))
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _homeWidgets = MutableStateFlow(loadWidgets())
    val homeWidgets: StateFlow<List<HomeWidget>> = _homeWidgets.asStateFlow()

    fun setDarkMode(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK, dark).apply()
        _darkMode.value = dark
    }

    fun setHomeWidgets(widgets: List<HomeWidget>) {
        val valid = widgets.distinct().take(MAX_WIDGETS)
        if (valid.size < MIN_WIDGETS) return
        prefs.edit().putString(KEY_WIDGETS, valid.joinToString(",") { it.name }).apply()
        _homeWidgets.value = valid
    }

    private fun loadWidgets(): List<HomeWidget> {
        val saved = prefs.getString(KEY_WIDGETS, null)
            ?.split(",")
            ?.mapNotNull { name -> HomeWidget.entries.firstOrNull { it.name == name } }
            ?.distinct()
        return if (saved != null && saved.size in MIN_WIDGETS..MAX_WIDGETS) saved else DEFAULT_WIDGETS
    }

    companion object {
        const val MIN_WIDGETS = 2
        const val MAX_WIDGETS = 3
        val DEFAULT_WIDGETS = listOf(HomeWidget.DRIVE_MODE, HomeWidget.WEATHER, HomeWidget.MEDIA)
        private const val KEY_DARK = "dark_mode"
        private const val KEY_WIDGETS = "home_widgets"
    }
}
