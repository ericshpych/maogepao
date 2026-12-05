package com.pico.notificationpet.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Navigation requests coming from system notifications. */
object AppNavigation {
    private val _openHistoryRequest = MutableStateFlow(false)
    val openHistoryRequest: StateFlow<Boolean> = _openHistoryRequest.asStateFlow()

    fun requestHistory() {
        _openHistoryRequest.value = true
    }

    fun consumeHistoryRequest() {
        _openHistoryRequest.value = false
    }
}
