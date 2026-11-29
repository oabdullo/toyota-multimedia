package com.toyota.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.toyota.launcher.core.design.LocalSpacing
import com.toyota.launcher.core.design.ToyotaColors
import com.toyota.launcher.feature.apprail.AppGrid
import com.toyota.launcher.feature.apprail.AppRail
import com.toyota.launcher.feature.ev.EvChargeScreen
import com.toyota.launcher.feature.hvac.HvacStrip
import com.toyota.launcher.feature.topstatus.TopStatusBar
import com.toyota.launcher.feature.uxrestrictions.UxRestrictionsScrim
import com.toyota.launcher.home.HomeWidget
import com.toyota.launcher.home.HomeWidgetEditor
import com.toyota.launcher.home.HomeWidgetRow
import com.toyota.launcher.quickmenu.QuickControlMenu
import com.toyota.launcher.settings.LauncherSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** What fills the area between the rail and the HVAC strip. */
private enum class MainArea { HOME, EDIT_HOME, ALL_APPS, EV_CHARGE }

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: LauncherSettings,
) : ViewModel() {
    val widgets: StateFlow<List<HomeWidget>> = settings.homeWidgets
    fun setWidgets(widgets: List<HomeWidget>) = settings.setHomeWidgets(widgets)
}

@Composable
fun LauncherScreen() {
    val s = LocalSpacing.current
    val homeVm: HomeViewModel = hiltViewModel()
    val widgets by homeVm.widgets.collectAsStateWithLifecycle()
    var area by rememberSaveable { mutableStateOf(MainArea.HOME) }
    var showQuickMenu by rememberSaveable { mutableStateOf(false) }

    UxRestrictionsScrim {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ToyotaColors.Background),
            ) {
                TopStatusBar(
                    onOpenQuickMenu = { showQuickMenu = true },
                    modifier = Modifier.height(s.topBarHeight),
                )

                Row(modifier = Modifier.weight(1f)) {
                    AppRail(
                        onOpenApps = { area = MainArea.ALL_APPS },
                        onOpenEv = { area = MainArea.EV_CHARGE },
                        modifier = Modifier.width(s.appRailWidth),
                    )
                    // Rail + HVAC strip stay visible; only this area changes.
                    val areaModifier = Modifier.weight(1f).fillMaxSize()
                    when (area) {
                        MainArea.HOME -> HomeWidgetRow(
                            widgets = widgets,
                            onOpenEv = { area = MainArea.EV_CHARGE },
                            onLongPress = { area = MainArea.EDIT_HOME },
                            modifier = areaModifier,
                        )
                        MainArea.EDIT_HOME -> HomeWidgetEditor(
                            widgets = widgets,
                            onChange = homeVm::setWidgets,
                            onDone = { area = MainArea.HOME },
                            modifier = areaModifier,
                        )
                        MainArea.ALL_APPS -> AppGrid(
                            onDismiss = { area = MainArea.HOME },
                            modifier = areaModifier,
                        )
                        MainArea.EV_CHARGE -> EvChargeScreen(
                            onDismiss = { area = MainArea.HOME },
                            modifier = areaModifier,
                        )
                    }
                }

                HvacStrip(modifier = Modifier.height(s.hvacStripHeight))

                // Hairline below HVAC strip mimicking reference screenshot
                Spacer(modifier = Modifier.height(s.xs).background(ToyotaColors.OutlineSubtle))
            }

            if (showQuickMenu) {
                QuickControlMenu(
                    onDismiss = { showQuickMenu = false },
                    onCustomizeHome = {
                        showQuickMenu = false
                        area = MainArea.EDIT_HOME
                    },
                )
            }
        }
    }
}

/** Empty box used by previews when a real composable is not yet wired. */
@Composable
internal fun PreviewSurface(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(ToyotaColors.Background)) { content() }
}
