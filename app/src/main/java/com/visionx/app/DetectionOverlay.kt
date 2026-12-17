package com.visionx.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

data class DetectionItem(
    val bounds: android.graphics.Rect,
    val label: String,
    val confidence: Float,
    val trackingId: Int?
)

class DetectionOverlay(context: Context) : View(context) {
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF36E0C2.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 30f
        typeface = android.graphics.Typeface.create("sans-serif-medium", 0)
    }
    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xDD102B35.toInt()
        style = Paint.Style.FILL
    }

    private var items: List<DetectionItem> = emptyList()
    private var sourceWidth = 640
    private var sourceHeight = 480

    fun setDetections(
        newItems: List<DetectionItem>,
        width: Int,
        height: Int,
        rotationDegrees: Int
    ) {
        items = newItems
        sourceWidth = if (rotationDegrees % 180 == 0) width else height
        sourceHeight = if (rotationDegrees % 180 == 0) height else width
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (sourceWidth <= 0 || sourceHeight <= 0) return

        // Initial centered-crop mapping; validate alignment on the target phone.
        val scale = maxOf(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
        val dx = (width - sourceWidth * scale) / 2f
        val dy = (height - sourceHeight * scale) / 2f

        items.forEach { item ->
            val rect = RectF(
                item.bounds.left * scale + dx,
                item.bounds.top * scale + dy,
                item.bounds.right * scale + dx,
                item.bounds.bottom * scale + dy
            )
            canvas.drawRoundRect(rect, 10f, 10f, boxPaint)
            val confidence = if (item.confidence > 0f) {
                " ${(item.confidence * 100).toInt()}%"
            } else {
                ""
            }
            val title = item.label.uppercase() + confidence
            val padding = 12f
            val textWidth = textPaint.measureText(title)
            val top = (rect.top - 43f).coerceAtLeast(0f)
            canvas.drawRoundRect(
                rect.left, top, rect.left + textWidth + padding * 2,
                top + 38f, 8f, 8f, labelBg
            )
            canvas.drawText(title, rect.left + padding, top + 28f, textPaint)
        }
    }
}
