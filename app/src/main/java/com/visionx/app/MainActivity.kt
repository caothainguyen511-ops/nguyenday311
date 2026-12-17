package com.visionx.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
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
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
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
    private var frameCounter = 0
    private var fpsWindowStart = System.currentTimeMillis()

    private val detector by lazy {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        ObjectDetection.getClient(options)
    }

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
        fpsText = statView("CAMERA FPS", "--")
        countText = statView("OBJECTS", "0")
        stats.addView(fpsText, LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(countText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(stats)

        val footer = TextView(this).apply {
            text = "ON-DEVICE DETECTION  •  NO CLOUD"
            textSize = 9f
            letterSpacing = 0.12f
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
        statusText.text = "CONNECTING CAMERA • LOCAL AI"
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetResolution(android.util.Size(640, 480))
                .build()

            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                analyzeFrame(imageProxy)
            }

            try {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                )
                statusText.text = "SYSTEM ONLINE • OBJECT TRACKING ACTIVE"
            } catch (error: Exception) {
                statusText.text = "CAMERA ERROR: ${error.javaClass.simpleName}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzeFrame(proxy: androidx.camera.core.ImageProxy) {
        val now = System.currentTimeMillis()
        frameCounter++
        if (now - fpsWindowStart >= 1000) {
            val measuredFps = frameCounter
            frameCounter = 0
            fpsWindowStart = now
            runOnUiThread { fpsText.text = "CAMERA FPS\n$measuredFps" }
        }

        val mediaImage = proxy.image
        if (mediaImage == null || !processing.compareAndSet(false, true)) {
            proxy.close()
            return
        }

        val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
        detector.process(image)
            .addOnSuccessListener { objects ->
                val mapped = objects.map { detected ->
                    val label = detected.labels.firstOrNull()?.text ?: "OBJECT"
                    val confidence = detected.labels.firstOrNull()?.confidence ?: 0f
                    DetectionItem(
                        detected.boundingBox,
                        label,
                        confidence,
                        detected.trackingId
                    )
                }
                runOnUiThread {
                    overlay.setDetections(
                        mapped,
                        proxy.width,
                        proxy.height,
                        proxy.imageInfo.rotationDegrees
                    )
                    countText.text = "OBJECTS\n${mapped.size}"
                }
            }
            .addOnFailureListener {
                runOnUiThread {
                    statusText.text = "DETECTION TEMPORARILY UNAVAILABLE"
                }
            }
            .addOnCompleteListener {
                processing.set(false)
                proxy.close()
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        if (::detector.isInitialized()) detector.close()
    }
}
