package cz.foxel.discover

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.content.Intent
import android.util.Log
import android.view.animation.PathInterpolator
import android.widget.Toast
import app.lawnchair.LawnchairLauncher
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlay
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayCallbacks

/**
 * Přejetí doprava z první stránky otevře aplikaci Google s Discoverem. Vložit Discover přímo
 * do plochy dovoluje Google jen systémovým launcherům.
 */
class DiscoverOverlay(private val launcher: LawnchairLauncher) :
    LauncherOverlay,
    LauncherOverlayManager {

    private var enabled = false
    private var progress = 0f
    private var fling = 0f
    private var animator: ValueAnimator? = null

    fun setEnableFeed(enable: Boolean) {
        if (enable == enabled) return
        enabled = enable
        reset()
        launcher.setLauncherOverlay(if (enable) this else null)
    }

    override fun setOverlayCallbacks(callbacks: LauncherOverlayCallbacks?) = Unit

    override fun onScrollInteractionBegin() {
        animator?.cancel()
        fling = 0f
    }

    override fun onScrollChange(progress: Float, rtl: Boolean) = move(progress)

    override fun onFlingVelocity(velocity: Float) {
        fling = velocity
    }

    override fun onScrollInteractionEnd() {
        val limit = 400 * launcher.resources.displayMetrics.density
        if (fling > limit || (fling > -limit && progress > .25f)) open()
        settle()
    }

    override fun openOverlay() {
        if (enabled) open()
    }

    override fun hideOverlay(duration: Int) = reset()

    override fun onActivityStopped() = reset()

    override fun onDeviceProvideChanged() = reset()

    override fun onActivityDestroyed() {
        animator?.cancel()
    }

    private fun open() {
        val intent = launcher.packageManager.getLaunchIntentForPackage(GOOGLE)
        if (intent == null) {
            Toast.makeText(launcher, "Aplikace Google není nainstalovaná", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val options = ActivityOptions.makeCustomAnimation(launcher, android.R.anim.slide_in_left, android.R.anim.slide_out_right)
            launcher.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle())
        } catch (e: Exception) {
            Log.w("DiscoverOverlay", "open: $e")
        }
    }

    /** Plocha se za prstem posune jen kousek, aby bylo znát, že se něco děje. */
    private fun move(value: Float) {
        progress = value.coerceIn(0f, 1f)
        val root = launcher.rootView ?: return
        root.translationX = progress * root.width * .3f
    }

    private fun settle() {
        animator?.cancel()
        if (progress == 0f) return
        animator = ValueAnimator.ofFloat(progress, 0f).apply {
            duration = 350
            interpolator = PathInterpolator(.05f, .7f, .1f, 1f)
            addUpdateListener { move(it.animatedValue as Float) }
            start()
        }
    }

    private fun reset() {
        animator?.cancel()
        move(0f)
    }

    private companion object {
        const val GOOGLE = "com.google.android.googlequicksearchbox"
    }
}
