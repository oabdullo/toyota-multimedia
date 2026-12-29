package com.oabdullo.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.oabdullo.launcher.core.design.HeadUnitLauncherTheme
import com.oabdullo.launcher.settings.LauncherSettings
import com.oabdullo.launcher.ui.LauncherScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Launcher entry point. Declared with category HOME so the system can pick it
 * via `cmd package set-home-activity com.oabdullo.launcher/.MainActivity`.
 *
 * We hide the system bars and own the entire canvas, drawing our own top
 * status strip and bottom HVAC strip. The trade-off (vs. building a custom
 * CarSystemUI APK that owns the real system bars) is documented in the README.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settings: LauncherSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            val dark by settings.darkMode.collectAsState()
            HeadUnitLauncherTheme(darkTheme = dark) {
                LauncherScreen()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowInsetsControllerCompat(window, window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** Don't let HOME key navigate away from us - we are HOME. */
    override fun onBackPressed() = Unit
}
