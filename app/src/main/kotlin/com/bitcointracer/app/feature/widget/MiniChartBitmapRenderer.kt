package com.bitcointracer.app.feature.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

object MiniChartBitmapRenderer {

    fun renderSparklineBitmap(
        prices: List<Double>,
        invalidationPrice: Double,
        isBullish: Boolean,
        widthPx: Int = 520,
        heightPx: Int = 180
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#131926"))

        if (prices.size < 2) return bitmap

        val minP = minOf(prices.min(), invalidationPrice.takeIf { it > 0 } ?: prices.min())
        val maxP = maxOf(prices.max(), invalidationPrice.takeIf { it > 0 } ?: prices.max())
        val span = (maxP - minP).coerceAtLeast(1e-6)
        val padY = 16f
        val chartH = heightPx - padY * 2f
        val stepX = widthPx.toFloat() / (prices.size - 1)

        fun toY(p: Double): Float = padY + chartH * (1f - ((p - minP) / span).toFloat().coerceIn(0f, 1f))

        // Subtle horizontal grid
        val gridPaint = Paint().apply {
            color = Color.parseColor("#263148")
            strokeWidth = 1.2f
        }
        canvas.drawLine(0f, heightPx * 0.33f, widthPx.toFloat(), heightPx * 0.33f, gridPaint)
        canvas.drawLine(0f, heightPx * 0.66f, widthPx.toFloat(), heightPx * 0.66f, gridPaint)

        // Invalidation dashed line (Dangun "Wrong" level)
        if (invalidationPrice > 0.0) {
            val invY = toY(invalidationPrice)
            val invPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EF4444")
                strokeWidth = 2.5f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
            }
            canvas.drawLine(0f, invY, widthPx.toFloat(), invY, invPaint)
        }

        val lineColor = if (isBullish) Color.parseColor("#10B981") else Color.parseColor("#EF4444")
        val fillTopColor = if (isBullish) Color.parseColor("#5510B981") else Color.parseColor("#55EF4444")

        val linePath = Path()
        val areaPath = Path()
        prices.forEachIndexed { idx, p ->
            val x = idx * stepX
            val y = toY(p)
            if (idx == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, heightPx.toFloat())
                areaPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                areaPath.lineTo(x, y)
            }
            if (idx == prices.lastIndex) {
                areaPath.lineTo(x, heightPx.toFloat())
                areaPath.close()
            }
        }

        val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, padY, 0f, heightPx.toFloat(),
                fillTopColor, Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            style = Paint.Style.FILL
        }
        canvas.drawPath(areaPath, areaPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = 4f
            style = Paint.Style.STROKE
        }
        canvas.drawPath(linePath, linePaint)

        // End dot
        val lastY = toY(prices.last())
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(widthPx - 6f, lastY, 6f, dotPaint)

        return bitmap
    }
}
