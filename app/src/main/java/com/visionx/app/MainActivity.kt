package com.visionx.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var overlay: DetectionOverlay
    private lateinit var statusText: TextView
    private lateinit var countText: TextView
    private lateinit var fpsText: TextView

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val processing = AtomicBoolean(false)
    private var detector: ObjectDetector? = null
    private var inferenceCounter = 0
    private var fpsWindowStart = System.currentTimeMillis()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else statusText.text = "CAMERA PERMISSION REQUIRED"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 13, 20))
            setPadding(18, 18, 18, 12)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "VISION X"
            textSize = 25f
            setTextColor(Color.rgb(230, 247, 248))
            typeface = android.graphics.Typeface.create("sans-serif-black", 0)
        }
        val live = TextView(this).apply {
            text = "  ● LIVE"
            textSize = 11f
            setTextColor(Color.rgb(54, 224, 194))
        }
        header.addView(brand)
        header.addView(live)
        root.addView(header)

        statusText = TextView(this).apply {
            text = "INITIALIZING VISION SYSTEM"
            textSize = 10f
            letterSpacing = 0.13f
            setTextColor(Color.rgb(135, 164, 178))
            setPadding(0, 7, 0, 12)
        }
        root.addView(statusText)

        val cameraFrame = FrameLayout(this).apply {
            clipToOutline = true
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = 22f
            }
        }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
        overlay = DetectionOverlay(this)
        cameraFrame.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        cameraFrame.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        root.addView(cameraFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 14, 0, 0)
        }
        fpsText = statView("AI INFERENCE FPS", "--")
        countText = statView("OBJECTS", "0")
        stats.addView(fpsText, LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(countText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(stats)

        val footer = TextView(this).apply {
            text = "EFFICIENTDET LITE0  •  ON-DEVICE AI  •  OFFLINE"
            textSize = 9f
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(85, 112, 126))
            setPadding(0, 15, 0, 3)
        }
        root.addView(footer)
        setContentView(root)
    }

    private fun statView(label: String, value: String): TextView =
        TextView(this).apply {
            text = "$label\n$value"
            textSize = 12f
            setTextColor(Color.rgb(54, 224, 194))
            setPadding(12, 12, 12, 12)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(16, 27, 37))
                cornerRadius = 14f
            }
        }

    private fun startCamera() {
        statusText.text = "LOADING EFFICIENTDET LITE0"
        cameraExecutor.execute {
            try {
                val baseOptions = BaseOptions.builder()
                    .setModelAssetPath("efficientdet-lite0.tflite")
                    .build()
                val options = ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(baseOptions)
                    .setRunningMode(RunningMode.IMAGE)
                    .setMaxResults(8)
                    .setScoreThreshold(0.35f)
                    .build()
                detector = ObjectDetector.createFromOptions(
                    applicationContext,
                    options
                )
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        statusText.text = "AI READY • CONNECTING CAMERA"
                        bindCamera()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    statusText.text = "AI MODEL ERROR: ${error.javaClass.simpleName}"
                }
            }
        }
    }

    private fun bindCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(android.util.Size(640, 480))
                    .build()

                analysis.setAnalyzer(cameraExecutor) { proxy ->
                    analyzeFrame(proxy)
                }

                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                )
                statusText.text = "CAMERA LIVE • SCANNING FOR OBJECTS"
            } catch (error: Exception) {
                statusText.text = "CAMERA ERROR: ${error.javaClass.simpleName}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzeFrame(proxy: androidx.camera.core.ImageProxy) {
        if (!processing.compareAndSet(false, true)) {
            proxy.close()
            return
        }

        var sourceBitmap: Bitmap? = null
        var rotatedBitmap: Bitmap? = null
        try {
            val model = detector ?: throw IllegalStateException("MODEL NOT READY")
            val rawBitmap = proxy.toBitmap()
            sourceBitmap = rawBitmap
            val rotation = proxy.imageInfo.rotationDegrees
            val inferenceBitmap = if (rotation == 0) {
                rawBitmap
            } else {
                Bitmap.createBitmap(
                    rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height,
                    Matrix().apply { postRotate(rotation.toFloat()) }, true
                ).also { rotatedBitmap = it }
            }

            val inferenceWidth = inferenceBitmap.width
            val inferenceHeight = inferenceBitmap.height
            val mpImage = BitmapImageBuilder(inferenceBitmap).build()
            val results = model.detect(mpImage)
            val mapped = results.detections().mapNotNull { detection ->
                val category = detection.categories().maxByOrNull { it.score() }
                val label = category?.categoryName()?.takeIf { it.isNotBlank() } ?: "UNKNOWN"
                val confidence = category?.score() ?: 0f
                if (confidence < 0.20f) null
                else DetectionItem(detection.boundingBox(), label, confidence)
            }

            inferenceCounter++
            val now = System.currentTimeMillis()
            if (now - fpsWindowStart >= 1000) {
                val measuredFps = inferenceCounter
                inferenceCounter = 0
                fpsWindowStart = now
                runOnUiThread { fpsText.text = "AI INFERENCE FPS\n$measuredFps" }
            }

            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    overlay.setDetections(mapped, inferenceWidth, inferenceHeight)
                    countText.text = "OBJECTS\n${mapped.size}"
                    statusText.text = if (mapped.isEmpty()) {
                        "SCANNING • NO KNOWN OBJECT"
                    } else {
                        "DETECTED ${mapped.size} OBJECT(S)"
                    }
                }
            }
        } catch (error: Exception) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    statusText.text = "AI ERROR: ${error.javaClass.simpleName}"
                }
            }
        } finally {
            if (rotatedBitmap != null && rotatedBitmap !== sourceBitmap) {
                rotatedBitmap.recycle()
            }
            sourceBitmap?.recycle()
            proxy.close()
            processing.set(false)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.execute {
            detector?.close()
            detector = null
        }
        cameraExecutor.shutdown()
    }
}
