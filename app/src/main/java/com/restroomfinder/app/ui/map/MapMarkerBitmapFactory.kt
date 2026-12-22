package com.restroomfinder.app.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.restroomfinder.app.ui.components.CategoryIconSpec

/**
 * Generates crisp rounded-square Flat Badge marker bitmaps for each restroom category
 * to render inside Mapbox PointAnnotationGroup markers.
 */
object MapMarkerBitmapFactory {

    fun createCategoryBadgeBitmap(
        context: Context,
        spec: CategoryIconSpec,
        sizePx: Int = 96
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val accentInt = spec.accentHex.toInt()
        val tintInt = spec.tintHex.toInt()

        val outerPad = 4f
        val outerRadius = sizePx * 0.28f
        val outerRect = RectF(outerPad, outerPad, sizePx - outerPad, sizePx - outerPad)

        // Crisp white outer halo so the flat badge pops on both Streets and Satellite maps
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            setShadowLayer(4f, 0f, 2f, Color.argb(65, 0, 0, 0))
        }
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, haloPaint)

        // Inner tinted rounded-square surface + accent border
        val innerPad = 10f
        val innerRadius = sizePx * 0.22f
        val innerRect = RectF(innerPad, innerPad, sizePx - innerPad, sizePx - innerPad)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintInt
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInt
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }

        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, fillPaint)
        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, strokePaint)

        // Draw centered category vector drawable tinted with the category's accent color
        val rawDrawable = ContextCompat.getDrawable(context, spec.drawableRes)
        if (rawDrawable != null) {
            val wrapped = DrawableCompat.wrap(rawDrawable.mutate())
            DrawableCompat.setTint(wrapped, accentInt)
            val iconMargin = (sizePx * 0.25f).toInt()
            wrapped.setBounds(iconMargin, iconMargin, sizePx - iconMargin, sizePx - iconMargin)
            wrapped.draw(canvas)
        }

        return bitmap
    }

    fun createAllCategoryBitmaps(context: Context): Map<CategoryIconSpec, Bitmap> =
        CategoryIconSpec.entries.associateWith { spec ->
            createCategoryBadgeBitmap(context, spec)
        }
}
