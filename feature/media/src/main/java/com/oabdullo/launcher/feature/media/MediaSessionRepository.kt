package com.oabdullo.launcher.feature.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges the system's media sessions (Spotify, the AAOS Radio app, Bluetooth
 * audio, ...) into Flows for the Now Playing card.
 *
 * Requires the privileged android.permission.MEDIA_CONTENT_CONTROL, granted
 * because the launcher is installed in /system/priv-app with a privapp
 * allowlist (see aosp/vendor/headunit). With it we can pass a null listener
 * component to getActiveSessions and control any app's session - the same
 * pattern Android Auto uses for its mini-player.
 */
@Singleton
class MediaSessionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Emits the session the card should show: the one that is currently
     * playing if any, otherwise the highest-priority active session (the
     * system orders them by most recently active), or null if there is none.
     */
    fun observeTopSession(): Flow<MediaController?> = callbackFlow {
        val msm = context.getSystemService(MediaSessionManager::class.java)
        if (msm == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val emit = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            trySend(pickSession(controllers.orEmpty()))
        }
        try {
            // null component = system app / holder of MEDIA_CONTENT_CONTROL.
            trySend(pickSession(msm.getActiveSessions(null as ComponentName?)))
            msm.addOnActiveSessionsChangedListener(emit, null, mainHandler)
        } catch (sec: SecurityException) {
            // Expected when the launcher isn't a privileged system app.
            Log.i(
                TAG,
                "No MEDIA_CONTENT_CONTROL grant (${sec.message}); Now Playing stays empty. " +
                    "Install as a priv-app to mirror real media sessions.",
            )
            trySend(null)
        }
        awaitClose { runCatching { msm.removeOnActiveSessionsChangedListener(emit) } }
    }.distinctUntilChanged { a, b -> a?.sessionToken == b?.sessionToken }

    /**
     * Live state of one session: re-emits on every track change, play/pause,
     * seek or capability change, via MediaController.Callback.
     */
    fun observeState(controller: MediaController): Flow<MediaState> = callbackFlow {
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                trySend(snapshot(controller))
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                trySend(snapshot(controller))
            }

            override fun onSessionDestroyed() {
                trySend(MediaState())
            }
        }
        trySend(snapshot(controller))
        controller.registerCallback(callback, mainHandler)
        awaitClose { controller.unregisterCallback(callback) }
    }

    private fun pickSession(controllers: List<MediaController>): MediaController? =
        controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()

    private fun snapshot(controller: MediaController): MediaState {
        val md = controller.metadata
        val pb = controller.playbackState
        val actions = pb?.actions ?: 0L
        val (label, icon) = appInfo(controller.packageName)
        return MediaState(
            hasSession = true,
            packageName = controller.packageName,
            appLabel = label,
            appIcon = icon,
            title = md?.text(MediaMetadata.METADATA_KEY_TITLE)
                ?: md?.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: "",
            artist = md?.text(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: md?.text(MediaMetadata.METADATA_KEY_ALBUM)
                ?: "",
            albumArt = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            albumArtUri = md?.text(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                ?: md?.text(MediaMetadata.METADATA_KEY_ART_URI)
                ?: md?.text(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),
            isPlaying = pb?.state == PlaybackState.STATE_PLAYING ||
                pb?.state == PlaybackState.STATE_BUFFERING,
            canSkipPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
            positionMs = pb?.position?.coerceAtLeast(0L) ?: 0L,
            positionUpdatedAt = pb?.lastPositionUpdateTime ?: 0L,
            playbackSpeed = pb?.playbackSpeed ?: 1f,
        )
    }

    private val appInfoCache = HashMap<String, Pair<String?, Bitmap?>>()

    private fun appInfo(pkg: String): Pair<String?, Bitmap?> = appInfoCache.getOrPut(pkg) {
        runCatching {
            val pm = context.packageManager
            val ai = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(ai).toString() to pm.getApplicationIcon(ai).toBitmap(96, 96)
        }.getOrDefault(null to null)
    }

    private fun MediaMetadata.text(key: String): String? =
        getString(key)?.takeIf { it.isNotBlank() }

    private companion object { const val TAG = "MediaSessionRepository" }
}
