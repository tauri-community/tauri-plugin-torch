package com.plugin.torch

import androidx.camera.core.Camera
import androidx.camera.core.TorchState
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor

/**
 * The camera held by an active barcode scan.
 *
 * While CameraX holds the camera, `CameraManager.setTorchMode` fails with `CAMERA_IN_USE`, so the
 * torch has to go through the camera's own `CameraControl`. This is the only class referencing
 * CameraX, which is only on the classpath when the barcode scanner plugin is; only construct it
 * from a camera returned by [TorchPlugin.findScannerCamera].
 */
internal class ScannerCamera(camera: Any) {
    private val camera = camera as Camera

    val hasFlashUnit: Boolean
        get() = camera.cameraInfo.hasFlashUnit()

    val torchEnabled: Boolean
        get() = camera.cameraInfo.torchState.value == TorchState.ON

    /**
     * The highest torch strength level, or `null` if the torch strength can't be configured.
     *
     * The torch strength APIs were added in CameraX 1.5; with an older CameraX on the classpath
     * they are missing, which is reported as unsupported.
     */
    val maxTorchStrengthLevel: Int?
        get() = try {
            if (camera.cameraInfo.isTorchStrengthSupported) {
                camera.cameraInfo.maxTorchStrengthLevel.takeIf { it > 1 }
            } else {
                null
            }
        } catch (e: LinkageError) {
            null
        }

    /** The torch strength level used while the torch is on. */
    val torchStrengthLevel: Int?
        get() = try {
            camera.cameraInfo.torchStrengthLevel.value
        } catch (e: LinkageError) {
            null
        }

    /** Calls [callback] with `null` once the torch changed, or with the error that prevented it. */
    fun setTorch(enabled: Boolean, executor: Executor, callback: (Throwable?) -> Unit) {
        await(camera.cameraControl.enableTorch(enabled), executor, callback)
    }

    /**
     * Sets the torch strength to [level], in `1..maxTorchStrengthLevel`, and turns the torch on.
     * Calls [callback] like [setTorch].
     */
    fun setTorchStrength(level: Int, executor: Executor, callback: (Throwable?) -> Unit) {
        val future = try {
            camera.cameraControl.setTorchStrengthLevel(level)
        } catch (e: LinkageError) {
            callback(UnsupportedOperationException("the torch strength can't be configured"))
            return
        }
        await(future, executor) { error ->
            if (error == null) setTorch(true, executor, callback) else callback(error)
        }
    }

    private fun await(future: ListenableFuture<Void>, executor: Executor, callback: (Throwable?) -> Unit) {
        future.addListener({
            try {
                future.get()
                callback(null)
            } catch (e: ExecutionException) {
                callback(e.cause ?: e)
            } catch (e: Exception) {
                callback(e)
            }
        }, executor)
    }
}
