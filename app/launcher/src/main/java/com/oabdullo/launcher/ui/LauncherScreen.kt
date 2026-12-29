package com.oabdullo.launcher.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oabdullo.launcher.core.design.LocalSpacing
import com.oabdullo.launcher.core.design.ToyotaColors
import com.oabdullo.launcher.feature.apprail.AppGrid
import com.oabdullo.launcher.feature.apprail.AppRail
import com.oabdullo.launcher.feature.ev.EvChargeScreen
import com.oabdullo.launcher.feature.hvac.HvacStrip
import com.oabdullo.launcher.feature.topstatus.TopStatusBar
import com.oabdullo.launcher.feature.uxrestrictions.UxRestrictionsScrim
import com.oabdullo.launcher.home.HomeWidget
import com.oabdullo.launcher.home.HomeWidgetEditor
import com.oabdullo.launcher.home.HomeWidgetRow
import com.oabdullo.launcher.quickmenu.QuickControlMenu
import com.oabdullo.launcher.remote.RemoteBanner
import com.oabdullo.launcher.remote.RemoteCommandHandler
import com.oabdullo.launcher.settings.LauncherSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** What fills the area between the rail and the HVAC strip. */
private enum class MainArea { HOME, EDIT_HOME, ALL_APPS, EV_CHARGE }

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: LauncherSettings,
    remote: RemoteCommandHandler,
) : ViewModel() {
    val widgets: StateFlow<List<HomeWidget>> = settings.homeWidgets
    val remoteBanner: StateFlow<RemoteBanner?> = remote.banner
    fun setWidgets(widgets: List<HomeWidget>) = settings.setHomeWidgets(widgets)
}

@Composable
fun LauncherScreen() {
    val s = LocalSpacing.current
    val homeVm: HomeViewModel = hiltViewModel()
    val widgets by homeVm.widgets.collectAsStateWithLifecycle()
    val banner by homeVm.remoteBanner.collectAsStateWithLifecycle()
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

            banner?.let { RemoteCommandBanner(it, Modifier.align(Alignment.TopCenter)) }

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

/** Toast-style banner when a Remote Connect command is executed on the car. */
@Composable
private fun RemoteCommandBanner(banner: RemoteBanner, modifier: Modifier = Modifier) {
    val s = LocalSpacing.current
    Row(
        modifier = modifier
            .padding(top = s.topBarHeight + s.sm)
            .clip(RoundedCornerShape(20.dp))
            .background(if (banner.success) ToyotaColors.AppRailIconActiveBg else ToyotaColors.HvacAccentRed)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.PhoneAndroid, null, tint = Color.White, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Remote: ${banner.title}", color = Color.White, style = MaterialTheme.typography.titleMedium)
            if (banner.detail.isNotBlank()) {
                Text(banner.detail, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Empty box used by previews when a real composable is not yet wired. */
@Composable
internal fun PreviewSurface(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(ToyotaColors.Background)) { content() }
}
