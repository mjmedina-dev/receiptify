package com.receiptify.app.scan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import java.util.concurrent.Executors

/** The scanner's camera: started when the scanner opens, let go when it closes. Frames are read only when asked for. */
@Stable
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
class CameraRig(private val context: Context) {
    val view = PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        // A texture, so it fades in and out with the scanner.
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
    var camera by mutableStateOf<Camera?>(null); private set
    var streaming by mutableStateOf(false); private set
    /** The camera wouldn't open: another app has it, or there is none. */
    var failed by mutableStateOf(false); private set
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var wanted = false
    /** The camera has found its focus, and not only because the tag is as near as it can focus at all. */
    @Volatile var focused = false; private set
    /** The nearest it can focus, in the lens's own units (bigger is nearer); 0 when not known. */
    @Volatile private var nearest = 0f
    private val focusWatch = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            val state = result.get(CaptureResult.CONTROL_AF_STATE)
            val near = result.get(CaptureResult.LENS_FOCUS_DISTANCE)
            focused = (state == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED || state == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED) &&
                (near == null || nearest <= 0f || near < nearest * 0.9f)
        }
    }
    private val analysis = ImageAnalysis.Builder()
        .setResolutionSelector(
            ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
        )
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .also { Camera2Interop.Extender(it).setSessionCaptureCallback(focusWatch) }
        .build()
    private val watch = Observer<PreviewView.StreamState> { streaming = it == PreviewView.StreamState.STREAMING }

    init { view.previewStreamState.observeForever(watch) }

    private fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun start(owner: LifecycleOwner) {
        if (wanted || !allowed()) return
        wanted = true
        failed = false
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ runCatching { provider = future.get() }.onSuccess { bind(owner) }.onFailure { wanted = false; failed = true } }, ContextCompat.getMainExecutor(context))
    }

    private fun bind(owner: LifecycleOwner) {
        if (!wanted || camera != null) return
        // Its shape on screen decides what part of the picture is read, so it has to be on screen first.
        val port = if (view.isAttachedToWindow && view.width > 0) view.viewPort else null
        if (port == null) { main.postDelayed({ bind(owner) }, 16); return }
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
        runCatching {
            provider?.unbindAll()
            // One view port for both, so what is read is exactly what the preview shows.
            camera = provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, UseCaseGroup.Builder().addUseCase(preview).addUseCase(analysis).setViewPort(port).build())
        }.onFailure { wanted = false; failed = true }
        nearest = camera?.let { c ->
            runCatching { Camera2CameraInfo.from(c.cameraInfo).getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) }.getOrNull()
        } ?: 0f
    }

    /** Hands every frame to [reader], or to nobody. The camera itself carries on as it is. */
    fun read(reader: ImageAnalysis.Analyzer?) { if (reader == null) analysis.clearAnalyzer() else analysis.setAnalyzer(executor, reader) }

    /** Stops the camera while something covers it; [start] brings it back. */
    fun rest() {
        wanted = false
        main.removeCallbacksAndMessages(null)
        runCatching { provider?.unbindAll() }
        camera = null
    }

    fun release() {
        wanted = false
        main.removeCallbacksAndMessages(null)
        runCatching { provider?.unbindAll() }
        camera = null
        view.previewStreamState.removeObserver(watch)
        executor.shutdown()
    }
}
