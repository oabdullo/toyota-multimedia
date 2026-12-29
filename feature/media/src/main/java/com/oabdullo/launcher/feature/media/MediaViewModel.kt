package com.oabdullo.launcher.feature.media

import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MediaViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: MediaSessionRepository,
) : ViewModel() {

    private val controllerFlow = MutableStateFlow<MediaController?>(null)

    init {
        viewModelScope.launch {
            repo.observeTopSession().collect { controllerFlow.value = it }
        }
    }

    /** Follows the top session and every metadata/playback change inside it. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<MediaState> = controllerFlow
        .flatMapLatest { c -> if (c == null) flowOf(MediaState()) else repo.observeState(c) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MediaState())

    fun togglePlay() {
        val c = controllerFlow.value
        if (c == null) {
            openMediaApp() // nothing to control yet - open the player instead
            return
        }
        if (state.value.isPlaying) c.transportControls.pause() else c.transportControls.play()
    }

    fun skipNext() = controllerFlow.value?.transportControls?.skipToNext()

    fun skipPrev() = controllerFlow.value?.transportControls?.skipToPrevious()

    /**
     * Opens the app that owns the session; with no session, Spotify if it is
     * installed, else whatever the system offers as the music app.
     */
    fun openMediaApp() {
        val pm = context.packageManager
        val pkg = controllerFlow.value?.packageName ?: SPOTIFY.takeIf {
            pm.getLaunchIntentForPackage(it) != null
        }
        val intent = pkg?.let { pm.getLaunchIntentForPackage(it) }
            ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (t: Throwable) {
            Log.w(TAG, "openMediaApp failed for $intent", t)
        }
    }

    private companion object {
        const val TAG = "MediaViewModel"
        const val SPOTIFY = "com.spotify.music"
    }
}
