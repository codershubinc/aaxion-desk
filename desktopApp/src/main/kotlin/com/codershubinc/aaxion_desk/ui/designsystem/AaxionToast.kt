package com.codershubinc.aaxion_desk.ui.designsystem

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ToastKind { INFO, SUCCESS, WARNING, ERROR }

data class DesktopToastMessage(
    val id: Long = System.nanoTime(),
    val text: String,
    val kind: ToastKind = ToastKind.INFO
)

object AaxionToast {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val _current = MutableStateFlow<DesktopToastMessage?>(null)
    val current: StateFlow<DesktopToastMessage?> = _current.asStateFlow()
    private var dismissJob: Job? = null

    fun show(message: String, kind: ToastKind = ToastKind.INFO, durationMs: Long = 2800L) {
        dismissJob?.cancel()
        val msg = DesktopToastMessage(text = message, kind = kind)
        _current.value = msg
        dismissJob = scope.launch {
            delay(durationMs)
            if (_current.value?.id == msg.id) {
                _current.value = null
            }
        }
    }

    fun success(message: String) = show(message, ToastKind.SUCCESS)
    fun warning(message: String) = show(message, ToastKind.WARNING)
    fun error(message: String) = show(message, ToastKind.ERROR, durationMs = 4000L)
}
