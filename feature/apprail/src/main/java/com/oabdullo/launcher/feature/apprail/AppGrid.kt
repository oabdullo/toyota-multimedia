package com.oabdullo.launcher.feature.apprail

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.oabdullo.launcher.core.design.LocalSpacing
import com.oabdullo.launcher.core.design.ToyotaColors

/**
 * Full-screen "All apps" grid opened from the rail's Apps button. Lists every
 * launchable app on the head unit; tapping one launches it and closes the grid.
 */
@Composable
fun AppGrid(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: AppRailViewModel = hiltViewModel()
    val apps by vm.apps.collectAsStateWithLifecycle()
    AppGridContent(
        apps = apps,
        onAppClick = { app ->
            vm.launchApp(app)
            onDismiss()
        },
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

@Composable
internal fun AppGridContent(
    apps: List<AppRailViewModel.LauncherApp>,
    onAppClick: (AppRailViewModel.LauncherApp) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ToyotaColors.Background)
            .padding(horizontal = s.xl, vertical = s.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "All apps",
                style = MaterialTheme.typography.headlineSmall,
                color = ToyotaColors.OnSurface,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ToyotaColors.SurfaceVariant)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = ToyotaColors.OnSurface,
                )
            }
        }
        Spacer(modifier = Modifier.height(s.lg))
        if (apps.isEmpty()) {
            Text(
                text = "No apps found",
                color = ToyotaColors.OnSurfaceMuted,
                modifier = Modifier.padding(top = s.xl),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(s.md),
                verticalArrangement = Arrangement.spacedBy(s.md),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(apps, key = { it.component.flattenToString() }) { app ->
                    AppTile(app = app, onClick = { onAppClick(app) })
                }
            }
        }
    }
}

@Composable
private fun AppTile(
    app: AppRailViewModel.LauncherApp,
    onClick: () -> Unit,
) {
    val s = LocalSpacing.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(s.lg))
            .background(ToyotaColors.Surface)
            .clickable { onClick() }
            .padding(vertical = s.lg, horizontal = s.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(s.sm))
        Text(
            text = app.label,
            color = ToyotaColors.OnSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
