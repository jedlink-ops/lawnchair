package cz.foxel.font

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import android.util.Log
import com.android.launcher3.R

/**
 * Google Sans Flex přibalený v aplikaci. Pixel má toto písmo v systému, Samsung ne, takže
 * hledání podle jména tam potichu vrátí jiné písmo.
 */
object PixelFont {
    private val cache = HashMap<Int, Typeface>()

    @JvmStatic
    @Synchronized
    fun get(context: Context, weight: Int): Typeface = cache.getOrPut(weight) {
        val fallback = if (weight >= 500) "sans-serif-medium" else "sans-serif"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@getOrPut Typeface.create(fallback, Typeface.NORMAL)
        try {
            val font = Font.Builder(context.resources, R.font.googlesansflex_variable)
                .setFontVariationSettings("'wght' $weight")
                .setWeight(weight)
                .build()
            Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).setSystemFallback(fallback).build()
        } catch (e: Exception) {
            Log.w("PixelFont", "load: $e")
            Typeface.create(fallback, Typeface.NORMAL)
        }
    }
}
