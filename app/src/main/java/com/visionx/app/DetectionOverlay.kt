package com.visionx.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

data class DetectionItem(
    val bounds: RectF,
    val label: String,
    val confidence: Float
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
    private var sourceWidth = 1
    private var sourceHeight = 1

    fun setDetections(newItems: List<DetectionItem>, width: Int, height: Int) {
        items = newItems
        sourceWidth = width.coerceAtLeast(1)
        sourceHeight = height.coerceAtLeast(1)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        // Match PreviewView.FILL_CENTER using the rotated analysis-frame dimensions.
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

            val title = "${item.label.uppercase()} ${(item.confidence * 100).toInt()}%"
            val padding = 12f
            val textWidth = textPaint.measureText(title)
            val left = rect.left.coerceIn(0f, (width - textWidth - padding * 2).coerceAtLeast(0f))
            val top = (rect.top - 43f).coerceAtLeast(0f)
            canvas.drawRoundRect(
                left, top, left + textWidth + padding * 2,
                top + 38f, 8f, 8f, labelBg
            )
            canvas.drawText(title, left + padding, top + 28f, textPaint)
        }
    }
}
