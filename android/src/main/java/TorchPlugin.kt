package com.plugin.torch

import android.app.Activity
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import app.tauri.Logger
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import org.json.JSONObject
import kotlin.math.roundToInt

private const val ERROR_NOT_AVAILABLE = "The torch is not available on this device"
private const val ERROR_LEVEL_NOT_SUPPORTED =
    "The torch level can't be controlled on this device (it needs Android 13 or newer and a flash unit with adjustable strength)"
private const val ERROR_SCANNER_LEVEL_NOT_SUPPORTED =
    "The torch level can't be controlled through the camera used by the barcode scanner"
private const val SCANNER_PLUGIN_CLASS = "app.tauri.barcodescanner.BarcodeScannerPlugin"

@InvokeArg
class LevelArgs {
    var level: Double = 0.0
}

/** Maps a level in `0 < level <= 1` to a strength level in `1..max`. */
private fun toStrengthLevel(level: Double, max: Int): Int = (level * max).roundToInt().coerceIn(1, max)

/** Maps a strength level in `1..max` to a level in `0 < level <= 1`. */
private fun toLevel(strengthLevel: Int, max: Int): Double = strengthLevel.coerceIn(1, max).toDouble() / max

@TauriPlugin
class TorchPlugin(private val activity: Activity) : Plugin(activity) {
    private val cameraManager =
        activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    // the camera whose flash unit is used as the torch, or null if the device has none
    private val torchCameraId: String? = findTorchCameraId()

    private val maxStrengthLevel: Int? = findMaxStrengthLevel()

