package com.oabdullo.launcher.feature.ev

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class EvViewModel @Inject constructor(
    private val repo: EvRepository,
) : ViewModel() {

    val state: StateFlow<EvState> = repo.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EvState())

    fun setChargeLimit(percent: Float) { repo.setChargeLimit(percent) }

    fun setCharging(enabled: Boolean) { repo.setCharging(enabled) }

    fun setPortOpen(open: Boolean) { repo.setPortOpen(open) }
}
