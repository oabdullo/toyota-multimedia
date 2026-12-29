package com.oabdullo.launcher.feature.media

import android.graphics.Bitmap

/**
 * Snapshot of the active media session (e.g. Spotify) for the Now Playing card.
 *
 * Position is stored as (positionMs at positionUpdatedAt, speed) - exactly what
 * PlaybackState reports - so the UI can extrapolate the progress bar locally
 * instead of polling the session every second.
 */
data class MediaState(
    val hasSession: Boolean = false,
    /** Package of the media app owning the session, e.g. com.spotify.music. */
    val packageName: String? = null,
    val appLabel: String? = null,
    val appIcon: Bitmap? = null,
    val title: String = "",
    val artist: String = "",
    /** Embedded album art, if the app sends a bitmap. */
    val albumArt: Bitmap? = null,
    /** Album art URI (content:// or https://), if the app sends a link instead. */
    val albumArtUri: String? = null,
    val isPlaying: Boolean = false,
    val canSkipPrev: Boolean = false,
    val canSkipNext: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    /** SystemClock.elapsedRealtime() at which positionMs was valid. */
    val positionUpdatedAt: Long = 0L,
    val playbackSpeed: Float = 1f,
) {
    val hasTrack: Boolean get() = hasSession && title.isNotBlank()
}
