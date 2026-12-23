package cz.foxel.fold

import android.content.Context
import android.util.DisplayMetrics
import app.lawnchair.util.LawnchairWindowManagerProxy

/**
 * Rozměry pro Galaxy Z Fold 7. Vnitřní displej 1968 × 2184 a vnější 1080 × 2520 px mají při
 * hustotě 420 dpi 750 × 832 a 411 × 960 dp. Se stejnou hustotou počítá Pixel Launcher
 * a podle něj je mřížka „foxel_fold“. Samsung
 * hlásí pro plochu a pro jednotlivá okna různou hustotu podle přiblížení obrazovky, takže by se
 * bez pevné hodnoty mřížka a její obsah rozešly.
 */
object FoldDisplay {
    const val DPI = 420
    const val GRID = "foxel_fold"

    @JvmStatic
    fun isFold(context: Context): Boolean = LawnchairWindowManagerProxy.isFoldable(context)

    @JvmStatic
    fun metrics(context: Context): DisplayMetrics {
        val current = context.resources.displayMetrics
        if (!isFold(context)) return current
        return DisplayMetrics().apply {
            setTo(current)
            densityDpi = DPI
            density = DPI / 160f
            scaledDensity = density * context.resources.configuration.fontScale
        }
    }
}
