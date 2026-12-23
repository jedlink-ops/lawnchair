package cz.foxel.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.util.Log
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Starší ikony, které už samy jsou plné kolo (třeba Chrome), se na Pixelu ukážou přes celé místo.
 * Bez toho by kolem nich zůstal bílý okraj. Ostatní ikony se nemění.
 */
object RoundIcons {
    private const val SIZE = 96

    fun fill(icon: Drawable): Drawable {
        if (icon is AdaptiveIconDrawable) return icon
        val share = circleShare(icon)
        Log.d("RoundIcons", "${icon.javaClass.simpleName} ${icon.intrinsicWidth} kolo $share")
        share ?: return icon
        // Z vrstvy adaptivní ikony je vidět prostřední dvě třetiny, kolo je má celé vyplnit.
        val inset = (1f - 2f / 3f / share * 1.01f) / 2f
        return AdaptiveIconDrawable(ColorDrawable(Color.WHITE), InsetDrawable(icon, inset))
    }

    /** Jakou část šířky ikony kolo zabírá, nebo null, když ikona kolo není. */
    private fun circleShare(icon: Drawable): Float? {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val old = icon.copyBounds()
        icon.setBounds(0, 0, SIZE, SIZE)
        icon.draw(Canvas(bitmap))
        icon.bounds = old
        val pixels = IntArray(SIZE * SIZE)
        bitmap.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        bitmap.recycle()

        var left = SIZE
        var right = -1
        var top = SIZE
        var bottom = -1
        fun solid(x: Int, y: Int) = Color.alpha(pixels[y * SIZE + x]) > 200
        for (y in 0 until SIZE) for (x in 0 until SIZE) if (solid(x, y)) {
            left = minOf(left, x); right = maxOf(right, x)
            top = minOf(top, y); bottom = maxOf(bottom, y)
        }
        val width = right - left + 1
        val height = bottom - top + 1
        if (width < SIZE / 2 || abs(width - height) > 3) return null

        val radius = width / 2f
        val centerX = left + radius
        val centerY = top + height / 2f
        var wrong = 0
        for (y in top..bottom) for (x in left..right) {
            val distance = hypot(x + .5f - centerX, y + .5f - centerY)
            if (distance < radius - 2 && !solid(x, y)) wrong++
            if (distance > radius + 2 && solid(x, y)) wrong++
        }
        return if (wrong <= width * height / 100) width.toFloat() / SIZE else null
    }
}
