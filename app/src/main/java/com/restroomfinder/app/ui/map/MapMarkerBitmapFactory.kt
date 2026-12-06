package com.restroomfinder.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/**
 * Generates a crisp circular "WC" marker bitmap for Mapbox PointAnnotationGroup markers.
 */
object MapMarkerBitmapFactory {

    fun createRestroomPinBitmap(
        fillColorInt: Int = Color.parseColor("#1D4ED8"),
        strokeColorInt: Int = Color.WHITE,
        sizePx: Int = 88
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = sizePx / 2f
        val radius = (sizePx / 2f) - 6f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColorInt
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColorInt
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        canvas.drawCircle(center, center, radius, fillPaint)
        canvas.drawCircle(center, center, radius, strokePaint)

        val textY = center - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("WC", center, textY, textPaint)
        return bitmap
    }
}
