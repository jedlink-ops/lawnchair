package app.lawnchair.util

import com.android.launcher3.folder.ClippedFolderIconLayoutRule.ICON_OVERLAP_FACTOR
import kotlin.math.ceil

/** Výška místa v doku jako v Pixel Launcheru: ikona a přesah složky. */
object DockCellSize {
    @JvmStatic
    fun calculate(iconSize: Int, labelHeight: Int, showLabels: Boolean): Int {
        val base = ceil(iconSize * ICON_OVERLAP_FACTOR).toInt()
        return if (showLabels) base + labelHeight else base
    }
}
