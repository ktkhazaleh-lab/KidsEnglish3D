package com.khaled.kidsenglish

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.sqrt

/** Head position in the mirrored camera view. x and y go from 0 to 1. */
data class HeadPose(val x: Float, val y: Float, val eyeDistance: Float)

/**
 * Front camera + MediaPipe Face Landmarker.
 * Frames are processed on the phone only. Nothing is saved or uploaded.
 */
class HeadTracker(
    private val activity: ComponentActivity,
    private val onPose: (HeadPose?) -> Unit,
    private val onError: (String) -> Unit
) {
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    @Volatile private var landmarker: FaceLandmarker? = null
    private var cameraProvider: ProcessCameraProvider? = null

    fun start() {
        if (landmarker == null) {
            landmarker = try {
                createLandmarker()
            } catch (e: Exception) {
                onError("تعذر تشغيل تتبع الوجه: ${e.message}")
                return
            }
        }

        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }

                provider.unbindAll()
                provider.bindToLifecycle(
                    activity,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analysis
                )
            } catch (e: Exception) {
                onError("تعذر تشغيل الكاميرا الأمامية: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun stop() {
        cameraProvider?.unbindAll()
        val old = landmarker
        landmarker = null
        executor.execute { old?.close() }
        onPose(null)
    }

    fun release() {
        stop()
        executor.shutdown()
    }

    private fun createLandmarker(): FaceLandmarker {
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(
                BaseOptions.builder()
                    .setModelAssetPath("face_landmarker.task")
                    .build()
            )
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(0.5f)
            .setMinFacePresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { result: FaceLandmarkerResult, _: MPImage ->
                handleResult(result)
            }
            .setErrorListener { e: RuntimeException ->
                activity.runOnUiThread { onError("خطأ في تتبع الوجه: ${e.message}") }
            }
            .build()
        return FaceLandmarker.createFromOptions(activity, options)
    }

    private fun analyze(proxy: ImageProxy) {
        val lm = landmarker
        if (lm == null) {
            proxy.close()
            return
        }
        val frame: Bitmap
        try {
            val raw = proxy.toBitmap()
            val matrix = Matrix().apply {
                postRotate(proxy.imageInfo.rotationDegrees.toFloat())
                postScale(-1f, 1f) // mirror, like a selfie
            }
            frame = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        } catch (e: Exception) {
            proxy.close()
            return
        }
        proxy.close()

        try {
            lm.detectAsync(BitmapImageBuilder(frame).build(), SystemClock.uptimeMillis())
        } catch (_: Exception) {
            // Closed while stopping, or a duplicate timestamp. Skip this frame.
        }
    }

    private fun handleResult(result: FaceLandmarkerResult) {
        val faces = result.faceLandmarks()
        val pose = if (faces.isEmpty()) {
            null
        } else {
            val face = faces[0]
            val nose = face[1]
            val left = face[33]
            val right = face[263]
            val dx = left.x() - right.x()
            val dy = left.y() - right.y()
            HeadPose(nose.x(), nose.y(), sqrt(dx * dx + dy * dy))
        }
        activity.runOnUiThread { onPose(pose) }
    }
}
