package com.oabdullo.launcher.feature.media

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.oabdullo.launcher.core.design.BigCard
import com.oabdullo.launcher.core.design.LocalSpacing
import com.oabdullo.launcher.core.design.ToyotaColors
import kotlinx.coroutines.delay

/**
 * Now Playing card. Mirrors whichever app holds the active media session
 * (Spotify, the Radio app, Bluetooth audio, ...): app name + icon, album art,
 * title/artist, a live progress bar, and prev / play-pause / next controls
 * that drive the session's TransportControls. Tapping the art opens the app.
 */
@Composable
fun NowPlayingCard(modifier: Modifier = Modifier) {
    val vm: MediaViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    NowPlayingCardContent(
        state = state,
        onPlayPause = vm::togglePlay,
        onPrev = { vm.skipPrev() },
        onNext = { vm.skipNext() },
        onOpenApp = vm::openMediaApp,
        modifier = modifier,
    )
}

@Composable
internal fun NowPlayingCardContent(
    state: MediaState,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = LocalSpacing.current
    BigCard(backgroundColor = ToyotaColors.MediaBg, modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            Header(state)

            // Album art: square, as large as the remaining height allows.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = s.md),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.18f))
                        .clickable { onOpenApp() },
                    contentAlignment = Alignment.Center,
                ) {
                    AlbumArt(state)
                }
            }

            Text(
                text = when {
                    state.hasTrack -> state.title
                    state.hasSession -> "Ready to play"
                    else -> "Nothing playing"
                },
                color = ToyotaColors.MediaOnBg,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when {
                    state.hasTrack -> state.artist
                    state.hasSession -> "Press play to resume ${state.appLabel ?: ""}".trim()
                    else -> "Tap the art to open your music app"
                },
                color = ToyotaColors.MediaOnBg.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(s.sm))
            ProgressBar(state)
            Spacer(modifier = Modifier.height(s.sm))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MediaButton(Icons.Filled.SkipPrevious, enabled = state.canSkipPrev, onClick = onPrev)
                MediaButton(
                    icon = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    enabled = true,
                    onClick = onPlayPause,
                    isPrimary = true,
                )
                MediaButton(Icons.Filled.SkipNext, enabled = state.canSkipNext, onClick = onNext)
            }
        }
    }
}

@Composable
private fun Header(state: MediaState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val icon = state.appIcon
        if (icon != null) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(22.dp).clip(CircleShape),
            )
        } else {
            Icon(
                Icons.Filled.MusicNote, null,
                tint = ToyotaColors.MediaOnBg,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = state.appLabel ?: "Media",
            color = ToyotaColors.MediaOnBg,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun AlbumArt(state: MediaState) {
    val bitmap = state.albumArt
    when {
        bitmap != null -> Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        state.albumArtUri != null -> AsyncImage(
            model = state.albumArtUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        else -> Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = null,
            tint = ToyotaColors.MediaOnBg.copy(alpha = 0.6f),
            modifier = Modifier.size(72.dp),
        )
    }
}

/**
 * Progress extrapolated locally from PlaybackState (position + elapsed time x
 * speed), ticking once a second while playing - no session polling.
 */
@Composable
private fun ProgressBar(state: MediaState) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.isPlaying, state.positionUpdatedAt) {
        while (state.isPlaying) {
            now = SystemClock.elapsedRealtime()
            delay(1_000)
        }
        now = SystemClock.elapsedRealtime()
    }
    val position = if (state.isPlaying && state.positionUpdatedAt > 0) {
        state.positionMs + ((now - state.positionUpdatedAt) * state.playbackSpeed).toLong()
    } else {
        state.positionMs
    }.coerceIn(0L, state.durationMs.coerceAtLeast(0L))
    val fraction = if (state.durationMs > 0) position.toFloat() / state.durationMs else 0f

    Column(modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { fraction },
            color = ToyotaColors.MediaOnBg,
            trackColor = ToyotaColors.MediaOnBg.copy(alpha = 0.25f),
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                text = if (state.durationMs > 0) formatTime(position) else "",
                color = ToyotaColors.MediaOnBg.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (state.durationMs > 0) formatTime(state.durationMs) else "",
                color = ToyotaColors.MediaOnBg.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun MediaButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    isPrimary: Boolean = false,
) {
    val size = if (isPrimary) 56.dp else 44.dp
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isPrimary) Color.Black.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ToyotaColors.MediaOnBg.copy(alpha = if (enabled) 1f else 0.4f),
            modifier = Modifier.size(if (isPrimary) 30.dp else 24.dp),
        )
    }
}
