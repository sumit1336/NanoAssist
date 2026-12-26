package com.nanoassist.app.hardware

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class FlashlightState(
    val available: Boolean = false,
    val isOn: Boolean = false,
    val sosActive: Boolean = false
)

/**
 * Controls the device camera torch using CameraManager.setTorchMode (API 23+).
 * Tracks external changes (e.g., from Quick Settings) via TorchCallback and
 * supports a non-blocking Morse SOS strobe loop.
 */
class FlashlightController(context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val torchCameraId: String? = findFlashCameraId()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sosJob: Job? = null

    private val _state = MutableStateFlow(FlashlightState(available = torchCameraId != null))
    val state: StateFlow<FlashlightState> = _state.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                _state.value = _state.value.copy(isOn = enabled)
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) {
                stopSosInternal()
                _state.value = _state.value.copy(isOn = false)
            }
        }
    }

    init {
        if (torchCameraId != null) {
            try {
                cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
            } catch (_: Exception) {
                // Ignore if camera service is temporarily unavailable
            }
        }
    }

    private fun findFlashCameraId(): String? {
        val manager = cameraManager ?: return null
        return try {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && facingBack
            } ?: manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    fun setFlashlight(on: Boolean): Result<Boolean> {
        val id = torchCameraId
            ?: return Result.failure(IllegalStateException("No flashlight hardware found on this device."))
        stopSosInternal()
        return applyTorchMode(id, on)
    }

    fun toggle(): Result<Boolean> = setFlashlight(!_state.value.isOn)

    fun startSos(): Result<Boolean> {
        val id = torchCameraId
            ?: return Result.failure(IllegalStateException("No flashlight hardware found on this device."))
        stopSosInternal()
        _state.value = _state.value.copy(sosActive = true)

        // Morse SOS: ... --- ...
        val patternMs = listOf(
            200L to true, 200L to false,
            200L to true, 200L to false,
            200L to true, 400L to false,
            600L to true, 200L to false,
            600L to true, 200L to false,
            600L to true, 400L to false,
            200L to true, 200L to false,
            200L to true, 200L to false,
            200L to true, 1200L to false
        )

        sosJob = scope.launch {
            try {
                while (isActive) {
                    for ((duration, on) in patternMs) {
                        if (!isActive) break
                        applyTorchMode(id, on)
                        delay(duration)
                    }
                }
            } finally {
                applyTorchMode(id, false)
                _state.value = _state.value.copy(sosActive = false, isOn = false)
            }
        }
        return Result.success(true)
    }

    fun stopSos(): Result<Boolean> {
        stopSosInternal()
        val id = torchCameraId ?: return Result.success(false)
        return applyTorchMode(id, false)
    }

    private fun stopSosInternal() {
        sosJob?.cancel()
        sosJob = null
        if (_state.value.sosActive) {
            _state.value = _state.value.copy(sosActive = false)
        }
    }

    private fun applyTorchMode(cameraId: String, on: Boolean): Result<Boolean> {
        val manager = cameraManager
            ?: return Result.failure(IllegalStateException("Camera service unavailable."))
        return try {
            manager.setTorchMode(cameraId, on)
            _state.value = _state.value.copy(isOn = on)
            Result.success(on)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun release() {
        stopSosInternal()
        try {
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Exception) {
            // Safe to ignore during teardown
        }
    }
}
