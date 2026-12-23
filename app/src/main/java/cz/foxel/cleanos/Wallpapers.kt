package cz.foxel.cleanos

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Vlastní tapety kreslené v aplikaci, v rozměru pro oba displeje. */
enum class Paper(val title: String, private val colors: List<Int>) {
    DUNES("Duny", listOf(0xFFF3D9BC.toInt(), 0xFFE2A97E.toInt(), 0xFFC97B5C.toInt(), 0xFF8E4B45.toInt(), 0xFF4A2B38.toInt())),
    LAGOON("Laguna", listOf(0xFFD8EFE6.toInt(), 0xFF93CDBF.toInt(), 0xFF4C9C97.toInt(), 0xFF25676F.toInt(), 0xFF143B4A.toInt())),
    PETALS("Okvětí", listOf(0xFFF6E7EC.toInt(), 0xFFE9B7C6.toInt(), 0xFFCB7F9C.toInt(), 0xFF8C4C74.toInt(), 0xFF452A4E.toInt())),
    MEADOW("Louka", listOf(0xFFEDF0D3.toInt(), 0xFFC3D08B.toInt(), 0xFF86A45B.toInt(), 0xFF4B7347.toInt(), 0xFF233F35.toInt())),
    DUSK("Soumrak", listOf(0xFF262A4B.toInt(), 0xFF3B3F72.toInt(), 0xFF6A5D96.toInt(), 0xFFB07FA0.toInt(), 0xFFF0B79A.toInt())),
    COAL("Uhlí", listOf(0xFF0B0C0F.toInt(), 0xFF15181D.toInt(), 0xFF1F242B.toInt(), 0xFF2B323B.toInt(), 0xFF39434E.toInt()));

    fun draw(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        when (this) {
            PETALS, COAL -> petals(canvas, width.toFloat(), height.toFloat())
            else -> waves(canvas, width.toFloat(), height.toFloat())
        }
        return bitmap
    }

    private fun waves(canvas: Canvas, w: Float, h: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h, colors[0], colors[1], Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        val sunX = w * .72f
        val sunY = h * .3f
        val radius = minOf(w, h) * .15f
        paint.shader = LinearGradient(0f, sunY - radius, 0f, sunY + radius, mix(colors[0], Color.WHITE, .55f), mix(colors[1], colors[0], .5f), Shader.TileMode.CLAMP)
        canvas.drawCircle(sunX, sunY, radius, paint)
        for (layer in 0 until 4) {
            val base = h * (.44f + layer * .145f)
            val swell = h * (.07f - layer * .008f)
            val path = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w + 8) {
                    val t = x / w
                    lineTo(x, base + swell * (sin(t * 4.2f + layer * 1.9f) + .45f * sin(t * 9.1f + layer * 3.1f)).toFloat())
                    x += 8f
                }
                lineTo(w, h)
                close()
            }
            paint.shader = LinearGradient(0f, base - swell, 0f, base + h * .3f, mix(colors[layer + 1], colors[0], .18f), colors[layer + 1], Shader.TileMode.CLAMP)
            canvas.drawPath(path, paint)
        }
    }

    private fun petals(canvas: Canvas, w: Float, h: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, 0f, w, h, colors[0], colors[1], Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        val x = w * .5f
        val y = h * .58f
        val size = max(w, h)
        for (ring in 3 downTo 1) {
            val length = size * (.14f + ring * .13f)
            val count = 5 + ring * 2
            for (i in 0 until count) {
                val angle = (i * 2 * Math.PI / count + ring * .37).toFloat()
                val px = x + cos(angle) * length * .55f
                val py = y + sin(angle) * length * .55f
                val color = colors[(4 - ring + 1).coerceIn(1, 4)]
                paint.shader = RadialGradient(x, y, length * 1.15f, mix(color, colors[4], .55f), mix(color, colors[0], .25f), Shader.TileMode.CLAMP)
                canvas.save()
                canvas.rotate(Math.toDegrees(angle.toDouble()).toFloat(), px, py)
                canvas.drawOval(px - length * .56f, py - length * .3f, px + length * .56f, py + length * .3f, paint)
                canvas.restore()
            }
        }
    }

    private fun mix(a: Int, b: Int, amount: Float): Int {
        fun channel(from: Int, to: Int) = (from + (to - from) * amount).toInt()
        return Color.rgb(
            channel(Color.red(a), Color.red(b)), channel(Color.green(a), Color.green(b)), channel(Color.blue(a), Color.blue(b)),
        )
    }

    fun setAsWallpaper(context: Context) {
        val bitmap = draw(2520, 2520)
        WallpaperManager.getInstance(context).setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        bitmap.recycle()
    }
}
