package app.shilex.android.vision

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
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
                val jpegSize = chooseJpegSize(map?.getOutputSizes(ImageFormat.JPEG))
                val previewSize = choosePreviewSize(map?.getOutputSizes(ImageFormat.YUV_420_888))
                if (jpegSize == null || previewSize == null) {
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }

                val jpegReader = runCatching {
                    ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 2)
                }.getOrNull()
                val previewReader = runCatching {
                    ImageReader.newInstance(previewSize.width, previewSize.height, ImageFormat.YUV_420_888, 3)
                }.getOrNull()
                if (jpegReader == null || previewReader == null) {
                    runCatching { jpegReader?.close() }
                    runCatching { previewReader?.close() }
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }

                var camera: CameraDevice? = null
                var session: CameraCaptureSession? = null
                var finished = false
                var stillStarted = false
                var precaptureStarted = false
                var fallbackCapture: Runnable? = null

                fun finish(result: Shot?) {
                    if (finished) return
                    finished = true
                    handler.removeCallbacksAndMessages(null)
                    runCatching { session?.stopRepeating() }
                    runCatching { session?.close() }
                    runCatching { camera?.close() }
                    runCatching { jpegReader.close() }
                    runCatching { previewReader.close() }
                    thread.quitSafely()
                    if (cont.isActive) cont.resume(result)
                }

                jpegReader.setOnImageAvailableListener({ source ->
                    if (finished) return@setOnImageAvailableListener
                    val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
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
                // Drain the silent metering stream; leaving images queued stalls Camera2.
                previewReader.setOnImageAvailableListener({ source ->
                    runCatching { source.acquireLatestImage()?.close() }
                }, handler)

                // All camera callbacks, the metering deadline, and cleanup are serialized here.
                handler.postDelayed({ finish(null) }, CAPTURE_TIMEOUT_MS - 500L)
                val callback = object : CameraDevice.StateCallback() {
                    override fun onOpened(opened: CameraDevice) {
                        if (finished) { opened.close(); return }
                        camera = opened
                        try {
                            val afMode = supportedAfMode(chars)
                            val aeOn = supportedAeMode(chars, CameraMetadata.CONTROL_AE_MODE_ON)
                            val autoFlash = hasFlash(chars) && supportsAeMode(chars, CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH)
                            val aeCapture = if (autoFlash) CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH else aeOn
                            val rotation = runCatching {
                                @Suppress("DEPRECATION")
                                (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
                            }.getOrDefault(Surface.ROTATION_0)
                            val sensor = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                            val facing = chars?.get(CameraCharacteristics.LENS_FACING)

                            lateinit var configured: CameraCaptureSession

                            fun captureStill() {
                                if (finished || stillStarted) return
                                stillStarted = true
                                fallbackCapture?.let(handler::removeCallbacks)
                                runCatching { configured.stopRepeating() }
                                try {
                                    val builder = opened.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                        addTarget(jpegReader.surface)
                                        set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                                        afMode?.let { set(CaptureRequest.CONTROL_AF_MODE, it) }
                                        set(CaptureRequest.CONTROL_AE_MODE, aeCapture)
                                        set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
                                        set(CaptureRequest.JPEG_QUALITY, 92.toByte())
                                        set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation(sensor, facing, rotation))
                                    }
                                    configured.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                                        override fun onCaptureFailed(
                                            session: CameraCaptureSession,
                                            request: CaptureRequest,
                                            failure: CaptureFailure,
                                        ) = finish(null)
                                        // Wait for ImageReader; the JPEG may arrive just after this callback.
                                    }, handler)
                                } catch (_: Throwable) {
                                    finish(null)
                                }
                            }

                            fun startPrecapture() {
                                if (finished || stillStarted || precaptureStarted) return
                                precaptureStarted = true
                                fallbackCapture?.let(handler::removeCallbacks)
                                if (!autoFlash) {
                                    captureStill()
                                    return
                                }
                                // Meter the scene first, then allow Camera2's auto-flash sequence
                                // to run on the preview surface (never save the pre-flash frame).
                                try {
                                    val pre = opened.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                        addTarget(previewReader.surface)
                                        set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                                        afMode?.let { set(CaptureRequest.CONTROL_AF_MODE, it) }
                                        set(CaptureRequest.CONTROL_AE_MODE, aeCapture)
                                        set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START)
                                    }.build()
                                    configured.capture(pre, object : CameraCaptureSession.CaptureCallback() {
                                        override fun onCaptureCompleted(
                                            session: CameraCaptureSession,
                                            request: CaptureRequest,
                                            result: TotalCaptureResult,
                                        ) {
                                            if (finished) return
                                            val state = result.get(CaptureResult.CONTROL_AE_STATE)
                                            if (state == CaptureResult.CONTROL_AE_STATE_PRECAPTURE ||
                                                state == CaptureResult.CONTROL_AE_STATE_SEARCHING
                                            ) {
                                                handler.postDelayed({ captureStill() }, FLASH_SETTLE_MS)
                                            } else {
                                                handler.postDelayed({ captureStill() }, PRECAPTURE_SETTLE_MS)
                                            }
                                        }

                                        override fun onCaptureFailed(
                                            session: CameraCaptureSession,
                                            request: CaptureRequest,
                                            failure: CaptureFailure,
                                        ) = captureStill()
                                    }, handler)
                                } catch (_: Throwable) {
                                    captureStill()
                                }
                            }

                            val sessionCallback = object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(configuredSession: CameraCaptureSession) {
                                    if (finished) { configuredSession.close(); return }
                                    configured = configuredSession
                                    session = configuredSession
                                    try {
                                        val preview = opened.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(previewReader.surface)
                                            set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                                            afMode?.let { set(CaptureRequest.CONTROL_AF_MODE, it) }
                                            set(CaptureRequest.CONTROL_AE_MODE, aeOn)
                                            set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
                                        }.build()
                                        configuredSession.setRepeatingRequest(preview, object : CameraCaptureSession.CaptureCallback() {
                                            override fun onCaptureCompleted(
                                                session: CameraCaptureSession,
                                                request: CaptureRequest,
                                                result: TotalCaptureResult,
                                            ) {
                                                if (finished || stillStarted) return
                                                val ae = result.get(CaptureResult.CONTROL_AE_STATE)
                                                val af = result.get(CaptureResult.CONTROL_AF_STATE)
                                                val aeReady = ae == null || ae == CaptureResult.CONTROL_AE_STATE_CONVERGED ||
                                                    ae == CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED ||
                                                    ae == CaptureResult.CONTROL_AE_STATE_LOCKED
                                                val afReady = afMode == null || afMode == CameraMetadata.CONTROL_AF_MODE_OFF ||
                                                    af == null || af == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED ||
                                                    af == CaptureResult.CONTROL_AF_STATE_PASSIVE_UNFOCUSED ||
                                                    af == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                                                    af == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED
                                                if (aeReady && afReady) startPrecapture()
                                            }
                                        }, handler)
                                        fallbackCapture = Runnable { startPrecapture() }.also {
                                            handler.postDelayed(it, PREVIEW_SETTLE_MS)
                                        }
                                    } catch (_: Throwable) {
                                        finish(null)
                                    }
                                }

                                override fun onConfigureFailed(failed: CameraCaptureSession) = finish(null)
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                val executor = Executor { command -> if (!handler.post(command)) command.run() }
                                opened.createCaptureSession(
                                    SessionConfiguration(
                                        SessionConfiguration.SESSION_REGULAR,
                                        listOf(OutputConfiguration(previewReader.surface), OutputConfiguration(jpegReader.surface)),
                                        executor,
                                        sessionCallback,
                                    ),
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                opened.createCaptureSession(listOf(previewReader.surface, jpegReader.surface), sessionCallback, handler)
                            }
                        } catch (_: Throwable) {
                            finish(null)
                        }
                    }

                    override fun onDisconnected(disconnected: CameraDevice) = finish(null)
                    override fun onError(failed: CameraDevice, error: Int) = finish(null)
                }
                try {
                    @Suppress("MissingPermission")
                    manager.openCamera(cameraId, callback, handler)
                } catch (_: Throwable) {
                    finish(null)
                }
                cont.invokeOnCancellation {
                    if (!handler.post { finish(null) }) {
                        runCatching { session?.close() }
                        runCatching { camera?.close() }
                        runCatching { jpegReader.close() }
                        runCatching { previewReader.close() }
                        thread.quitSafely()
                    }
                }
            }
        }
    }

    private fun chooseJpegSize(sizes: Array<android.util.Size>?): android.util.Size? =
        sizes?.filter { it.width <= MAX_WIDTH && it.height <= MAX_HEIGHT }
            ?.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes?.minByOrNull { kotlin.math.abs(it.width - 640) + kotlin.math.abs(it.height - 480) }

    private fun choosePreviewSize(sizes: Array<android.util.Size>?): android.util.Size? =
        sizes?.filter { it.width <= PREVIEW_WIDTH && it.height <= PREVIEW_HEIGHT }
            ?.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes?.minByOrNull { kotlin.math.abs(it.width - 640) + kotlin.math.abs(it.height - 480) }

    private fun supportedAfMode(chars: CameraCharacteristics?): Int? {
        val modes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: return null
        return when {
            CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE in modes -> CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            CameraMetadata.CONTROL_AF_MODE_AUTO in modes -> CameraMetadata.CONTROL_AF_MODE_AUTO
            CameraMetadata.CONTROL_AF_MODE_OFF in modes -> CameraMetadata.CONTROL_AF_MODE_OFF
            else -> null
        }
    }

    private fun supportsAeMode(chars: CameraCharacteristics?, mode: Int): Boolean =
        chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.contains(mode) == true

    private fun supportedAeMode(chars: CameraCharacteristics?, preferred: Int): Int =
        if (supportsAeMode(chars, preferred)) preferred else
            chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.firstOrNull() ?: CameraMetadata.CONTROL_AE_MODE_ON

    private fun hasFlash(chars: CameraCharacteristics?): Boolean =
        chars?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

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
    private const val PREVIEW_WIDTH = 640
    private const val PREVIEW_HEIGHT = 480
    private const val CAPTURE_TIMEOUT_MS = 12_000L
    private const val PREVIEW_SETTLE_MS = 1_800L
    private const val PRECAPTURE_SETTLE_MS = 150L
    private const val FLASH_SETTLE_MS = 450L
}
