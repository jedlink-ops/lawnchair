package cz.foxel.fold

import android.app.Activity
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

/**
 * One UI po zavření Foldu ztlumí vnější displej, když je na ploše jiný launcher než jeho vlastní.
 * Rozložená plocha si proto krátce po dotyku drží displej rozsvícený a po zavření ho podrží
 * ještě pár sekund. Pak zase platí běžný časový limit obrazovky.
 */
class FoldAwake(private val activity: Activity) {
    private val handler = Handler(Looper.getMainLooper())
    private val release = Runnable { activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    private var resumed = false
    private var unfolded = isUnfolded(activity.resources.configuration)

    private fun isUnfolded(configuration: Configuration) = configuration.smallestScreenWidthDp >= 580

    private fun hold(time: Long) {
        activity.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(release)
        handler.postDelayed(release, time)
    }

    fun onResume() {
        resumed = true
        if (unfolded) hold(OPEN_TIME)
    }

    fun onTouch() {
        if (resumed && unfolded) hold(OPEN_TIME)
    }

    fun onConfiguration(configuration: Configuration) {
        val now = isUnfolded(configuration)
        if (now == unfolded) return
        unfolded = now
        if (resumed) hold(if (now) OPEN_TIME else FOLD_TIME)
    }

    fun onPause() {
        resumed = false
        // při zavírání může plocha na okamžik ztratit popředí
        handler.removeCallbacks(release)
        handler.postDelayed(release, 1500)
    }

    fun onDestroy() = handler.removeCallbacks(release)

    private companion object {
        const val OPEN_TIME = 20_000L
        const val FOLD_TIME = 8_000L
    }
}