    // the system-reported state of the torch, kept in sync by torchCallback so changes made by
    // the system or other apps are reflected
    @Volatile
    private var torchEnabled = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) torchEnabled = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) torchEnabled = false
        }
    }

    init {
        if (torchCameraId != null) {
            cameraManager.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        }
    }

    override fun onDestroy(activity: AppCompatActivity) {
        cameraManager.unregisterTorchCallback(torchCallback)
    }

    private fun findTorchCameraId(): String? {
        return try {
            val withFlash = cameraManager.cameraIdList.filter {
                cameraManager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            withFlash.firstOrNull {
                cameraManager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: withFlash.firstOrNull()
        } catch (e: Exception) {
            Logger.error("Failed to look up the camera flash unit: ${e.message}")
            null
        }
    }

    private fun findMaxStrengthLevel(): Int? {
        val cameraId = torchCameraId ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try {
            cameraManager.getCameraCharacteristics(cameraId)
                .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
                ?.takeIf { it > 1 }
        } catch (e: Exception) {
            Logger.error("Failed to look up the torch strength levels: ${e.message}")
            null
        }
    }

    // The camera of an active barcode scan, if the barcode scanner plugin is installed and scanning.
    private fun findScannerCamera(): ScannerCamera? {
        val camera = try {
            Class.forName(SCANNER_PLUGIN_CLASS).getMethod("getActiveCamera").invoke(null)
        } catch (e: Exception) {
            null
        } ?: return null
        return ScannerCamera(camera)
    }

    private fun isTorchOn(): Boolean = findScannerCamera()?.torchEnabled ?: torchEnabled

    private fun setTorch(invoke: Invoke, enabled: Boolean, onSuccess: () -> Unit) {
        val action = if (enabled) "enable" else "disable"

        val scannerCamera = findScannerCamera()
        if (scannerCamera != null) {
            if (!scannerCamera.hasFlashUnit) {
                invoke.reject("The camera used by the barcode scanner has no flash unit")
                return
            }
            scannerCamera.setTorch(enabled, ContextCompat.getMainExecutor(activity)) { error ->
                if (error == null) {
                    onSuccess()
                } else {
                    invoke.reject("Failed to $action the torch: ${error.message}")
                }
            }
            return
        }

        val cameraId = torchCameraId
        if (cameraId == null) {
            invoke.reject(ERROR_NOT_AVAILABLE)
            return
        }
        try {
            cameraManager.setTorchMode(cameraId, enabled)
            torchEnabled = enabled
            onSuccess()
        } catch (e: Exception) {
            rejectCameraError(invoke, "$action the torch", e)
        }
    }

    private fun rejectCameraError(invoke: Invoke, action: String, e: Exception) {
        if (e is CameraAccessException &&
            (e.reason == CameraAccessException.CAMERA_IN_USE || e.reason == CameraAccessException.MAX_CAMERAS_IN_USE)
        ) {
            invoke.reject("Failed to $action: the camera is in use by another app")
        } else {
            invoke.reject("Failed to $action: ${e.message}")
        }
    }

    @Command
    fun enable(invoke: Invoke) {
        setTorch(invoke, true) { invoke.resolve() }
    }

    @Command
    fun disable(invoke: Invoke) {
        setTorch(invoke, false) { invoke.resolve() }
    }

    @Command
    fun toggle(invoke: Invoke) {
        val enabled = !isTorchOn()
        setTorch(invoke, enabled) {
            val result = JSObject()
            result.put("enabled", enabled)
            invoke.resolve(result)
        }
    }

    @Command
    fun isAvailable(invoke: Invoke) {
        val result = JSObject()
        result.put("available", torchCameraId != null)
        invoke.resolve(result)
    }

    @Command
    fun isEnabled(invoke: Invoke) {
        val result = JSObject()
        result.put("enabled", isTorchOn())
        invoke.resolve(result)
    }

    @Command
    fun setLevel(invoke: Invoke) {
        val level = invoke.parseArgs(LevelArgs::class.java).level
        if (!(level > 0.0 && level <= 1.0)) {
            invoke.reject("The torch level must be greater than 0 and at most 1, got $level")
            return
        }

        val scannerCamera = findScannerCamera()
        if (scannerCamera != null) {
            val max = scannerCamera.maxTorchStrengthLevel
            if (max == null) {
                invoke.reject(ERROR_SCANNER_LEVEL_NOT_SUPPORTED)
                return
            }
            scannerCamera.setTorchStrength(toStrengthLevel(level, max), ContextCompat.getMainExecutor(activity)) { error ->
                if (error == null) {
                    invoke.resolve()
                } else {
                    invoke.reject("Failed to set the torch level: ${error.message}")
                }
            }
            return
        }

        val cameraId = torchCameraId
        if (cameraId == null) {
            invoke.reject(ERROR_NOT_AVAILABLE)
            return
        }
        val max = maxStrengthLevel
        if (max == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            invoke.reject(ERROR_LEVEL_NOT_SUPPORTED)
            return
        }
        try {
            cameraManager.turnOnTorchWithStrengthLevel(cameraId, toStrengthLevel(level, max))
            torchEnabled = true
            invoke.resolve()
        } catch (e: Exception) {
            rejectCameraError(invoke, "set the torch level", e)
        }
    }

    @Command
    fun getLevel(invoke: Invoke) {
        val level: Double?
        val scannerCamera = findScannerCamera()
        if (scannerCamera != null) {
            val max = scannerCamera.maxTorchStrengthLevel
            level = when {
                max == null -> null
                !scannerCamera.torchEnabled -> 0.0
                else -> scannerCamera.torchStrengthLevel?.let { toLevel(it, max) }
            }
        } else {
            val cameraId = torchCameraId
            val max = maxStrengthLevel
            level = when {
                cameraId == null || max == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> null
                !torchEnabled -> 0.0
                else -> try {
                    toLevel(cameraManager.getTorchStrengthLevel(cameraId), max)
                } catch (e: Exception) {
                    rejectCameraError(invoke, "read the torch level", e)
                    return
                }
            }
        }
        val result = JSObject()
        result.put("level", level ?: JSONObject.NULL)
        invoke.resolve(result)
    }

    @Command
    fun isLevelSupported(invoke: Invoke) {
        val scannerCamera = findScannerCamera()
        val supported = if (scannerCamera != null) {
            scannerCamera.maxTorchStrengthLevel != null
        } else {
            maxStrengthLevel != null
        }
        val result = JSObject()
        result.put("supported", supported)
        invoke.resolve(result)
    }
}
