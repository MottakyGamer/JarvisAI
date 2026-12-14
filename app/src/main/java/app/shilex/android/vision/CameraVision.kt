package app.shilex.android.vision

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.WindowManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/** A bounded, one-shot Camera2 capture. No background/continuous camera access. */
object CameraVision {
    data class Shot(val jpeg: ByteArray, val width: Int, val height: Int)

    suspend fun capture(context: Context, backCamera: Boolean = true): Shot? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return null
        return withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val thread = HandlerThread("jarvis-camera-capture").apply { start() }
                val handler = Handler(thread.looper)
                val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val cameraId = pickCamera(manager, backCamera)
                if (cameraId == null) {
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }

                val chars = runCatching { manager.getCameraCharacteristics(cameraId) }.getOrNull()
                val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val size = map?.getOutputSizes(ImageFormat.JPEG)
                    ?.filter { it.width <= MAX_WIDTH && it.height <= MAX_HEIGHT }
                    ?.maxByOrNull { it.width.toLong() * it.height }
                    ?: map?.getOutputSizes(ImageFormat.JPEG)?.minByOrNull { kotlin.math.abs(it.width - 640) + kotlin.math.abs(it.height - 480) }
                if (size == null) {
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }

                val reader = runCatching { ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 2) }.getOrNull()
                if (reader == null) {
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }

                var camera: CameraDevice? = null
                var session: CameraCaptureSession? = null
                var finished = false
                fun finish(result: Shot?) {
                    if (finished) return
                    finished = true
                    handler.removeCallbacksAndMessages(null)
                    runCatching { session?.close() }
                    runCatching { camera?.close() }
                    runCatching { reader.close() }
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(result)
                }

                reader.setOnImageAvailableListener({ source ->
                    if (finished) return@setOnImageAvailableListener
                    val image = runCatching { source.acquireNextImage() }.getOrNull() ?: return@setOnImageAvailableListener
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        if (bytes.isNotEmpty()) finish(Shot(bytes, image.width, image.height)) else finish(null)
                    } catch (_: Throwable) {
                        finish(null)
                    } finally {
                        runCatching { image.close() }
                    }
                }, handler)

                // Camera2 callbacks and timeout share this Handler, so cleanup is serialized.
                handler.postDelayed({ finish(null) }, CAPTURE_TIMEOUT_MS - 500L)
                val callback = object : CameraDevice.StateCallback() {
                    override fun onOpened(opened: CameraDevice) {
                        if (finished) { opened.close(); return }
                        camera = opened
                        try {
                            val request = opened.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                addTarget(reader.surface)
                                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                set(CaptureRequest.JPEG_QUALITY, 90.toByte())
                                val sensor = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                                val facing = chars?.get(CameraCharacteristics.LENS_FACING)
                                val rotation = runCatching {
                                    @Suppress("DEPRECATION")
                                    (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
                                }.getOrDefault(Surface.ROTATION_0)
                                set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation(sensor, facing, rotation))
                            }.build()
                            val sessionCallback = object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(configured: CameraCaptureSession) {
                                    if (finished) { configured.close(); return }
                                    session = configured
                                    try {
                                        configured.capture(request, object : CameraCaptureSession.CaptureCallback() {
                                            override fun onCaptureFailed(s: CameraCaptureSession, r: CaptureRequest, failure: android.hardware.camera2.CaptureFailure) {
                                                finish(null)
                                            }
                                            // Do NOT close camera here: ImageReader may deliver the JPEG just after this callback.
                                        }, handler)
                                    } catch (_: Throwable) { finish(null) }
                                }
                                override fun onConfigureFailed(failed: CameraCaptureSession) { finish(null) }
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                val executor = Executor { command -> if (!handler.post(command)) command.run() }
                                opened.createCaptureSession(SessionConfiguration(
                                    SessionConfiguration.SESSION_REGULAR,
                                    listOf(OutputConfiguration(reader.surface)), executor, sessionCallback,
                                ))
                            } else {
                                @Suppress("DEPRECATION")
                                opened.createCaptureSession(listOf(reader.surface), sessionCallback, handler)
                            }
                        } catch (_: Throwable) { finish(null) }
                    }
                    override fun onDisconnected(disconnected: CameraDevice) { finish(null) }
                    override fun onError(failed: CameraDevice, error: Int) { finish(null) }
                }
                try {
                    @Suppress("MissingPermission")
                    manager.openCamera(cameraId, callback, handler)
                } catch (_: Throwable) { finish(null) }
                cont.invokeOnCancellation {
                    handler.post { finish(null) }
                }
            }
        }
    }

    private fun jpegOrientation(sensor: Int, facing: Int?, rotation: Int): Int {
        val degrees = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (facing == CameraCharacteristics.LENS_FACING_FRONT) (sensor + degrees) % 360
        else (sensor - degrees + 360) % 360
    }

    private fun pickCamera(manager: CameraManager, back: Boolean): String? {
        val wanted = if (back) CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT
        val ids = runCatching { manager.cameraIdList.toList() }.getOrDefault(emptyList())
        return ids.firstOrNull { id ->
            runCatching { manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == wanted }.getOrDefault(false)
        } ?: ids.firstOrNull()
    }

    private const val MAX_WIDTH = 1280
    private const val MAX_HEIGHT = 960
    private const val CAPTURE_TIMEOUT_MS = 10_000L
}
