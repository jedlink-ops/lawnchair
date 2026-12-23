package cz.foxel.news

import android.animation.ValueAnimator
import android.os.Build
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import androidx.annotation.RequiresApi
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.util.BackPressHandler
import com.android.launcher3.util.SystemUiController
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlay
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayCallbacks

/** Napojí panel novinek na místo, kam Pixel Launcher dává Google Discover. */
class FoxelOverlay(private val launcher: LawnchairLauncher) :
    LauncherOverlay,
    LauncherOverlayManager {

    private var callbacks: LauncherOverlayCallbacks? = null
    private var panel: NewsPanel? = null
    private var animator: ValueAnimator? = null
    private var fling = 0f
    private var lastStep = 0f
    private var enabled = false

    var progress = 0f
        private set

    fun setEnableFeed(enable: Boolean) {
        if (enable == enabled) return
        enabled = enable
        if (!enable) {
            animator?.cancel()
            update(0f)
        }
        launcher.setLauncherOverlay(if (enable) this else null)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun createBackHandler(): BackPressHandler = object : BackPressHandler {
        override fun canHandleBack(): Boolean = progress > 0f
        override fun onBackInvoked() = animateTo(0f)
    }

    override fun setOverlayCallbacks(callbacks: LauncherOverlayCallbacks?) {
        this.callbacks = callbacks
    }

    override fun onScrollInteractionBegin() {
        animator?.cancel()
        fling = 0f
        lastStep = 0f
    }

    override fun onScrollChange(progress: Float, rtl: Boolean) {
        lastStep = progress - this.progress
        update(progress)
    }

    override fun onFlingVelocity(velocity: Float) {
        fling = velocity
    }

    override fun onScrollInteractionEnd() {
        val limit = 400 * launcher.resources.displayMetrics.density
        val open = when {
            fling > limit -> true
            fling < -limit -> false
            progress > .45f -> true
            else -> progress > .12f && lastStep > .008f
        }
        animateTo(if (open) 1f else 0f)
    }

    override fun openOverlay() {
        if (enabled) animateTo(1f)
    }

    override fun hideOverlay(animate: Boolean) {
        val duration: Int = if (animate) 350 else 0
        hideOverlay(duration)
    }

    override fun hideOverlay(duration: Int) {
        if (progress == 0f && animator?.isRunning != true) return
        if (duration <= 0) {
            animator?.cancel()
            update(0f)
        } else {
            animateTo(0f, duration.toLong())
        }
    }

    override fun onDeviceProvideChanged() {
        // složení nebo rozložení Foldu: panel se postaví znovu pro novou šířku
        val old = panel ?: return
        (old.parent as? ViewGroup)?.removeView(old)
        panel = null
        val open = progress > .5f
        animator?.cancel()
        update(0f)
        if (open) launcher.rootView.post { if (!launcher.isDestroyed) update(1f) }
    }

    override fun onActivityDestroyed() {
        animator?.cancel()
        panel?.let { (it.parent as? ViewGroup)?.removeView(it) }
        panel = null
    }

    fun stopAnimation() {
        animator?.cancel()
    }

    fun animateTo(target: Float, duration: Long = 420) {
        animator?.cancel()
        if (progress == target) {
            update(target)
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            this.duration = duration
            interpolator = PathInterpolator(.05f, .7f, .1f, 1f)
            addUpdateListener { update(it.animatedValue as Float) }
            start()
        }
    }

    fun update(value: Float) {
        val before = progress
        progress = value.coerceIn(0f, 1f)
        if (progress > 0f && panel == null) {
            val content = launcher.window.decorView.findViewById<ViewGroup>(android.R.id.content)
            panel = NewsPanel(launcher, this).also {
                content.addView(it, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }
        if (before == 0f && progress > 0f) panel?.opening()
        panel?.place(progress)
        launcher.rootView.translationX = progress * launcher.rootView.width
        if ((before > .5f) != (progress > .5f)) {
            val flags = when {
                progress <= .5f -> 0
                panel?.dark == true -> SystemUiController.FLAG_DARK_NAV or SystemUiController.FLAG_DARK_STATUS
                else -> SystemUiController.FLAG_LIGHT_NAV or SystemUiController.FLAG_LIGHT_STATUS
            }
            launcher.systemUiController?.updateUiState(SystemUiController.UI_STATE_FULLSCREEN_TASK, flags)
        }
        callbacks?.onOverlayScrollChanged(progress)
    }
}
